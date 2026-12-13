package com.innowise.paymentservice.repository;

import com.innowise.paymentservice.entity.Payment;
import com.innowise.paymentservice.entity.PaymentStatus;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public class PaymentSummaryRepositoryImpl implements PaymentSummaryRepository {

    private final MongoTemplate mongoTemplate;

    public PaymentSummaryRepositoryImpl(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public BigDecimal sumSuccessfulForUser(Long userId, Instant from, Instant to) {
        Objects.requireNonNull(userId, "userId is required for a user summary");
        return sumSuccessful(new PaymentFilter(userId, null, PaymentStatus.SUCCESS, from, to));
    }

    @Override
    public BigDecimal sumSuccessfulForPeriod(Instant from, Instant to) {
        return sumSuccessful(new PaymentFilter(null, null, PaymentStatus.SUCCESS, from, to));
    }

    private BigDecimal sumSuccessful(PaymentFilter filter) {
        Aggregation aggregation = Aggregation.newAggregation(
                context -> new Document("$match", filter.toDocument()),
                Aggregation.group().sum("paymentAmount").as("total")
        );
        Document result = mongoTemplate.aggregate(aggregation, Payment.class, Document.class)
                .getUniqueMappedResult();
        return result == null ? BigDecimal.ZERO : result.get("total", Decimal128.class).bigDecimalValue();
    }
}
