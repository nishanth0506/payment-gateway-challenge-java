package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.validation.FutureExpiryDate;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

@FutureExpiryDate
public record PostPaymentRequest(
    @Schema(example = "2222405343248877")
    @NotNull
    @Pattern(regexp = "\\d{14,19}", message = "must be between 14 and 19 numeric characters")
    String cardNumber,

    @Schema(example = "4")
    @NotNull
    @Min(1)
    @Max(12)
    Integer expiryMonth,

    @Schema(example = "2030")
    @NotNull
    Integer expiryYear,

    @Schema(example = "GBP", allowableValues = {"USD", "GBP", "EUR"})
    @NotNull
    @Pattern(regexp = "USD|GBP|EUR", message = "must be one of {regexp}")
    String currency,

    @Schema(example = "100", description = "Amount in the minor currency unit, e.g. 1050 = 10.50")
    @NotNull
    @Positive
    Integer amount,

    @Schema(example = "123")
    @NotNull
    @Pattern(regexp = "\\d{3,4}", message = "must be 3 or 4 numeric characters")
    String cvv) {

  public String cardNumberLastFour() {
    return cardNumber.substring(cardNumber.length() - 4);
  }

  // keep card number and cvv out of logs
  @Override
  public String toString() {
    return "PostPaymentRequest[expiryMonth=" + expiryMonth + ", expiryYear=" + expiryYear
        + ", currency=" + currency + ", amount=" + amount + "]";
  }
}
