package com.caplab.ticket.web;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.core.MainLedger;
import com.caplab.ticket.core.NodeState;
import com.caplab.ticket.domain.Models.ModeRequest;
import com.caplab.ticket.domain.Models.ToggleRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * Yönetim uçları.
 *   Ana bayi : /admin/mode, /admin/reset, /admin/partition/{dealerId}
 *   Alt bayi : /admin/isolate  (ana bayi partition kurarken çağırır)
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final NodeProps props;
    private final NodeState state;
    private final MainLedger ledger;
    private final RestClient restClient;

    public AdminController(NodeProps props, NodeState state, MainLedger ledger, RestClient restClient) {
        this.props = props;
        this.state = state;
        this.ledger = ledger;
        this.restClient = restClient;
    }

    /** Mod yalnızca ana bayide değişir; alt bayiler bir sonraki senkronda öğrenir. */
    @PostMapping("/mode")
    public Map<String, Object> mode(@RequestBody ModeRequest request) {
        requireMain();
        state.setMode(request.mode());
        state.log("INFO", "Mod " + request.mode() + " olarak ayarlandı (alt bayiler senkronla öğrenecek)");
        return Map.of("mode", state.mode());
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        requireMain();
        ledger.reset();
        state.resetMetrics();
        state.log("INFO", "Etkinlik sıfırlandı (epoch " + ledger.epoch() + ")");
        return Map.of("epoch", ledger.epoch());
    }

    /** Ana bayi ile bir alt bayi arasındaki bağlantıyı iki yönde de keser. */
    @PostMapping("/partition/{dealerId}")
    public Map<String, Object> cut(@PathVariable String dealerId) {
        requireMain();
        requireDealer(dealerId);
        state.block(dealerId);
        boolean told = tellDealer(dealerId, true);
        state.log("WARN", "PARTITION: ana bayi <-/-> " + dealerId + (told ? "" : " (alt bayiye haber verilemedi)"));
        return Map.of("dealer", dealerId, "blocked", true);
    }

    @DeleteMapping("/partition/{dealerId}")
    public Map<String, Object> heal(@PathVariable String dealerId) {
        requireMain();
        requireDealer(dealerId);
        state.unblock(dealerId);
        boolean told = tellDealer(dealerId, false);
        state.log("OK", "Bağlantı geri geldi: ana bayi <--> " + dealerId + (told ? "" : " (alt bayiye haber verilemedi)"));
        return Map.of("dealer", dealerId, "blocked", false);
    }

    @PostMapping("/isolate")
    public Map<String, Object> isolate(@RequestBody ToggleRequest request) {
        if (props.isMain()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ana bayi izole edilemez");
        state.setIsolated(request.enabled());
        state.log(request.enabled() ? "WARN" : "OK",
                request.enabled() ? "PARTITION: ana bayi ile bağlantı kesildi" : "Partition kaldırıldı");
        return Map.of("isolated", state.isolated());
    }

    private boolean tellDealer(String dealerId, boolean isolated) {
        try {
            restClient.post()
                    .uri(props.dealers().get(dealerId) + "/admin/isolate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ToggleRequest(isolated))
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void requireMain() {
        if (!props.isMain()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bu işlem yalnızca ana bayide");
    }

    private void requireDealer(String dealerId) {
        if (!props.dealers().containsKey(dealerId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bilinmeyen bayi: " + dealerId);
        }
    }
}
