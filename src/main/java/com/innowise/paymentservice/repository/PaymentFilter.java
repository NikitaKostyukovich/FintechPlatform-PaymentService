package com.innowise.paymentservice.repository;

import com.innowise.paymentservice.entity.PaymentStatus;
import com.innowise.paymentservice.exception.InvalidPaymentDateRangeException;
import org.bson.Document;

import java.time.Instant;
import java.util.Date;

public record PaymentFilter(Long userId, Long orderId, PaymentStatus status, Instant from, Instant to) {

    public PaymentFilter {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new InvalidPaymentDateRangeException();
        }
    }

    public Document toDocument() {
        Document filter = new Document();
        if (userId != null) {
            filter.append("user_id", userId);
        }
        if (orderId != null) {
            filter.append("order_id", orderId);
        }
        if (status != null) {
            filter.append("status", status.name());
        }
        Document range = new Document();
        if (from != null) {
            range.append("$gte", Date.from(from));
        }
        if (to != null) {
            range.append("$lt", Date.from(to));
        }
        if (!range.isEmpty()) {
            filter.append("timestamp", range);
        }
        return filter;
    }
}
