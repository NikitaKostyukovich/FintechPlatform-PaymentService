package com.innowise.paymentservice.controller;

import com.innowise.paymentservice.dto.request.CreatePaymentRequestDto;
import com.innowise.paymentservice.dto.response.PaymentResponseDto;
import com.innowise.paymentservice.dto.response.PaymentSummaryDto;
import com.innowise.paymentservice.entity.PaymentStatus;
import com.innowise.paymentservice.repository.PaymentFilter;
import com.innowise.paymentservice.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/payments")
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<PaymentResponseDto> createPayment(@Valid @RequestBody CreatePaymentRequestDto request,
                                                           JwtAuthenticationToken authentication) {
        PaymentResponseDto payment = service.createPayment(request, userId(authentication));
        return ResponseEntity.accepted().body(payment);
    }

    @GetMapping("/{id}")
    public PaymentResponseDto getPayment(@PathVariable String id, JwtAuthenticationToken authentication) {
        return service.getPayment(id, userId(authentication), isAdmin(authentication));
    }

    @GetMapping
    public Page<PaymentResponseDto> findPayments(@RequestParam(required = false) Long userId,
                                                @RequestParam(required = false) Long orderId,
                                                @RequestParam(required = false) PaymentStatus status,
                                                @RequestParam(required = false) Instant from,
                                                @RequestParam(required = false) Instant to,
                                                Pageable pageable, JwtAuthenticationToken authentication) {
        PaymentFilter filter = new PaymentFilter(userId, orderId, status, from, to);
        return service.findPayments(filter, pageable, userId(authentication), isAdmin(authentication));
    }

    @GetMapping("/users/{userId}/summary")
    public PaymentSummaryDto getUserSummary(@PathVariable Long userId,
                                           @RequestParam(required = false) Instant from,
                                           @RequestParam(required = false) Instant to,
                                           JwtAuthenticationToken authentication) {
        return service.getUserSummary(userId, from, to, userId(authentication), isAdmin(authentication));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentSummaryDto getPlatformSummary(@RequestParam(required = false) Instant from,
                                               @RequestParam(required = false) Instant to) {
        return service.getPlatformSummary(from, to);
    }

    private static long userId(JwtAuthenticationToken authentication) {
        Object claim = authentication.getToken().getClaim("user_id");
        if (claim instanceof Long id) {
            return id;
        }
        if (claim instanceof Integer id) {
            return id.longValue();
        }
        throw new InvalidBearerTokenException("Expected an integer user_id claim");
    }

    private static boolean isAdmin(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
