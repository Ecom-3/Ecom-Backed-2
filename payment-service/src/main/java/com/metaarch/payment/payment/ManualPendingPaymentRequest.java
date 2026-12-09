package com.metaarch.payment.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record ManualPendingPaymentRequest(
    @NotNull UUID orderId,
    @NotNull UUID customerId,
    @NotNull @DecimalMin(value="0.01") BigDecimal amount,
    @NotBlank @Size(min=3,max=3) String currency,
    @NotNull PaymentMethod paymentMethod
) { }
