package com.checkout.payment.gateway;

import static com.checkout.payment.gateway.support.PaymentRequestFixture.BANK_ERROR_CARD;
import static com.checkout.payment.gateway.support.PaymentRequestFixture.aPaymentRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureObservability
@Testcontainers(disabledWithoutDocker = true)
class PaymentGatewayEndToEndTest {

  private static final int BANK_PORT = 8080;

  @Container
  static final GenericContainer<?> BANK_SIMULATOR =
      new GenericContainer<>("bbyars/mountebank:2.8.1")
          .withCopyFileToContainer(MountableFile.forHostPath("imposters/bank_simulator.ejs"),
              "/imposters/bank_simulator.ejs")
          .withCommand("--configfile", "/imposters/bank_simulator.ejs", "--allowInjection")
          .withExposedPorts(BANK_PORT);

  @DynamicPropertySource
  static void bankProperties(DynamicPropertyRegistry registry) {
    registry.add("bank.base-url", () -> "http://%s:%d".formatted(
        BANK_SIMULATOR.getHost(), BANK_SIMULATOR.getMappedPort(BANK_PORT)));
  }

  @Autowired
  private TestRestTemplate http;

  @ParameterizedTest(name = "card ending in {0} is {1}")
  @CsvSource({
      "1, AUTHORIZED", "3, AUTHORIZED", "5, AUTHORIZED", "7, AUTHORIZED", "9, AUTHORIZED",
      "2, DECLINED", "4, DECLINED", "6, DECLINED", "8, DECLINED",
  })
  void bankDecisionIsReturnedAndCanBeRetrieved(int lastDigit, PaymentStatus expected) {
    ResponseEntity<Payment> created = http.postForEntity("/payments",
        aPaymentRequest().cardNumber("222240534324887" + lastDigit).build(), Payment.class);

    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    Payment payment = created.getBody();
    assertThat(payment.status()).isEqualTo(expected);
    assertThat(payment.cardNumberLastFour()).isEqualTo("887" + lastDigit);

    ResponseEntity<Payment> retrieved =
        http.getForEntity(created.getHeaders().getLocation(), Payment.class);
    assertThat(retrieved.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(retrieved.getBody()).isEqualTo(payment);
  }

  @Test
  void bankOutageReturns502() {
    ResponseEntity<ErrorResponse> response = http.postForEntity("/payments",
        aPaymentRequest().cardNumber(BANK_ERROR_CARD).build(), ErrorResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
  }

  @Test
  void invalidPaymentIsRejected() {
    ResponseEntity<RejectedPaymentResponse> response = http.postForEntity("/payments",
        aPaymentRequest().cardNumber("123").build(), RejectedPaymentResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody().status()).isEqualTo(PaymentStatus.REJECTED);
  }

  @Test
  void paymentOutcomesAreExposedAsPrometheusMetrics() {
    http.postForEntity("/payments", aPaymentRequest().build(), Payment.class);

    String metrics = http.getForObject("/actuator/prometheus", String.class);

    assertThat(metrics)
        .contains("gateway_payments_total{application=\"payment-gateway\",status=\"Authorized\"}")
        .contains("http_client_requests_seconds_count");
  }

  @Test
  void healthEndpointIsUp() {
    assertThat(http.getForObject("/actuator/health/readiness", String.class)).contains("UP");
  }
}
