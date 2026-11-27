package com.myf.product.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record PresentacionRequest(
        @NotBlank @Pattern(regexp="BOTELLA|DECANT_10ML|DECANT_5ML") String tipo,
        @NotNull @DecimalMin(value="0.01") BigDecimal volumenMl,
        @NotNull @DecimalMin(value="0.00") BigDecimal precio
) {}
