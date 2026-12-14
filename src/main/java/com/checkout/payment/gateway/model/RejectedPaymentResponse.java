package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

public record RejectedPaymentResponse(PaymentStatus status, String message,
                                      List<Violation> errors) {

  public RejectedPaymentResponse(String message, List<Violation> errors) {
    this(PaymentStatus.REJECTED, message, errors);
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Violation(String field, String message) {

  }
}
