package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class BankSimulatorClient implements AcquiringBank {

  private static final Logger LOG = LoggerFactory.getLogger(BankSimulatorClient.class);

  private final RestClient restClient;

  public BankSimulatorClient(RestClient.Builder restClientBuilder, BankProperties properties) {
    this.restClient = restClientBuilder.baseUrl(properties.baseUrl().toString()).build();
  }

  @Override
  public PaymentStatus authorize(PostPaymentRequest request) {
    BankPaymentResponse response = send(BankPaymentRequest.from(request));
    LOG.info("Acquiring bank responded authorized={} authorizationCode={}",
        response.authorized(), response.authorizationCode());
    return response.authorized() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED;
  }

  private BankPaymentResponse send(BankPaymentRequest bankRequest) {
    try {
      BankPaymentResponse response = restClient.post()
          .uri("/payments")
          .body(bankRequest)
          .retrieve()
          .body(BankPaymentResponse.class);
      if (response == null) {
        throw new RestClientException("Empty response body");
      }
      return response;
    } catch (RestClientException e) {
      throw new AcquiringBankException("Acquiring bank call failed: " + e.getMessage(), e);
    }
  }
}
