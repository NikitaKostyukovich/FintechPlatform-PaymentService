package com.innowise.paymentservice.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.math.BigDecimal;
import java.time.Instant;

@Document("payments")
public record Payment(
        @Id String id,
        @Field("order_id") Long orderId,
        @Field("user_id") Long userId,
        PaymentStatus status,
        Instant timestamp,
        @Field(name = "payment_amount", targetType = FieldType.DECIMAL128) BigDecimal paymentAmount
) {
}
