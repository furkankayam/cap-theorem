package com.caplab.ticket.core;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.core.MainClient.MainUnreachableException;
import com.caplab.ticket.domain.Mode;
import com.caplab.ticket.domain.Models.Sale;
import com.caplab.ticket.domain.Models.SaleResult;
import com.caplab.ticket.domain.Models.SaleStatus;
import com.caplab.ticket.domain.Models.Seat;
import com.caplab.ticket.domain.Models.SeatStatus;
import com.caplab.ticket.domain.Models.SellRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * CAP kararının verildiği yer.
 *
 *   Ana bayi      : satışı doğrudan defterine yazar (her iki modda da).
 *   Alt bayi + CP : ana bayiye sor; ulaşamazsan REDDET   -> Consistency > Availability
 *   Alt bayi + AP : ana bayiye sor; ulaşamazsan yerelde KABUL ET, sonra senkronla
 *                                                        -> Availability > Consistency
 */
@Service
public class SaleService {

    private final NodeProps props;
    private final NodeState state;
    private final MainLedger ledger;
    private final DealerReplica replica;
    private final MainClient mainClient;

    public SaleService(NodeProps props, NodeState state, MainLedger ledger,
                       DealerReplica replica, MainClient mainClient) {
        this.props = props;
        this.state = state;
        this.ledger = ledger;
        this.replica = replica;
        this.mainClient = mainClient;
    }

    public SaleResult sell(SellRequest req) {
        String buyer = (req.buyer() == null || req.buyer().isBlank()) ? "Misafir" : req.buyer().trim();
        Sale sale = new Sale(UUID.randomUUID().toString().substring(0, 8),
                req.seatId(), buyer, props.nodeId(), System.currentTimeMillis(), false);

        SaleResult result;
        if (props.isMain()) {
            result = ledger.apply(sale);
        } else if (state.mode() == Mode.CP) {
            result = sellCp(sale);
        } else {
            result = sellAp(sale);
        }

        state.count(result.status());
        state.log(level(result.status()), "[" + state.mode() + "] " + sale.seatId() + " / " + buyer + " -> "
                + result.status() + " · " + result.message());
        return result;
    }

    private SaleResult sellCp(Sale sale) {
        try {
            SaleResult r = mainClient.sell(sale);
            if (r.status() == SaleStatus.OK) replica.markSold(r.seat());
            state.setMainReachable(true);
            return r;
        } catch (MainUnreachableException e) {
            state.setMainReachable(false);
            return new SaleResult(SaleStatus.UNAVAILABLE,
                    "CP: ana bayiye ulaşılamıyor, tutarlılık için satış reddedildi", null);
        }
    }

    private SaleResult sellAp(Sale sale) {
        Seat local = replica.seat(sale.seatId()).orElse(null);
        if (local == null) return new SaleResult(SaleStatus.TAKEN, "Böyle bir koltuk yok", null);
        if (local.status() != SeatStatus.FREE) {
            return new SaleResult(SaleStatus.TAKEN, "Bu bayinin görünümüne göre dolu", local);
        }
        try {
            // Bağlantı varsa AP de hemen ana bayiye yazar; çakışma riski yalnızca partition'da doğar.
            SaleResult r = mainClient.sell(sale);
            if (r.status() == SaleStatus.OK) replica.markSold(r.seat());
            state.setMainReachable(true);
            return r;
        } catch (MainUnreachableException e) {
            state.setMainReachable(false);
            Sale offline = sale.asOffline();
            if (!replica.tryAddPending(offline)) {
                return new SaleResult(SaleStatus.TAKEN, "Bu bayinin görünümüne göre dolu", null);
            }
            return new SaleResult(SaleStatus.ACCEPTED_OFFLINE,
                    "AP: ana bayiye ulaşılamadı, satış yerelde kabul edildi (senkron bekliyor)",
                    Seat.of(offline, SeatStatus.PENDING));
        }
    }

    /** Bu node'un şu an gördüğü salon. */
    public List<Seat> currentSeats() {
        return props.isMain() ? ledger.seats() : replica.view();
    }

    private static String level(SaleStatus s) {
        return switch (s) {
            case OK -> "OK";
            case ACCEPTED_OFFLINE -> "WARN";
            case TAKEN -> "INFO";
            case UNAVAILABLE, CONFLICT -> "ERROR";
        };
    }
}
