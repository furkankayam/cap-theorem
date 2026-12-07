package com.caplab.ticket.domain;

import java.util.List;

/** Tüm küçük domain tipleri tek yerde. */
public final class Models {

    private Models() {}

    /** FREE: boş, SOLD: ana bayide kesinleşmiş, PENDING: alt bayide satıldı ama henüz senkron değil. */
    public enum SeatStatus { FREE, SOLD, PENDING }

    public enum SaleStatus {
        OK,                // kesinleşti
        ACCEPTED_OFFLINE,  // AP: yerelde kabul edildi, senkron bekliyor
        TAKEN,             // koltuk dolu
        UNAVAILABLE,       // CP: ana bayiye ulaşılamadı, satış reddedildi
        CONFLICT           // AP: offline satış senkronda başka satışla çakıştı -> iade gerekli
    }

    public record Seat(String id, SeatStatus status, String buyer, String soldBy, String saleId, long soldAt) {
        public static Seat free(String id) {
            return new Seat(id, SeatStatus.FREE, null, null, null, 0);
        }

        public static Seat of(Sale sale, SeatStatus status) {
            return new Seat(sale.seatId(), status, sale.buyer(), sale.dealerId(), sale.saleId(), sale.soldAt());
        }
    }

    public record Sale(String saleId, String seatId, String buyer, String dealerId, long soldAt, boolean offline) {
        public Sale asOffline() {
            return new Sale(saleId, seatId, buyer, dealerId, soldAt, true);
        }
    }

    public record SaleResult(SaleStatus status, String message, Seat seat) {}

    public record SellRequest(String seatId, String buyer) {}

    public record Conflict(String seatId,
                           String winnerDealer, String winnerBuyer,
                           String loserDealer, String loserBuyer,
                           long detectedAt) {}

    /** Ana bayinin alt bayilere verdiği resmi durum. epoch: reset sayacı. */
    public record Snapshot(long epoch, Mode mode, List<Seat> seats) {}

    public record LogEntry(long at, String level, String text) {}

    public record ModeRequest(Mode mode) {}

    public record ToggleRequest(boolean enabled) {}
}
