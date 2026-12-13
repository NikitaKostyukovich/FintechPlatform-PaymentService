package com.innowise.paymentservice.repository;

import com.innowise.paymentservice.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PaymentRepository extends MongoRepository<Payment, String>, PaymentSummaryRepository {

    Page<Payment> findByUserId(Long userId, Pageable pageable);

    @Query(value = "?#{#filter.toDocument()}", sort = "{ 'timestamp': -1, '_id': -1 }")
    List<Payment> findPayments(@Param("filter") PaymentFilter filter);

    @Query(value = "?#{#filter.toDocument()}", sort = "{ 'timestamp': -1, '_id': -1 }")
    Page<Payment> findPayments(@Param("filter") PaymentFilter filter, Pageable pageable);
}
