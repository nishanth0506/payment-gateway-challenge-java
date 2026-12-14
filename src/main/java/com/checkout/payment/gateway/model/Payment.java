package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record Payment(
    UUID id,
    @Schema(allowableValues = {"Authorized", "Declined"})
    PaymentStatus status,
    @Schema(example = "8877")
    String cardNumberLastFour,
    int expiryMonth,
    int expiryYear,
    String currency,
    int amount) {

  public static Payment create(PostPaymentRequest request, PaymentStatus status) {
    return new Payment(
        UUID.randomUUID(),
        status,
        request.cardNumberLastFour(),
        request.expiryMonth(),
        request.expiryYear(),
        request.currency(),
        request.amount());
  }
}
