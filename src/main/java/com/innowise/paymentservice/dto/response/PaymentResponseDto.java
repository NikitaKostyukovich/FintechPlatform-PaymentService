package com.innowise.paymentservice.dto.response;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.innowise.paymentservice.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record PaymentResponseDto(
        String id, Long orderId, Long userId, PaymentStatus status, Instant timestamp, BigDecimal paymentAmount
) {
}
