package com.innowise.paymentservice.controller;

import com.innowise.paymentservice.config.SecurityConfig;
import com.innowise.paymentservice.dto.request.CreatePaymentRequestDto;
import com.innowise.paymentservice.dto.response.PaymentResponseDto;
import com.innowise.paymentservice.dto.response.PaymentSummaryDto;
import com.innowise.paymentservice.entity.PaymentStatus;
import com.innowise.paymentservice.exception.GlobalExceptionHandler;
import com.innowise.paymentservice.repository.PaymentFilter;
import com.innowise.paymentservice.security.RestSecurityErrorHandler;
import com.innowise.paymentservice.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PaymentController.class)
@ContextConfiguration(classes = {PaymentController.class, SecurityConfig.class, RestSecurityErrorHandler.class,
        GlobalExceptionHandler.class})
class PaymentControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean PaymentService service;

    private RequestPostProcessor caller(String role) {
        return jwt().jwt(token -> token.claim("user_id", 42L))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void createsPendingPaymentForJwtOwner() throws Exception {
        var request = new CreatePaymentRequestDto(7L, BigDecimal.TEN);
        var result = new PaymentResponseDto("p1", 7L, 42L, PaymentStatus.PENDING, Instant.EPOCH, BigDecimal.TEN);
        when(service.createPayment(request, 42L)).thenReturn(result);
        mvc.perform(post("/api/payments").with(caller("USER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":7,\"payment_amount\":10}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.id").value("p1"))
                .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.user_id").value(42));
    }

    @Test
    void rejectsInvalidAmount() throws Exception {
        mvc.perform(post("/api/payments").with(caller("USER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":7,\"payment_amount\":0}")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void passesCallerIdentityForIndividualLookup() throws Exception {
        mvc.perform(get("/api/payments/p1").with(caller("USER"))).andExpect(status().isOk());
        verify(service).getPayment("p1", 42L, false);
    }

    @Test
    void bindsFiltersAndPagination() throws Exception {
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        var filter = new PaymentFilter(9L, 7L, PaymentStatus.SUCCESS, from, null);
        var page = PageRequest.of(1, 5);
        when(service.findPayments(filter, page, 42L, true)).thenReturn(Page.empty(page));
        mvc.perform(get("/api/payments").with(caller("ADMIN")).param("userId", "9").param("orderId", "7")
                        .param("status", "SUCCESS").param("from", from.toString()).param("page", "1").param("size", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
        verify(service).findPayments(filter, page, 42L, true);
    }

    @Test
    void passesBothIdentitiesForUserSummary() throws Exception {
        mvc.perform(get("/api/payments/users/9/summary").with(caller("ADMIN"))).andExpect(status().isOk());
        verify(service).getUserSummary(9L, null, null, 42L, true);
    }

    @Test
    void restrictsPlatformSummaryToAdmins() throws Exception {
        mvc.perform(get("/api/payments/summary")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/payments/summary").with(caller("USER"))).andExpect(status().isForbidden());
        verifyNoInteractions(service);
        when(service.getPlatformSummary(null, null)).thenReturn(new PaymentSummaryDto(BigDecimal.TEN));
        mvc.perform(get("/api/payments/summary").with(caller("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total_amount").value(10));
    }

    @Test
    void rejectsUnrecognizedRole() throws Exception {
        mvc.perform(get("/api/payments").with(caller("OTHER"))).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}
