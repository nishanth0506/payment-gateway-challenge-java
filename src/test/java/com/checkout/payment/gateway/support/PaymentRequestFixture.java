package com.checkout.payment.gateway.support;

import com.checkout.payment.gateway.model.PostPaymentRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

public final class PaymentRequestFixture {

  // 15 June 2026
  public static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);

  public static final String AUTHORIZED_CARD = "2222405343248877";
  public static final String BANK_ERROR_CARD = "2222405343248870";

  private String cardNumber = AUTHORIZED_CARD;
  private Integer expiryMonth = 4;
  private Integer expiryYear = 2030;
  private String currency = "GBP";
  private Integer amount = 100;
  private String cvv = "123";

  private PaymentRequestFixture() {
  }

  public static PaymentRequestFixture aPaymentRequest() {
    return new PaymentRequestFixture();
  }

  public PaymentRequestFixture cardNumber(String cardNumber) {
    this.cardNumber = cardNumber;
    return this;
  }

  public PaymentRequestFixture expiry(Integer month, Integer year) {
    this.expiryMonth = month;
    this.expiryYear = year;
    return this;
  }

  public PostPaymentRequest build() {
    return new PostPaymentRequest(cardNumber, expiryMonth, expiryYear, currency, amount, cvv);
  }
}
