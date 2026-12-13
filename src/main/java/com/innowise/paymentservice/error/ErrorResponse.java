package com.innowise.paymentservice.error;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.HttpStatus;

import java.time.Instant;

public record ErrorResponse(Instant timestamp, int status, String error, String message) {

    public static ErrorResponse of(HttpStatusCode status, String message) {
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        String reason = knownStatus == null ? "HTTP error" : knownStatus.getReasonPhrase();
        return new ErrorResponse(Instant.now(), status.value(), reason, message);
    }
}
