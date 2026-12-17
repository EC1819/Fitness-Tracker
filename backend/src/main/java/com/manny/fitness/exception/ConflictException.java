package com.manny.fitness.exception;

// The request is valid, but the data is no longer in the state it needs. Answered with 409.
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
