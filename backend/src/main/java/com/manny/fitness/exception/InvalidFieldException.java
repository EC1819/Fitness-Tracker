package com.manny.fitness.exception;

// A field has a valid format, but its value can't be used, such as an id that doesn't exist. The annotations on the
// request records can't check that, because it takes a database lookup. Answered with 400, in the same shape as a
// broken annotation rule: {"field": "message"}.
public class InvalidFieldException extends RuntimeException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
