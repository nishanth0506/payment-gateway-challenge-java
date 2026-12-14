package com.checkout.payment.gateway.exception;

import static java.util.Comparator.comparing;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsLast;

import com.checkout.payment.gateway.bank.AcquiringBankException;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import com.checkout.payment.gateway.model.RejectedPaymentResponse.Violation;
import com.checkout.payment.gateway.observability.PaymentMetrics;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies.NamingBase;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class CommonExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(CommonExceptionHandler.class);
  private static final String REJECTED_MESSAGE = "Invalid payment request";

  private final PaymentMetrics paymentMetrics;
  private final ObjectMapper objectMapper;

  public CommonExceptionHandler(PaymentMetrics paymentMetrics, ObjectMapper objectMapper) {
    this.paymentMetrics = paymentMetrics;
    this.objectMapper = objectMapper;
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<RejectedPaymentResponse> handleInvalidRequest(
      MethodArgumentNotValidException ex) {
    Stream<Violation> fieldViolations = ex.getBindingResult().getFieldErrors().stream()
        .map(error -> new Violation(toJsonName(error.getField()), error.getDefaultMessage()));
    Stream<Violation> crossFieldViolations = ex.getBindingResult().getGlobalErrors().stream()
        .map(error -> new Violation(null, error.getDefaultMessage()));
    return reject(Stream.concat(fieldViolations, crossFieldViolations)
        .sorted(comparing(Violation::field, nullsLast(naturalOrder()))
            .thenComparing(Violation::message))
        .toList());
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<RejectedPaymentResponse> handleUnreadableRequest(
      HttpMessageNotReadableException ex) {
    if (ex.getCause() instanceof JsonMappingException mappingException
        && !mappingException.getPath().isEmpty()) {
      String field = mappingException.getPath().stream()
          .map(JsonMappingException.Reference::getFieldName)
          .collect(Collectors.joining("."));
      return reject(List.of(new Violation(field, "has an invalid type or format")));
    }
    return reject(List.of(new Violation(null, "request body is missing or is not valid JSON")));
  }

  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<ErrorResponse> handlePaymentNotFound(PaymentNotFoundException ex) {
    LOG.info(ex.getMessage());
    return error(HttpStatus.NOT_FOUND, "Payment not found");
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
    return error(HttpStatus.BAD_REQUEST, "Invalid value for '" + ex.getName() + "'");
  }

  @ExceptionHandler(AcquiringBankException.class)
  public ResponseEntity<ErrorResponse> handleAcquiringBankFailure(AcquiringBankException ex) {
    LOG.error("Payment could not be processed by the acquiring bank", ex);
    return error(HttpStatus.BAD_GATEWAY,
        "The acquiring bank is unavailable, the payment was not processed. Please retry later");
  }

  private ResponseEntity<RejectedPaymentResponse> reject(List<Violation> violations) {
    LOG.warn("Payment rejected: {}", violations);
    paymentMetrics.recordPayment(PaymentStatus.REJECTED);
    return ResponseEntity.badRequest()
        .body(new RejectedPaymentResponse(REJECTED_MESSAGE, violations));
  }

  private static ResponseEntity<ErrorResponse> error(HttpStatus status, String message) {
    return ResponseEntity.status(status).body(new ErrorResponse(message));
  }

  private String toJsonName(String javaField) {
    return objectMapper.getPropertyNamingStrategy() instanceof NamingBase naming
        ? naming.translate(javaField)
        : javaField;
  }
}
