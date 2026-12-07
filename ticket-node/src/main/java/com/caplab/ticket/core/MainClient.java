package com.caplab.ticket.core;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.domain.Models.Sale;
import com.caplab.ticket.domain.Models.SaleResult;
import com.caplab.ticket.domain.Models.Snapshot;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Alt bayi -> ana bayi çağrıları. Partition'da MainUnreachableException fırlatır. */
@Component
public class MainClient {

    public static final String NODE_HEADER = "X-Node-Id";

    public static class MainUnreachableException extends RuntimeException {
        public MainUnreachableException(String msg) { super(msg); }
    }

    private final RestClient restClient;
    private final NodeProps props;
    private final NodeState state;

    public MainClient(RestClient restClient, NodeProps props, NodeState state) {
        this.restClient = restClient;
        this.props = props;
        this.state = state;
    }

    public SaleResult sell(Sale sale) {
        guard();
        try {
            return restClient.post()
                    .uri(props.mainUrl() + "/internal/sell")
                    .header(NODE_HEADER, props.nodeId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(sale)
                    .retrieve()
                    .body(SaleResult.class);
        } catch (RestClientException e) {
            throw new MainUnreachableException(shortMsg(e));
        }
    }

    public Snapshot snapshot() {
        guard();
        try {
            return restClient.get()
                    .uri(props.mainUrl() + "/internal/snapshot")
                    .header(NODE_HEADER, props.nodeId())
                    .retrieve()
                    .body(Snapshot.class);
        } catch (RestClientException e) {
            throw new MainUnreachableException(shortMsg(e));
        }
    }

    private void guard() {
        if (state.isolated()) throw new MainUnreachableException("ağ bölünmesi (uygulama içi partition)");
    }

    private static String shortMsg(Exception e) {
        String m = e.getMessage();
        if (m == null) return e.getClass().getSimpleName();
        return m.length() > 120 ? m.substring(0, 120) + "…" : m;
    }
}
