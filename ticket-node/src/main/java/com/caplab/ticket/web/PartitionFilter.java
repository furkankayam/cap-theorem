package com.caplab.ticket.web;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.core.MainClient;
import com.caplab.ticket.core.NodeState;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Ana bayide: partition uygulanmış bir alt bayiden gelen /internal/** trafiğini düşürür.
 * Ayrıca her alt bayinin "son görülme" zamanını tutar.
 */
@Component
public class PartitionFilter extends OncePerRequestFilter {

    private final NodeProps props;
    private final NodeState state;

    public PartitionFilter(NodeProps props, NodeState state) {
        this.props = props;
        this.state = state;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !props.isMain() || !request.getRequestURI().startsWith("/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String from = req.getHeader(MainClient.NODE_HEADER);
        if (state.isBlocked(from)) {
            res.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "partitioned");
            return;
        }
        state.seen(from);
        chain.doFilter(req, res);
    }
}
