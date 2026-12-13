package com.innowise.paymentservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.innowise.paymentservice.dto.event.PaymentCompletedEvent;
import com.innowise.paymentservice.dto.response.PaymentResponseDto;
import com.innowise.paymentservice.entity.Payment;
import com.innowise.paymentservice.entity.PaymentStatus;
import com.innowise.paymentservice.repository.PaymentRepository;
import com.innowise.paymentservice.service.PaymentProcessor;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.kafka.KafkaConnectionDetails;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.http.MediaType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "application.kafka.payment-events-topic=payment-events-it")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PaymentServiceApplicationTests {

    private static final String TOPIC = "payment-events-it";
    private static final WireMockServer gateway = new WireMockServer(options().dynamicPort());

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PaymentRepository repository;
    @Autowired PaymentProcessor processor;
    @Autowired MongoTemplate mongo;
    @Autowired KafkaConnectionDetails kafka;

    // Invoke each scheduled step explicitly so assertions do not race the scheduler.
    @MockitoBean TaskScheduler scheduler;

    @DynamicPropertySource
    static void gatewayUrl(DynamicPropertyRegistry properties) {
        gateway.start();
        properties.add("application.client.payment-gateway.url", gateway::baseUrl);
    }

    @AfterAll
    static void stopGateway() {
        gateway.stop();
    }

    @BeforeEach
    void reset() {
        repository.deleteAll();
        gateway.resetAll();
    }

    private RequestPostProcessor caller(long userId, String role) {
        return jwt().jwt(token -> token.claim("user_id", userId))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private PaymentResponseDto create(long orderId) throws Exception {
        String body = mvc.perform(post("/api/payments").with(caller(42, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"order_id\":" + orderId + ",\"payment_amount\":12.35}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.user_id").value(42)).andReturn().getResponse().getContentAsString();
        return json.readValue(body, PaymentResponseDto.class);
    }

    @ParameterizedTest
    @CsvSource({"8, SUCCESS, 101", "7, FAILED, 102"})
    void processesPaymentAndDeliversResultToKafka(int number, PaymentStatus expected, long orderId) throws Exception {
        gateway.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathEqualTo("/integers/"))
                .withQueryParam("num", equalTo("1")).withQueryParam("format", equalTo("plain"))
                .willReturn(ok(String.valueOf(number))));
        PaymentResponseDto created = create(orderId);
        processor.processNextPayment();
        processor.publishNextEvent();

        mvc.perform(get("/api/payments/{id}", created.id()).with(caller(42, "USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(expected.name()));
        assertThat(readEvent(orderId)).isEqualTo(new PaymentCompletedEvent(orderId, expected));
        var stored = mongo.getCollection("payments").find().first();
        assertThat(stored).isNotNull();
        assertThat(stored.containsKey("event_pending")).isFalse();
        assertThat(stored.containsKey("retry_at")).isFalse();
    }

    private PaymentCompletedEvent readEvent(long orderId) throws Exception {
        var props = Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "payment-it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC));
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (System.nanoTime() < deadline) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if (Long.toString(orderId).equals(record.key())) {
                        return json.readValue(record.value(), PaymentCompletedEvent.class);
                    }
                }
            }
        }
        throw new AssertionError("No Kafka event for order " + orderId);
    }

    @Test
    void gatewayOutageLeavesPaymentPendingAndDefersNextAttempt() throws Exception {
        gateway.stubFor(com.github.tomakehurst.wiremock.client.WireMock.get(urlPathEqualTo("/integers/"))
                .willReturn(serviceUnavailable()));
        PaymentResponseDto created = create(103);
        processor.processNextPayment();
        processor.processNextPayment();
        processor.publishNextEvent();
        gateway.verify(1, getRequestedFor(urlPathEqualTo("/integers/")));
        assertThat(repository.findById(created.id()).orElseThrow().status()).isEqualTo(PaymentStatus.PENDING);
        var stored = mongo.getCollection("payments").find().first();
        assertThat(stored.getDate("retry_at")).isNotNull();
        assertThat(stored.containsKey("event_pending")).isFalse();
    }

    @Test
    void filtersByOwnerOrderStatusAndHalfOpenPeriodAndSumsSuccessfulPayments() throws Exception {
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        Instant end = start.plusSeconds(60);
        repository.insert(List.of(
                new Payment("a", 1L, 42L, PaymentStatus.SUCCESS, start, new BigDecimal("10.25")),
                new Payment("b", 2L, 42L, PaymentStatus.SUCCESS, start, new BigDecimal("0.15")),
                new Payment("c", 1L, 42L, PaymentStatus.FAILED, start, BigDecimal.TEN),
                new Payment("d", 1L, 42L, PaymentStatus.SUCCESS, end, BigDecimal.TEN),
                new Payment("e", 1L, 99L, PaymentStatus.SUCCESS, start, new BigDecimal("2.45"))));

        mvc.perform(get("/api/payments").with(caller(42, "USER")).param("userId", "99")
                        .param("orderId", "1").param("status", "SUCCESS").param("size", "1")
                        .param("from", start.toString()).param("to", end.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("a"));
        mvc.perform(get("/api/payments/users/42/summary").with(caller(42, "USER"))
                        .param("from", start.toString()).param("to", end.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total_amount").value(10.40));
        mvc.perform(get("/api/payments/summary").with(caller(99, "ADMIN"))
                        .param("from", start.toString()).param("to", end.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total_amount").value(12.85));
        mvc.perform(get("/api/payments/e").with(caller(42, "USER"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/payments/missing").with(caller(42, "USER"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/payments/users/99/summary").with(caller(42, "USER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/payments").with(caller(42, "USER"))
                        .param("from", end.toString()).param("to", start.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void migrationsCreateIndexesOnPaymentQueryFields() {
        assertThat(mongo.indexOps(Payment.class).getIndexInfo()).extracting(IndexInfo::getName)
                .contains("idx_payments_user_id", "idx_payments_order_id", "idx_payments_status");
    }
}
