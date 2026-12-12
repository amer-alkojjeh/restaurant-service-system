package com.spring.restaurant.backend.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * An idempotency key may be replayed only with the original authenticated
 * actor and checkout contents. Return 409 without disclosing invoice details.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class CheckoutConflictException extends RuntimeException {

    public CheckoutConflictException() {
        super("The checkout key has already been used for a different request.");
    }
}
