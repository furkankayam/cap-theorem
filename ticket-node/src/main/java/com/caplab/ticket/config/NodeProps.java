package com.caplab.ticket.config;

import com.caplab.ticket.domain.Mode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Node'un kimliği ve topolojisi. Hepsi env üzerinden gelir (bkz. docker-compose.yml).
 */
@Component
public class NodeProps {

    public enum Role { MAIN, DEALER }

    private final String nodeId;
    private final Role role;
    private final String mainUrl;
    private final Map<String, String> dealers;     // dealerId -> iç ağ (backbone) URL'i
    private final Map<String, String> publicUrls;  // nodeId   -> tarayıcının erişeceği URL
    private final Mode initialMode;
    private final int rows;
    private final int cols;

    public NodeProps(@Value("${ticket.node-id}") String nodeId,
                     @Value("${ticket.role}") String role,
                     @Value("${ticket.main-url}") String mainUrl,
                     @Value("${ticket.dealers:}") String dealers,
                     @Value("${ticket.public-urls:}") String publicUrls,
                     @Value("${ticket.mode:CP}") String mode,
                     @Value("${ticket.rows:5}") int rows,
                     @Value("${ticket.cols:10}") int cols) {
        this.nodeId = nodeId;
        this.role = Role.valueOf(role.trim().toUpperCase());
        this.mainUrl = mainUrl;
        this.dealers = parse(dealers);
        this.publicUrls = parse(publicUrls);
        this.initialMode = Mode.valueOf(mode.trim().toUpperCase());
        this.rows = rows;
        this.cols = cols;
    }

    /** "a=http://x,b=http://y" -> {a: http://x, b: http://y} (sıra korunur) */
    private static Map<String, String> parse(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) return map;
        Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> s.contains("="))
                .map(s -> s.split("=", 2))
                .forEach(p -> map.put(p[0].trim(), p[1].trim()));
        return Collections.unmodifiableMap(map);
    }

    public boolean isMain() { return role == Role.MAIN; }

    public String nodeId() { return nodeId; }
    public Role role() { return role; }
    public String mainUrl() { return mainUrl; }
    public Map<String, String> dealers() { return dealers; }
    public Map<String, String> publicUrls() { return publicUrls; }
    public Mode initialMode() { return initialMode; }
    public int rows() { return rows; }
    public int cols() { return cols; }
}
