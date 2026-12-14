package com.checkout.payment.gateway.service;

import static com.checkout.payment.gateway.support.PaymentRequestFixture.aPaymentRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.bank.AcquiringBank;
import com.checkout.payment.gateway.bank.AcquiringBankException;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.observability.PaymentMetrics;
import com.checkout.payment.gateway.repository.InMemoryPaymentsRepository;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentGatewayServiceTest {

  @Mock
  private AcquiringBank acquiringBank;
  @Mock
  private PaymentMetrics paymentMetrics;

  private final PaymentsRepository repository = new InMemoryPaymentsRepository();

  private PaymentGatewayService service() {
    return new PaymentGatewayService(acquiringBank, repository, paymentMetrics);
  }

  @ParameterizedTest
  @EnumSource(value = PaymentStatus.class, names = {"AUTHORIZED", "DECLINED"})
  void storesAndReturnsBankDecisionWithoutSensitiveCardData(PaymentStatus bankDecision) {
    PostPaymentRequest request = aPaymentRequest().build();
    when(acquiringBank.authorize(request)).thenReturn(bankDecision);

    Payment payment = service().processPayment(request);

    assertThat(payment.id()).isNotNull();
    assertThat(payment).usingRecursiveComparison().ignoringFields("id").isEqualTo(
        new Payment(null, bankDecision, "8877", 4, 2030, "GBP", 100));
    assertThat(repository.findById(payment.id())).contains(payment);
    verify(paymentMetrics).recordPayment(bankDecision);
  }

  @Test
  void doesNotStorePaymentWhenBankFails() {
    AcquiringBankException bankFailure =
        new AcquiringBankException("503", new IOException("unavailable"));
    when(acquiringBank.authorize(any())).thenThrow(bankFailure);

    assertThatThrownBy(() -> service().processPayment(aPaymentRequest().build()))
        .isSameAs(bankFailure);
    verify(paymentMetrics, never()).recordPayment(any());
  }

  @Test
  void returnsStoredPayment() {
    Payment payment = Payment.create(aPaymentRequest().build(), PaymentStatus.DECLINED);
    repository.save(payment);

    assertThat(service().getPayment(payment.id())).isEqualTo(payment);
  }

  @Test
  void throwsWhenPaymentDoesNotExist() {
    assertThatThrownBy(() -> service().getPayment(UUID.randomUUID()))
        .isInstanceOf(PaymentNotFoundException.class);
  }
}
