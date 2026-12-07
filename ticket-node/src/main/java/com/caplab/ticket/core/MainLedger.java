package com.caplab.ticket.core;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.domain.Mode;
import com.caplab.ticket.domain.Models.Conflict;
import com.caplab.ticket.domain.Models.Sale;
import com.caplab.ticket.domain.Models.SaleResult;
import com.caplab.ticket.domain.Models.SaleStatus;
import com.caplab.ticket.domain.Models.Seat;
import com.caplab.ticket.domain.Models.SeatStatus;
import com.caplab.ticket.domain.Models.Snapshot;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ana bayinin resmi defteri (source of truth).
 * Tüm metotlar synchronized: aynı koltuk iki kez kesinleşemez.
 * Kural: ana bayiye İLK ulaşan satış kazanır.
 */
@Component
public class MainLedger {

    private final NodeProps props;
    private final Map<String, Seat> seats = new LinkedHashMap<>();
    private final List<Conflict> conflicts = new ArrayList<>();
    private long epoch = 0;

    public MainLedger(NodeProps props) {
        this.props = props;
        reset();
    }

    public synchronized SaleResult apply(Sale sale) {
        Seat current = seats.get(sale.seatId());
        if (current == null) {
            return new SaleResult(SaleStatus.TAKEN, "Böyle bir koltuk yok: " + sale.seatId(), null);
        }
        if (current.status() == SeatStatus.FREE) {
            Seat sold = Seat.of(sale, SeatStatus.SOLD);
            seats.put(sold.id(), sold);
            return new SaleResult(SaleStatus.OK, sale.seatId() + " satıldı", sold);
        }
        if (sale.saleId().equals(current.saleId())) {
            // Aynı satış tekrar geldi (retry) -> idempotent
            return new SaleResult(SaleStatus.OK, sale.seatId() + " zaten bu satışla kayıtlı", current);
        }
        if (sale.offline()) {
            // AP'nin bedeli: alt bayi müşteriye bileti çoktan verdi, ama koltuk başkasına gitmiş.
            Conflict c = new Conflict(sale.seatId(),
                    current.soldBy(), current.buyer(),
                    sale.dealerId(), sale.buyer(),
                    System.currentTimeMillis());
            conflicts.add(0, c);
            return new SaleResult(SaleStatus.CONFLICT,
                    "ÇAKIŞMA: " + sale.seatId() + " zaten " + current.soldBy() + " tarafından satılmış", current);
        }
        return new SaleResult(SaleStatus.TAKEN, sale.seatId() + " dolu (" + current.soldBy() + ")", current);
    }

    public synchronized Snapshot snapshot(Mode mode) {
        return new Snapshot(epoch, mode, List.copyOf(seats.values()));
    }

    public synchronized List<Seat> seats() {
        return List.copyOf(seats.values());
    }

    public synchronized List<Conflict> conflicts() {
        return List.copyOf(conflicts);
    }

    public synchronized long epoch() {
        return epoch;
    }

    public synchronized void reset() {
        epoch++;
        seats.clear();
        conflicts.clear();
        SeatLayout.ids(props.rows(), props.cols()).forEach(id -> seats.put(id, Seat.free(id)));
    }
}
