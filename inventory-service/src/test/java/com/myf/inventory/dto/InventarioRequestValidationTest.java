package com.myf.inventory.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InventarioRequestValidationTest {
    @Test
    void stockAndMovementRequestsRejectNegativeAmounts() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertThat(validator.validate(new StockConfigRequest(-1, 0, null, null, 1L, null)))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("stockActual");
            assertThat(validator.validate(new MovimientoRequest(-1, "ReposiciÃ³n", 1L, null, null, null)))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("cantidad");
            assertThat(validator.validate(new MovimientoDecantRequest(-1, "Ajuste", 1L, null, null, null)))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("mililitros");
            assertThat(validator.validate(new VentaDecantRequest(1, 0, "Venta", 1L, null, null, null, 1, "DECANT_10ML")))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("botellaMl");
            assertThat(validator.validate(new AjusteGeneralRequest(1, 1, 1, 1, null, null, null, null,
                    null, null, null, 1L, " ")))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .contains("motivo");
        }
    }
}

