package com.checkout.payment.gateway.validation;

import static com.checkout.payment.gateway.support.PaymentRequestFixture.FIXED_CLOCK;
import static com.checkout.payment.gateway.support.PaymentRequestFixture.aPaymentRequest;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FutureExpiryDateValidatorTest {

  private final FutureExpiryDateValidator validator = new FutureExpiryDateValidator(FIXED_CLOCK);

  @ParameterizedTest(name = "{0}/{1} is valid={2} on 2026-06-15")
  @CsvSource({
      "6,  2026, true",   // current month: card is valid until the end of the month
      "7,  2026, true",
      "1,  2027, true",
      "5,  2026, false",
      "12, 2025, false",
  })
  void acceptsOnlyCurrentOrFutureExpiry(int month, int year, boolean expected) {
    assertThat(validator.isValid(aPaymentRequest().expiry(month, year).build(), null))
        .isEqualTo(expected);
  }

  @ParameterizedTest(name = "{0}/{1} is left to field-level validation")
  @CsvSource({
      ",   2026",
      "6,      ",
      "13, 2020",
      "0,  2020",
  })
  void ignoresMissingOrOutOfRangeValues(Integer month, Integer year) {
    assertThat(validator.isValid(aPaymentRequest().expiry(month, year).build(), null)).isTrue();
  }
}
