package com.innowise.paymentservice.repository;

import com.innowise.paymentservice.entity.Payment;
import com.innowise.paymentservice.entity.PaymentStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;

@Repository
public class PaymentProcessingRepository {

    private static final Duration RETRY_AFTER = Duration.ofMinutes(1);
    private static final String RETRY_AT = "retry_at";
    private static final String EVENT_PENDING = "event_pending";

    private final MongoTemplate mongo;

    public PaymentProcessingRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Payment claimPendingPayment() {
        return claim(Criteria.where("status").is(PaymentStatus.PENDING));
    }

    public Payment claimUnpublishedEvent() {
        return claim(Criteria.where(EVENT_PENDING).is(true));
    }

    private Payment claim(Criteria stage) {
        Instant now = Instant.now();
        Criteria available = new Criteria().orOperator(
                Criteria.where(RETRY_AT).is(null), Criteria.where(RETRY_AT).lte(now));
        Query query = Query.query(stage).addCriteria(available).with(Sort.by("timestamp", "id"));
        return mongo.findAndModify(query, new Update().set(RETRY_AT, now.plus(RETRY_AFTER)),
                FindAndModifyOptions.options().returnNew(true), Payment.class);
    }

    public void complete(String id, PaymentStatus status) {
        Query pending = Query.query(Criteria.where("id").is(id).and("status").is(PaymentStatus.PENDING));
        mongo.updateFirst(pending, new Update().set("status", status).set(EVENT_PENDING, true).unset(RETRY_AT),
                Payment.class);
    }

    public void markPublished(String id) {
        mongo.updateFirst(Query.query(Criteria.where("id").is(id).and(EVENT_PENDING).is(true)),
                new Update().unset(EVENT_PENDING).unset(RETRY_AT), Payment.class);
    }
}
