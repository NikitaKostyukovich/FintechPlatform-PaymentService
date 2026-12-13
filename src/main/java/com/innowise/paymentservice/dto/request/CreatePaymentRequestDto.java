package com.innowise.paymentservice.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record CreatePaymentRequestDto(
        @JsonProperty("order_id") @NotNull @Positive Long orderId,
        @JsonProperty("payment_amount") @NotNull @Positive BigDecimal paymentAmount
) {
}
