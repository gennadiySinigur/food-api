package com.gennadiysinigur.foodapi.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.ConstraintViolation;
import org.springframework.validation.FieldError;

/**
 * What is wrong with one field of a request.
 *
 * @param field where it is, e.g. {@code title} or {@code ingredients[2].name}
 * @param code  {@code required}, {@code size} or {@code pattern}
 * @param max   the largest size allowed, only with {@code size}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record Violation(String field, String code, Integer max) {
    static Violation of(FieldError error) {
        String constraint = String.valueOf(error.getCode());
        return switch (constraint) {
            // To a client they are the same: fill it in.
            case "NotNull", "NotEmpty", "NotBlank" -> new Violation(error.getField(), "required", null);
            case "Size" -> new Violation(error.getField(), "size", max(error));
            case "Pattern" -> new Violation(error.getField(), "pattern", null);
            default -> new Violation(error.getField(), "invalid", null);
        };
    }

    private static Integer max(FieldError error) {
        return (Integer) error.unwrap(ConstraintViolation.class)
                .getConstraintDescriptor().getAttributes().get("max");
    }
}
