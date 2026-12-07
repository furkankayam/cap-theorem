package com.caplab.ticket.web;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.core.MainLedger;
import com.caplab.ticket.core.NodeState;
import com.caplab.ticket.domain.Models.Sale;
import com.caplab.ticket.domain.Models.SaleResult;
import com.caplab.ticket.domain.Models.SaleStatus;
import com.caplab.ticket.domain.Models.Snapshot;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Yalnızca ana bayide: alt bayilerin konuştuğu uçlar. PartitionFilter bu path'i korur. */
@RestController
@RequestMapping("/internal")
public class InternalController {

    private final NodeProps props;
    private final NodeState state;
    private final MainLedger ledger;

    public InternalController(NodeProps props, NodeState state, MainLedger ledger) {
        this.props = props;
        this.state = state;
        this.ledger = ledger;
    }

    @PostMapping("/sell")
    public SaleResult sell(@RequestBody Sale sale) {
        requireMain();
        SaleResult r = ledger.apply(sale);
        if (r.status() == SaleStatus.CONFLICT) {
            state.count(SaleStatus.CONFLICT);
            state.log("ERROR", "ÇAKIŞMA: " + sale.dealerId() + " offline sattığı " + sale.seatId()
                    + " koltuğunu getirdi, ama koltuk " + r.seat().soldBy() + "/" + r.seat().buyer() + " adına kayıtlı");
        } else if (r.status() == SaleStatus.OK && sale.offline()) {
            state.log("WARN", sale.dealerId() + " offline satışı senkronladı: " + sale.seatId() + " / " + sale.buyer());
        } else if (r.status() == SaleStatus.OK) {
            state.log("OK", sale.dealerId() + " sattı: " + sale.seatId() + " / " + sale.buyer());
        }
        return r;
    }

    @GetMapping("/snapshot")
    public Snapshot snapshot() {
        requireMain();
        return ledger.snapshot(state.mode());
    }

    private void requireMain() {
        if (!props.isMain()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bu uç yalnızca ana bayide");
    }
}
