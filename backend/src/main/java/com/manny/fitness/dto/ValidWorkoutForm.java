package com.manny.fitness.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Our own validation annotation. It goes on a whole WorkoutRequest, because its rule compares two fields.
// The rule itself is in WorkoutFormValidator. Every validation annotation must have the three members below.
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = WorkoutFormValidator.class)
public @interface ValidWorkoutForm {

    String message() default "is not a valid workout";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
