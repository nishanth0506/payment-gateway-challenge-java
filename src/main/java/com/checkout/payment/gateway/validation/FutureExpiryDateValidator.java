package com.checkout.payment.gateway.validation;

import com.checkout.payment.gateway.model.PostPaymentRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.YearMonth;

public class FutureExpiryDateValidator
    implements ConstraintValidator<FutureExpiryDate, PostPaymentRequest> {

  private final Clock clock;

  public FutureExpiryDateValidator(Clock clock) {
    this.clock = clock;
  }

  @Override
  public boolean isValid(PostPaymentRequest request, ConstraintValidatorContext context) {
    if (request == null || request.expiryMonth() == null || request.expiryYear() == null) {
      return true;
    }
    try {
      YearMonth expiry = YearMonth.of(request.expiryYear(), request.expiryMonth());
      // card is still valid during its expiry month
      return !expiry.isBefore(YearMonth.now(clock));
    } catch (DateTimeException e) {
      // bad month is already reported by @Min/@Max
      return true;
    }
  }
}
