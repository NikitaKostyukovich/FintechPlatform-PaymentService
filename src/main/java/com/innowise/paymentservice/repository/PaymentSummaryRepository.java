package com.innowise.paymentservice.repository;

import java.math.BigDecimal;
import java.time.Instant;

public interface PaymentSummaryRepository {
    BigDecimal sumSuccessfulForUser(Long userId, Instant from, Instant to);

    BigDecimal sumSuccessfulForPeriod(Instant from, Instant to);
}
