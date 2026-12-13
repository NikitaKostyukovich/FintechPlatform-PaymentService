package com.innowise.paymentservice.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record PaymentSummaryDto(@JsonProperty("total_amount") BigDecimal totalAmount) {
}
