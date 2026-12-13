package com.innowise.paymentservice.service;

import com.innowise.paymentservice.client.PaymentGatewayClient;
import com.innowise.paymentservice.dto.event.PaymentCompletedEvent;
import com.innowise.paymentservice.entity.Payment;
import com.innowise.paymentservice.entity.PaymentStatus;
import com.innowise.paymentservice.mapper.PaymentMapper;
import com.innowise.paymentservice.repository.PaymentProcessingRepository;
import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentProcessorTest {
    @Mock PaymentProcessingRepository repository;
    @Mock PaymentGatewayClient gateway;
    @Mock KafkaTemplate<String, PaymentCompletedEvent> kafka;

    private PaymentProcessor processor() {
        return new PaymentProcessor(repository, gateway, Mappers.getMapper(PaymentMapper.class), kafka, "payment-events");
    }

    private Payment payment(PaymentStatus status) {
        return new Payment("p1", 42L, 9L, status, Instant.EPOCH, BigDecimal.TEN);
    }

    @ParameterizedTest
    @CsvSource({"2, SUCCESS", "3, FAILED"})
    void storesGatewayOutcome(String number, PaymentStatus expected) {
        when(repository.claimPendingPayment()).thenReturn(payment(PaymentStatus.PENDING));
        when(gateway.getRandomNumber()).thenReturn(number + "\n");
        processor().processNextPayment();
        verify(repository).complete("p1", expected);
        verifyNoInteractions(kafka);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"unavailable"})
    void invalidGatewayResponseLeavesPaymentPending(String response) {
        when(repository.claimPendingPayment()).thenReturn(payment(PaymentStatus.PENDING));
        when(gateway.getRandomNumber()).thenReturn(response);
        processor().processNextPayment();
        verify(repository, never()).complete(anyString(), any());
    }

    @Test
    void gatewayFailureLeavesPaymentPending() {
        when(repository.claimPendingPayment()).thenReturn(payment(PaymentStatus.PENDING));
        var unavailable = mock(FeignException.ServiceUnavailable.class);
        when(gateway.getRandomNumber()).thenThrow(unavailable);
        processor().processNextPayment();
        verify(repository, never()).complete(anyString(), any());
    }

    @Test
    void unexpectedProcessingErrorPropagates() {
        when(repository.claimPendingPayment()).thenReturn(payment(PaymentStatus.PENDING));
        when(gateway.getRandomNumber()).thenReturn("2");
        doThrow(new IllegalStateException("unexpected")).when(repository).complete("p1", PaymentStatus.SUCCESS);
        assertThrows(IllegalStateException.class, () -> processor().processNextPayment());
    }

    @Test
    void marksEventPublishedOnlyAfterAcknowledgement() {
        when(repository.claimUnpublishedEvent()).thenReturn(payment(PaymentStatus.SUCCESS));
        var event = new PaymentCompletedEvent(42L, PaymentStatus.SUCCESS);
        when(kafka.send("payment-events", "42", event))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")))
                .thenReturn(CompletableFuture.completedFuture(null));
        PaymentProcessor processor = processor();
        processor.publishNextEvent();
        verify(repository, never()).markPublished("p1");
        processor.publishNextEvent();
        verify(repository).markPublished("p1");
        verifyNoInteractions(gateway);
    }
}
