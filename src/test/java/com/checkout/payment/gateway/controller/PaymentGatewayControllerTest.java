package com.checkout.payment.gateway.controller;

import static com.checkout.payment.gateway.support.PaymentRequestFixture.FIXED_CLOCK;
import static com.checkout.payment.gateway.support.PaymentRequestFixture.aPaymentRequest;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.bank.AcquiringBankException;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.observability.PaymentMetrics;
import com.checkout.payment.gateway.service.PaymentGatewayService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(PaymentGatewayController.class)
class PaymentGatewayControllerTest {

  private static final String PAYMENTS = "/payments";

  @TestConfiguration
  static class Config {

    @Bean
    Clock clock() {
      return FIXED_CLOCK;
    }
  }

  @Autowired
  private MockMvc mvc;
  @Autowired
  private ObjectMapper objectMapper;
  @MockitoBean
  private PaymentGatewayService service;
  @MockitoBean
  private PaymentMetrics paymentMetrics;

  @Test
  void processedPaymentReturns201WithLocationAndMaskedCard() throws Exception {
    Payment payment = Payment.create(aPaymentRequest().build(), PaymentStatus.AUTHORIZED);
    when(service.processPayment(aPaymentRequest().build())).thenReturn(payment);

    postPayment(validBody())
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", endsWith(PAYMENTS + "/" + payment.id())))
        .andExpect(jsonPath("$.id").value(payment.id().toString()))
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"))
        .andExpect(jsonPath("$.expiry_month").value(4))
        .andExpect(jsonPath("$.expiry_year").value(2030))
        .andExpect(jsonPath("$.currency").value("GBP"))
        .andExpect(jsonPath("$.amount").value(100))
        .andExpect(jsonPath("$.card_number").doesNotExist())
        .andExpect(jsonPath("$.cvv").doesNotExist());
  }

  @Test
  void declinedPaymentIsStillCreated() throws Exception {
    when(service.processPayment(any()))
        .thenReturn(Payment.create(aPaymentRequest().build(), PaymentStatus.DECLINED));

    postPayment(validBody())
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void cardExpiringThisMonthIsAccepted() throws Exception {
    when(service.processPayment(any()))
        .thenReturn(Payment.create(aPaymentRequest().build(), PaymentStatus.AUTHORIZED));

    postPayment(body(aPaymentRequest().expiry(6, 2026).build()))
        .andExpect(status().isCreated());
  }

  static Stream<Arguments> invalidFields() {
    return Stream.of(
        Arguments.of("card_number", null),
        Arguments.of("card_number", "1234567890123"),
        Arguments.of("card_number", "12345678901234567890"),
        Arguments.of("card_number", "2222 4053 4324 8877"),
        Arguments.of("card_number", "22224053432488a7"),
        Arguments.of("expiry_month", null),
        Arguments.of("expiry_month", 0),
        Arguments.of("expiry_month", 13),
        Arguments.of("expiry_month", "April"),
        Arguments.of("expiry_year", null),
        Arguments.of("currency", null),
        Arguments.of("currency", ""),
        Arguments.of("currency", "JPY"),
        Arguments.of("currency", "gbp"),
        Arguments.of("currency", "GBPP"),
        Arguments.of("amount", null),
        Arguments.of("amount", 0),
        Arguments.of("amount", -100),
        Arguments.of("amount", 10.5),
        Arguments.of("amount", 10.0),
        Arguments.of("amount", "1050"),
        Arguments.of("amount", 2147483648L),
        Arguments.of("cvv", null),
        Arguments.of("cvv", "12"),
        Arguments.of("cvv", "12345"),
        Arguments.of("cvv", "12a"));
  }

  @ParameterizedTest(name = "{0}={1} is rejected")
  @MethodSource("invalidFields")
  void invalidFieldIsRejectedWithoutCallingTheBank(String field, Object value) throws Exception {
    Map<String, Object> body = validBody();
    if (value == null) {
      body.remove(field);
    } else {
      body.put(field, value);
    }

    assertRejected(postPayment(body))
        .andExpect(jsonPath("$.errors", hasSize(1)))
        .andExpect(jsonPath("$.errors[0].field").value(field))
        .andExpect(jsonPath("$.errors[0].message").isNotEmpty());
  }

  @Test
  void expiredCardIsRejected() throws Exception {
    assertRejected(postPayment(body(aPaymentRequest().expiry(5, 2026).build())))
        .andExpect(jsonPath("$.errors[0].field").doesNotExist())
        .andExpect(jsonPath("$.errors[0].message")
            .value("expiry_month and expiry_year must be in the future"));
  }

  @Test
  void everyInvalidFieldIsReported() throws Exception {
    assertRejected(postPayment(Map.of()))
        .andExpect(jsonPath("$.errors[*].field").value(org.hamcrest.Matchers.contains(
            "amount", "card_number", "currency", "cvv", "expiry_month", "expiry_year")));
  }

  @Test
  void malformedJsonIsRejected() throws Exception {
    assertRejected(mvc.perform(post(PAYMENTS).contentType(MediaType.APPLICATION_JSON)
        .content("{not json")))
        .andExpect(jsonPath("$.errors[0].message")
            .value("request body is missing or is not valid JSON"));
  }

  @Test
  void bankFailureReturns502() throws Exception {
    when(service.processPayment(any()))
        .thenThrow(new AcquiringBankException("503", new IOException()));

    postPayment(validBody())
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.message").isNotEmpty());
  }

  @Test
  void existingPaymentIsReturned() throws Exception {
    Payment payment = Payment.create(aPaymentRequest().build(), PaymentStatus.DECLINED);
    when(service.getPayment(payment.id())).thenReturn(payment);

    mvc.perform(get(PAYMENTS + "/" + payment.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(payment.id().toString()))
        .andExpect(jsonPath("$.status").value("Declined"))
        .andExpect(jsonPath("$.card_number_last_four").value("8877"));
  }

  @Test
  void unknownPaymentReturns404() throws Exception {
    UUID id = UUID.randomUUID();
    when(service.getPayment(id)).thenThrow(new PaymentNotFoundException(id));

    mvc.perform(get(PAYMENTS + "/" + id))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Payment not found"));
  }

  @Test
  void malformedPaymentIdReturns400() throws Exception {
    mvc.perform(get(PAYMENTS + "/not-a-uuid"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid value for 'id'"));
  }

  private ResultActions assertRejected(ResultActions result) throws Exception {
    verifyNoInteractions(service);
    verify(paymentMetrics).recordPayment(PaymentStatus.REJECTED);
    return result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"));
  }

  private ResultActions postPayment(Map<String, Object> body) throws Exception {
    return mvc.perform(post(PAYMENTS)
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(body)));
  }

  private Map<String, Object> validBody() {
    return body(aPaymentRequest().build());
  }

  private Map<String, Object> body(PostPaymentRequest request) {
    return objectMapper.convertValue(request, new TypeReference<>() {
    });
  }
}
