package com.caplab.ticket.core;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.domain.Models.Conflict;
import com.caplab.ticket.domain.Models.Sale;
import com.caplab.ticket.domain.Models.Seat;
import com.caplab.ticket.domain.Models.SeatStatus;
import com.caplab.ticket.domain.Models.Snapshot;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Alt bayinin yerel kopyası:
 *   snapshot = ana bayiden en son çekilen resmi durum
 *   outbox   = AP modunda offline yapılmış, henüz ana bayiye ulaşmamış satışlar
 * Alt bayinin gördüğü = snapshot + outbox (PENDING olarak).
 */
@Component
public class DealerReplica {

    private final Map<String, Seat> snapshot = new LinkedHashMap<>();
    private final Map<String, Sale> outbox = new LinkedHashMap<>();   // saleId -> sale
    private final List<Conflict> conflicts = new ArrayList<>();
    private long epoch = 0;

    public DealerReplica(NodeProps props) {
        SeatLayout.ids(props.rows(), props.cols()).forEach(id -> snapshot.put(id, Seat.free(id)));
    }

    public synchronized List<Seat> view() {
        Map<String, Seat> view = new LinkedHashMap<>(snapshot);
        for (Sale s : outbox.values()) {
            view.put(s.seatId(), Seat.of(s, SeatStatus.PENDING));
        }
        return List.copyOf(view.values());
    }

    public synchronized Optional<Seat> seat(String seatId) {
        return view().stream().filter(s -> s.id().equals(seatId)).findFirst();
    }

    /** Yerel görünüme göre boşsa offline satışı kuyruğa alır (atomik). */
    public synchronized boolean tryAddPending(Sale sale) {
        Optional<Seat> seat = seat(sale.seatId());
        if (seat.isEmpty() || seat.get().status() != SeatStatus.FREE) return false;
        outbox.put(sale.saleId(), sale);
        return true;
    }

    public synchronized List<Sale> pending() {
        return List.copyOf(outbox.values());
    }

    public synchronized void removePending(String saleId) {
        outbox.remove(saleId);
    }

    public synchronized void markSold(Seat seat) {
        if (seat != null) snapshot.put(seat.id(), seat);
    }

    /** @return true ise ana bayi reset yapmış demektir (epoch değişti). */
    public synchronized boolean applySnapshot(Snapshot s) {
        boolean reset = epoch != 0 && s.epoch() != epoch;
        if (reset) {
            outbox.clear();
            conflicts.clear();
        }
        epoch = s.epoch();
        snapshot.clear();
        s.seats().forEach(seat -> snapshot.put(seat.id(), seat));
        return reset;
    }

    public synchronized void addConflict(Conflict c) {
        conflicts.add(0, c);
    }

    public synchronized List<Conflict> conflicts() {
        return List.copyOf(conflicts);
    }
}
