package com.innowise.paymentservice.service;

import com.innowise.paymentservice.dto.request.CreatePaymentRequestDto;
import com.innowise.paymentservice.dto.response.PaymentResponseDto;
import com.innowise.paymentservice.dto.response.PaymentSummaryDto;
import com.innowise.paymentservice.entity.Payment;
import com.innowise.paymentservice.exception.NoSuchPaymentForUserIdException;
import com.innowise.paymentservice.exception.PaymentNotFoundException;
import com.innowise.paymentservice.mapper.PaymentMapper;
import com.innowise.paymentservice.repository.PaymentFilter;
import com.innowise.paymentservice.repository.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Objects;

@Service
public class PaymentService {

    private final PaymentRepository repository;
    private final PaymentMapper mapper;

    public PaymentService(PaymentRepository repository, PaymentMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public PaymentResponseDto createPayment(CreatePaymentRequestDto request, Long authenticatedUserId) {
        Objects.requireNonNull(authenticatedUserId, "Authenticated user ID is required");
        Payment pending = mapper.toPendingPayment(request, authenticatedUserId, Instant.now());
        return mapper.toResponse(repository.insert(pending));
    }

    public PaymentResponseDto getPayment(String id, Long authenticatedUserId, boolean admin) {
        Payment payment = repository.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
        if (!admin && !payment.userId().equals(authenticatedUserId)) {
            throw new NoSuchPaymentForUserIdException(id);
        }
        return mapper.toResponse(payment);
    }

    public Page<PaymentResponseDto> findPayments(PaymentFilter filter, Pageable pageable,
                                                  Long authenticatedUserId, boolean admin) {
        if (!admin) {
            Objects.requireNonNull(authenticatedUserId, "Authenticated user ID is required");
            filter = new PaymentFilter(authenticatedUserId, filter.orderId(), filter.status(), filter.from(), filter.to());
        }
        return repository.findPayments(filter, pageable).map(mapper::toResponse);
    }

    public PaymentSummaryDto getUserSummary(Long userId, Instant from, Instant to,
                                            Long authenticatedUserId, boolean admin) {
        if (!admin && !userId.equals(authenticatedUserId)) {
            throw new AccessDeniedException("Access denied");
        }
        return new PaymentSummaryDto(repository.sumSuccessfulForUser(userId, from, to));
    }

    @PreAuthorize("hasRole('ADMIN')")
    public PaymentSummaryDto getPlatformSummary(Instant from, Instant to) {
        return new PaymentSummaryDto(repository.sumSuccessfulForPeriod(from, to));
    }
}
