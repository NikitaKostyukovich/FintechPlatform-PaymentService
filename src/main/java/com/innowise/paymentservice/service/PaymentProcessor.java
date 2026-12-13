package com.innowise.paymentservice.service;

import com.innowise.paymentservice.client.PaymentGatewayClient;
import com.innowise.paymentservice.dto.event.PaymentCompletedEvent;
import com.innowise.paymentservice.entity.Payment;
import com.innowise.paymentservice.entity.PaymentStatus;
import com.innowise.paymentservice.mapper.PaymentMapper;
import com.innowise.paymentservice.repository.PaymentProcessingRepository;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class PaymentProcessor {

    private static final Logger log = LoggerFactory.getLogger(PaymentProcessor.class);

    private final PaymentProcessingRepository repository;
    private final PaymentGatewayClient gateway;
    private final PaymentMapper mapper;
    private final KafkaTemplate<String, PaymentCompletedEvent> kafka;
    private final String topic;

    public PaymentProcessor(PaymentProcessingRepository repository, PaymentGatewayClient gateway,
                            PaymentMapper mapper, KafkaTemplate<String, PaymentCompletedEvent> kafka,
                            @Value("${application.kafka.payment-events-topic}") String topic) {
        this.repository = repository;
        this.gateway = gateway;
        this.mapper = mapper;
        this.kafka = kafka;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${application.payment.poll-delay-ms:1000}")
    public void processNextPayment() {
        Payment payment = repository.claimPendingPayment();
        if (payment == null) {
            return;
        }
        int number;
        try {
            String response = gateway.getRandomNumber();
            number = Integer.parseInt(Objects.toString(response, "").strip());
        } catch (FeignException ex) {
            log.warn("Payment gateway request failed for payment {}", payment.id(), ex);
            return;
        } catch (NumberFormatException ex) {
            log.warn("Payment gateway returned no valid integer for payment {}", payment.id());
            return;
        }

        PaymentStatus status = number % 2 == 0 ? PaymentStatus.SUCCESS : PaymentStatus.FAILED;
        try {
            repository.complete(payment.id(), status);
        } catch (DataAccessException ex) {
            log.error("Could not confirm saving status {} for payment {}", status, payment.id(), ex);
        }
    }

    @Scheduled(fixedDelayString = "${application.payment.poll-delay-ms:1000}")
    public void publishNextEvent() {
        Payment payment = repository.claimUnpublishedEvent();
        if (payment == null) {
            return;
        }
        try {
            kafka.send(topic, payment.orderId().toString(), mapper.toEvent(payment)).get(30, TimeUnit.SECONDS);
            repository.markPublished(payment.id());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException ex) {
            log.warn("Could not confirm publication for payment {}. It will be retried.", payment.id(), ex);
        }
    }
}
