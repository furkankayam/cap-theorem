package com.caplab.ticket.core;

import com.caplab.ticket.config.NodeProps;
import com.caplab.ticket.domain.Models.Seat;
import com.caplab.ticket.domain.Models.SeatStatus;
import com.caplab.ticket.domain.Models.SellRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/** "Otomatik müşteri": açıkken bu node'un görünümüne göre boş rastgele bir koltuğu satın almaya çalışır. */
@Component
public class BotJob {

    private final NodeProps props;
    private final NodeState state;
    private final SaleService saleService;
    private final AtomicInteger counter = new AtomicInteger();

    public BotJob(NodeProps props, NodeState state, SaleService saleService) {
        this.props = props;
        this.state = state;
        this.saleService = saleService;
    }

    @Scheduled(fixedDelayString = "${ticket.bot-interval-ms:1200}")
    public void tick() {
        if (!state.botEnabled()) return;
        List<Seat> free = saleService.currentSeats().stream()
                .filter(s -> s.status() == SeatStatus.FREE)
                .toList();
        if (free.isEmpty()) {
            state.setBotEnabled(false);
            state.log("INFO", "Bot durdu: bu bayinin görünümünde boş koltuk kalmadı");
            return;
        }
        Seat pick = free.get(ThreadLocalRandom.current().nextInt(free.size()));
        saleService.sell(new SellRequest(pick.id(), "Bot-" + props.nodeId() + "-" + counter.incrementAndGet()));
    }
}
