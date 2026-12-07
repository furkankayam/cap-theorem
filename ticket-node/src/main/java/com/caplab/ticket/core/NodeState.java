package com.caplab.ticket.core;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.domain.Mode;
import com.caplab.ticket.domain.Models.LogEntry;
import com.caplab.ticket.domain.Models.SaleStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/** Node'un çalışma durumu: mod, bağlantı, partition, metrikler, olay logu. */
@Component
public class NodeState {

    private static final Logger log = LoggerFactory.getLogger(NodeState.class);
    private static final int MAX_LOG = 80;

    private volatile Mode mode;
    private volatile boolean botEnabled;

    // Alt bayi tarafı
    private volatile boolean isolated;          // uygulama içi partition: ana bayi ile konuşma yok
    private volatile boolean mainReachable = true;
    private volatile long lastSyncAt;

    // Ana bayi tarafı
    private final Set<String> blockedDealers = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> lastSeen = new ConcurrentHashMap<>();

    private final Map<SaleStatus, AtomicLong> metrics = new EnumMap<>(SaleStatus.class);
    private final ConcurrentLinkedDeque<LogEntry> events = new ConcurrentLinkedDeque<>();

    public NodeState(NodeProps props) {
        this.mode = props.initialMode();
        for (SaleStatus s : SaleStatus.values()) metrics.put(s, new AtomicLong());
    }

    // ---- log ----
    public void log(String level, String text) {
        events.addFirst(new LogEntry(System.currentTimeMillis(), level, text));
        while (events.size() > MAX_LOG) events.pollLast();
        log.info("[{}] {}", level, text);
    }

    public List<LogEntry> events() { return List.copyOf(events); }

    // ---- metrikler ----
    public void count(SaleStatus status) { metrics.get(status).incrementAndGet(); }

    public Map<String, Long> metrics() {
        Map<String, Long> m = new java.util.LinkedHashMap<>();
        metrics.forEach((k, v) -> m.put(k.name(), v.get()));
        return m;
    }

    public void resetMetrics() { metrics.values().forEach(a -> a.set(0)); }

    // ---- mod / bot ----
    public Mode mode() { return mode; }
    public void setMode(Mode mode) { this.mode = mode; }
    public boolean botEnabled() { return botEnabled; }
    public void setBotEnabled(boolean botEnabled) { this.botEnabled = botEnabled; }

    // ---- alt bayi ----
    public boolean isolated() { return isolated; }
    public void setIsolated(boolean isolated) { this.isolated = isolated; }
    public boolean mainReachable() { return mainReachable; }
    public void setMainReachable(boolean v) { this.mainReachable = v; }
    public long lastSyncAt() { return lastSyncAt; }
    public void setLastSyncAt(long v) { this.lastSyncAt = v; }

    // ---- ana bayi ----
    public boolean isBlocked(String dealerId) { return dealerId != null && blockedDealers.contains(dealerId); }
    public void block(String dealerId) { blockedDealers.add(dealerId); }
    public void unblock(String dealerId) { blockedDealers.remove(dealerId); }
    public void seen(String dealerId) { if (dealerId != null) lastSeen.put(dealerId, System.currentTimeMillis()); }
    public Long lastSeen(String dealerId) { return lastSeen.get(dealerId); }
}
