package com.innowise.paymentservice.service;

import com.innowise.paymentservice.dto.request.CreatePaymentRequestDto;
import com.innowise.paymentservice.entity.Payment;
import com.innowise.paymentservice.entity.PaymentStatus;
import com.innowise.paymentservice.exception.NoSuchPaymentForUserIdException;
import com.innowise.paymentservice.exception.PaymentNotFoundException;
import com.innowise.paymentservice.mapper.PaymentMapper;
import com.innowise.paymentservice.repository.PaymentFilter;
import com.innowise.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentServiceTest {
    private final PaymentRepository repository = mock(PaymentRepository.class);
    private final PaymentService service = new PaymentService(repository, Mappers.getMapper(PaymentMapper.class));
    private final Payment payment = new Payment("p1", 42L, 9L, PaymentStatus.PENDING, Instant.EPOCH, BigDecimal.TEN);

    @Test
    void createsPendingPaymentWithAuthenticatedOwner() {
        when(repository.insert(any(Payment.class))).thenAnswer(call -> call.getArgument(0, Payment.class));
        var result = service.createPayment(new CreatePaymentRequestDto(42L, BigDecimal.TEN), 9L);
        assertThat(result.status()).isEqualTo(PaymentStatus.PENDING);
        assertThat(result.userId()).isEqualTo(9L);
    }

    @Test
    void limitsPaymentLookupToOwnerOrAdmin() {
        when(repository.findById("p1")).thenReturn(Optional.of(payment));
        assertThat(service.getPayment("p1", 9L, false).id()).isEqualTo("p1");
        assertThat(service.getPayment("p1", 8L, true).id()).isEqualTo("p1");
        assertThatThrownBy(() -> service.getPayment("p1", 8L, false)).isInstanceOf(NoSuchPaymentForUserIdException.class);
        assertThatThrownBy(() -> service.getPayment("missing", 9L, false)).isInstanceOf(PaymentNotFoundException.class);
    }

    @Test
    void restrictsUserFilterAndKeepsAdminFilter() {
        var filter = new PaymentFilter(8L, 42L, PaymentStatus.PENDING, null, null);
        var own = new PaymentFilter(9L, 42L, PaymentStatus.PENDING, null, null);
        var page = PageRequest.of(0, 20);
        when(repository.findPayments(any(), eq(page))).thenReturn(Page.empty(page));
        service.findPayments(filter, page, 9L, false);
        service.findPayments(filter, page, 9L, true);
        verify(repository).findPayments(own, page);
        verify(repository).findPayments(filter, page);
    }

    @Test
    void returnsOnlyAllowedSummaries() {
        when(repository.sumSuccessfulForUser(9L, null, null)).thenReturn(BigDecimal.TEN);
        when(repository.sumSuccessfulForPeriod(null, null)).thenReturn(BigDecimal.ONE);
        assertThat(service.getUserSummary(9L, null, null, 9L, false).totalAmount()).isEqualByComparingTo("10");
        assertThatThrownBy(() -> service.getUserSummary(9L, null, null, 8L, false)).isInstanceOf(AccessDeniedException.class);
        assertThat(service.getPlatformSummary(null, null).totalAmount()).isEqualByComparingTo("1");
    }
}
