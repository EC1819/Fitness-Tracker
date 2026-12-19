package com.manny.fitness.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// A workout comes either as flat sets (the old form) or as exercises (the new form), and has at least one set.
// An @AssertTrue method could check this too, but its error would be named after the method. Here the error gets the
// name of the field, so a request with empty sets still answers {"sets": "must not be empty"} as it always did.
public class WorkoutFormValidator implements ConstraintValidator<ValidWorkoutForm, WorkoutRequest> {

    @Override
    public boolean isValid(WorkoutRequest request, ConstraintValidatorContext context) {
        boolean hasSets = !request.sets().isEmpty();
        boolean hasExercises = !request.exercises().isEmpty();

        if (hasSets && hasExercises) {
            return fail(context, "exercises", "can't be sent together with sets");
        }
        if (!hasSets && !hasExercises) {
            return fail(context, "sets", "must not be empty");
        }
        boolean everyExerciseIsEmpty = request.exercises().stream()
                .allMatch(exercise -> exercise == null || exercise.sets().isEmpty());
        if (hasExercises && everyExerciseIsEmpty) {
            return fail(context, "exercises", "must have at least one set");
        }
        return true;
    }

    // Replaces the error on the whole request with one on a single field.
    private static boolean fail(ConstraintValidatorContext context, String field, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message).addPropertyNode(field).addConstraintViolation();
        return false;
    }
}
