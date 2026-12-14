package com.checkout.payment.gateway.repository;

import static com.checkout.payment.gateway.support.PaymentRequestFixture.aPaymentRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.Payment;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemoryPaymentsRepositoryTest {

  private final PaymentsRepository repository = new InMemoryPaymentsRepository();

  @Test
  void findsSavedPaymentById() {
    Payment payment = Payment.create(aPaymentRequest().build(), PaymentStatus.AUTHORIZED);

    repository.save(payment);

    assertThat(repository.findById(payment.id())).contains(payment);
  }

  @Test
  void returnsEmptyForUnknownId() {
    assertThat(repository.findById(UUID.randomUUID())).isEmpty();
  }
}
