package com.innowise.paymentservice.dto.event;

import com.innowise.paymentservice.entity.PaymentStatus;

public record PaymentCompletedEvent(Long orderId, PaymentStatus status) {
}
