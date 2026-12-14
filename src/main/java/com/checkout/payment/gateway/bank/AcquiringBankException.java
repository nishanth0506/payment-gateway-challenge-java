package com.checkout.payment.gateway.bank;

public class AcquiringBankException extends RuntimeException {

  public AcquiringBankException(String message, Throwable cause) {
    super(message, cause);
  }
}
