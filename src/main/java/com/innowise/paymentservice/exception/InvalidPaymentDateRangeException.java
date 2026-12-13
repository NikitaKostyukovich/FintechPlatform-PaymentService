package com.innowise.paymentservice.exception;

public class InvalidPaymentDateRangeException extends RuntimeException {

    public InvalidPaymentDateRangeException() {
        super("from must be before to");
    }
}
