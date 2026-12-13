package com.innowise.paymentservice.mapper;

import com.innowise.paymentservice.dto.event.PaymentCompletedEvent;
import com.innowise.paymentservice.dto.request.CreatePaymentRequestDto;
import com.innowise.paymentservice.dto.response.PaymentResponseDto;
import com.innowise.paymentservice.entity.Payment;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.time.Instant;

@Mapper(componentModel = "spring")
public interface PaymentMapper {

    @Mapping(target = "status", constant = "PENDING")
    Payment toPendingPayment(CreatePaymentRequestDto request, Long userId, Instant timestamp);

    PaymentResponseDto toResponse(Payment payment);

    PaymentCompletedEvent toEvent(Payment payment);
}
