package com.caplab.ticket.core;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.core.MainClient.MainUnreachableException;
import com.caplab.ticket.domain.Models.Conflict;
import com.caplab.ticket.domain.Models.Sale;
import com.caplab.ticket.domain.Models.SaleResult;
import com.caplab.ticket.domain.Models.SaleStatus;
import com.caplab.ticket.domain.Models.Snapshot;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Alt bayide her saniye:
 *   1) outbox'taki offline satışları ana bayiye gönder (çakışmalar burada ortaya çıkar)
 *   2) ana bayiden resmi durumu + modu çek (anti-entropy)
 */
@Component
public class SyncJob {

    private final NodeProps props;
    private final NodeState state;
    private final DealerReplica replica;
    private final MainClient mainClient;

    public SyncJob(NodeProps props, NodeState state, DealerReplica replica, MainClient mainClient) {
        this.props = props;
        this.state = state;
        this.replica = replica;
        this.mainClient = mainClient;
    }

    @Scheduled(fixedDelayString = "${ticket.sync-interval-ms:1000}")
    public void sync() {
        if (props.isMain()) return;
        try {
            flushOutbox();
            Snapshot snap = mainClient.snapshot();

            boolean wasReset = replica.applySnapshot(snap);
            if (wasReset) {
                state.resetMetrics();
                state.log("INFO", "Ana bayi etkinliği sıfırladı, yerel kuyruk temizlendi");
            }
            if (state.mode() != snap.mode()) {
                state.log("INFO", "Mod değişti: " + state.mode() + " -> " + snap.mode());
                state.setMode(snap.mode());
            }
            if (!state.mainReachable()) {
                state.log("OK", "Ana bayi ile bağlantı yeniden kuruldu");
            }
            state.setMainReachable(true);
            state.setLastSyncAt(System.currentTimeMillis());
        } catch (MainUnreachableException e) {
            if (state.mainReachable()) {
                state.log("WARN", "Ana bayiye ulaşılamıyor: " + e.getMessage());
            }
            state.setMainReachable(false);
        }
    }

    private void flushOutbox() {
        for (Sale sale : replica.pending()) {
            SaleResult r = mainClient.sell(sale);   // erişilemezse exception -> döngü durur, kuyruk korunur
            replica.removePending(sale.saleId());
            if (r.status() == SaleStatus.OK) {
                replica.markSold(r.seat());
                state.log("OK", sale.seatId() + " (" + sale.buyer() + ") ana bayiye senkronize edildi");
            } else {
                String winnerDealer = r.seat() != null ? r.seat().soldBy() : "?";
                String winnerBuyer = r.seat() != null ? r.seat().buyer() : "?";
                replica.addConflict(new Conflict(sale.seatId(), winnerDealer, winnerBuyer,
                        sale.dealerId(), sale.buyer(), System.currentTimeMillis()));
                state.count(SaleStatus.CONFLICT);
                state.log("ERROR", "ÇAKIŞMA: " + sale.seatId() + " ana bayide " + winnerDealer + "/" + winnerBuyer
                        + " adına kayıtlı. Müşteri " + sale.buyer() + " için İADE gerekli");
            }
        }
    }
}
