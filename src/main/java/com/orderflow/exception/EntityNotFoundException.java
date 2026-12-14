package com.orderflow.exception;

/**
 * Thrown when a requested domain record cannot be found in the database.
 */
public class EntityNotFoundException extends RuntimeException {
    public EntityNotFoundException(String message) {
        super(message);
    }
}
