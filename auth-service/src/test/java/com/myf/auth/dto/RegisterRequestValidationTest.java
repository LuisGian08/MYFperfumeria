package com.myf.auth.dto;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterRequestValidationTest {
    @Test
    void registrationRequiresA9DigitPhoneNumber() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            RegisterRequest request = new RegisterRequest(
                    "Ana", "Perez", "12345678", "ana@example.com", "12345678",
                    null, "ana123", "clave-segura");

            assertThat(factory.getValidator().validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("telefono");
        }
    }
}
