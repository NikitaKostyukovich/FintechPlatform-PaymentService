package com.innowise.paymentservice.exception;

public class NoSuchPaymentForUserIdException extends RuntimeException {

    public NoSuchPaymentForUserIdException(String paymentId) {
        super("Payment " + paymentId + " was not found");
    }
}
