package com.checkout.payment.gateway.bank;

import static com.checkout.payment.gateway.support.PaymentRequestFixture.aPaymentRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.checkout.payment.gateway.enums.PaymentStatus;
import java.net.SocketTimeoutException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.client.ResponseActions;

@RestClientTest(BankSimulatorClient.class)
class BankSimulatorClientTest {

  @TestConfiguration
  @EnableConfigurationProperties(BankProperties.class)
  static class Config {

  }

  @Autowired
  private BankSimulatorClient client;
  @Autowired
  private MockRestServiceServer bank;

  @Test
  void sendsRequestInTheBankWireFormat() {
    expectBankCall()
        .andExpect(content().json("""
            {
              "card_number": "2222405343248877",
              "expiry_date": "04/2030",
              "currency": "GBP",
              "amount": 100,
              "cvv": "123"
            }""", JsonCompareMode.STRICT))
        .andRespond(bankDecision(true));

    client.authorize(aPaymentRequest().build());

    bank.verify();
  }

  @Test
  void mapsAuthorizedResponse() {
    expectBankCall().andRespond(bankDecision(true));

    assertThat(client.authorize(aPaymentRequest().build())).isEqualTo(PaymentStatus.AUTHORIZED);
  }

  @Test
  void mapsUnauthorizedResponseToDeclined() {
    expectBankCall().andRespond(bankDecision(false));

    assertThat(client.authorize(aPaymentRequest().build())).isEqualTo(PaymentStatus.DECLINED);
  }

  static Stream<Arguments> bankFailures() {
    return Stream.of(
        Arguments.of("service unavailable", withStatus(HttpStatus.SERVICE_UNAVAILABLE)),
        Arguments.of("bad request", withBadRequest()),
        Arguments.of("empty body", withSuccess()),
        Arguments.of("timeout", withException(new SocketTimeoutException("Read timed out"))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("bankFailures")
  void translatesBankFailuresToAcquiringBankException(String name, ResponseCreator response) {
    expectBankCall().andRespond(response);

    assertThatThrownBy(() -> client.authorize(aPaymentRequest().build()))
        .isInstanceOf(AcquiringBankException.class);
  }

  private ResponseActions expectBankCall() {
    return bank.expect(requestTo("http://localhost:8080/payments"))
        .andExpect(method(HttpMethod.POST));
  }

  private static ResponseCreator bankDecision(boolean authorized) {
    return withSuccess("""
        {"authorized": %s, "authorization_code": "0bb07405-6d44-4b50-a14f-7ae0beff13ad"}
        """.formatted(authorized), MediaType.APPLICATION_JSON);
  }
}
