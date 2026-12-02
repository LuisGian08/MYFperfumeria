package com.myf.auth.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerAccountRequestValidationTest {
    @Test
    void profileUpdateRequiresValidDniEmailPhoneAndPasswordConfirmation() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(validator.validate(new ActualizarPerfilRequest(
                    "Ana", "Perez", "1234", "correo-invalido", "123",
                    null, "ana123", "")))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("dni", "correo", "telefono", "passwordConfirmacion");
        }
    }

    @Test
    void passwordChangeRequiresAtLeastEightCharactersForNewPasswordAndConfirmation() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(validator.validate(new CambiarContrasenaRequest("actual", "corta", "corta")))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("passwordNueva", "confirmarPassword");
        }
    }
}
