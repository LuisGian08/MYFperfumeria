package com.myf.sales.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VentaRequestValidationTest {
    @Test
    void saleRequestRejectsNegativeItemQuantity() {
        VentaRequest request = new VentaRequest(null, "YAPE", null, "WEB", null,
                null, List.of(new VentaRequest.Item(1L, 2L, -1)),
                new VentaRequest.Cliente("Ana", "Perez", "12345678", "ana@example.com", "987654321", null));

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertThat(validator.validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("items[0].cantidad");
        }
    }

    @Test
    void saleRequestRejectsInvalidCustomerDniAndEmail() {
        VentaRequest request = new VentaRequest(null, "YAPE", null, "ADMIN", null, null,
                List.of(new VentaRequest.Item(1L, 2L, 1)),
                new VentaRequest.Cliente("Ana", "Perez", "123", "correo-invalido", "987654321", null));

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertThat(validator.validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("cliente.dni", "cliente.correo");
        }
    }

    @Test
    void saleRequestRejectsInvalidCustomerPhone() {
        VentaRequest request = new VentaRequest(null, "YAPE", null, "ADMIN", null, null,
                List.of(new VentaRequest.Item(1L, 2L, 1)),
                new VentaRequest.Cliente("Ana", "Perez", "12345678", "ana@example.com", "12345", null));

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertThat(validator.validate(request))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("cliente.telefono");
        }
    }
}
