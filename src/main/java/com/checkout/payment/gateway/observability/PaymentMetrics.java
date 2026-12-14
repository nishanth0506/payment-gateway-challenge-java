package com.checkout.payment.gateway.observability;

import com.checkout.payment.gateway.enums.PaymentStatus;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class PaymentMetrics {

  static final String PAYMENTS_METRIC = "gateway.payments";

  private final MeterRegistry meterRegistry;

  public PaymentMetrics(MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
  }

  public void recordPayment(PaymentStatus status) {
    Counter.builder(PAYMENTS_METRIC)
        .description("Payments processed by the gateway, by outcome")
        .tag("status", status.getName())
        .register(meterRegistry)
        .increment();
  }
}
