package com.caplab.ticket.web;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.core.DealerReplica;
import com.caplab.ticket.core.MainLedger;
import com.caplab.ticket.core.NodeState;
import com.caplab.ticket.core.SaleService;
import com.caplab.ticket.domain.Models.SaleResult;
import com.caplab.ticket.domain.Models.SellRequest;
import com.caplab.ticket.domain.Models.ToggleRequest;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ekranların (ana bayi, alt bayi, izleme) kullandığı API. Her node'da vardır. */
@RestController
@RequestMapping("/api")
public class ApiController {

    private final NodeProps props;
    private final NodeState state;
    private final SaleService saleService;
    private final MainLedger ledger;
    private final DealerReplica replica;

    public ApiController(NodeProps props, NodeState state, SaleService saleService,
                         MainLedger ledger, DealerReplica replica) {
        this.props = props;
        this.state = state;
        this.saleService = saleService;
        this.ledger = ledger;
        this.replica = replica;
    }

    @GetMapping("/info")
    public Map<String, Object> info() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nodeId", props.nodeId());
        m.put("role", props.role());
        m.put("mode", state.mode());
        m.put("rows", props.rows());
        m.put("cols", props.cols());
        return m;
    }

    @GetMapping("/topology")
    public List<Map<String, Object>> topology() {
        List<Map<String, Object>> list = new ArrayList<>();
        props.publicUrls().forEach((id, url) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("role", id.equals(props.nodeId()) ? props.role() : (props.dealers().containsKey(id) ? "DEALER" : "MAIN"));
            m.put("publicUrl", url);
            list.add(m);
        });
        return list;
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        long now = System.currentTimeMillis();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nodeId", props.nodeId());
        m.put("role", props.role());
        m.put("mode", state.mode());
        m.put("cols", props.cols());
        m.put("seats", saleService.currentSeats());
        m.put("metrics", state.metrics());
        m.put("bot", state.botEnabled());
        m.put("log", state.events());

        if (props.isMain()) {
            m.put("epoch", ledger.epoch());
            m.put("conflicts", ledger.conflicts());
            List<Map<String, Object>> dealers = new ArrayList<>();
            props.dealers().keySet().forEach(id -> {
                Map<String, Object> d = new LinkedHashMap<>();
                Long seen = state.lastSeen(id);
                d.put("id", id);
                d.put("publicUrl", props.publicUrls().get(id));
                d.put("blocked", state.isBlocked(id));
                d.put("lastSeenAgoMs", seen == null ? null : now - seen);
                dealers.add(d);
            });
            m.put("dealers", dealers);
        } else {
            m.put("mainReachable", state.mainReachable());
            m.put("isolated", state.isolated());
            m.put("lastSyncAgoMs", state.lastSyncAt() == 0 ? null : now - state.lastSyncAt());
            m.put("pending", replica.pending());
            m.put("conflicts", replica.conflicts());
        }
        return m;
    }

    @PostMapping("/sell")
    public SaleResult sell(@RequestBody SellRequest request) {
        return saleService.sell(request);
    }

    @PostMapping("/bot")
    public Map<String, Object> bot(@RequestBody ToggleRequest request) {
        state.setBotEnabled(request.enabled());
        state.log("INFO", "Otomatik müşteri " + (request.enabled() ? "başladı" : "durdu"));
        return Map.of("bot", state.botEnabled());
    }
}
