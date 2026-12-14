package com.checkout.payment.gateway.controller;

import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import com.checkout.payment.gateway.service.PaymentGatewayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/payments")
@Tag(name = "Payments")
public class PaymentGatewayController {

  private final PaymentGatewayService paymentGatewayService;

  public PaymentGatewayController(PaymentGatewayService paymentGatewayService) {
    this.paymentGatewayService = paymentGatewayService;
  }

  @PostMapping
  @Operation(summary = "Process a card payment through the acquiring bank")
  @ApiResponse(responseCode = "201",
      description = "Payment processed by the bank; status is Authorized or Declined")
  @ApiResponse(responseCode = "400", description = "Payment Rejected: the request is invalid "
      + "and was not sent to the bank",
      content = @Content(schema = @Schema(implementation = RejectedPaymentResponse.class)))
  @ApiResponse(responseCode = "502", description = "The acquiring bank is unavailable",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ResponseEntity<Payment> processPayment(@Valid @RequestBody PostPaymentRequest request) {
    Payment payment = paymentGatewayService.processPayment(request);
    URI location = ServletUriComponentsBuilder.fromCurrentRequest()
        .path("/{id}")
        .buildAndExpand(payment.id())
        .toUri();
    return ResponseEntity.created(location).body(payment);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Retrieve a previously processed payment")
  @ApiResponse(responseCode = "200", description = "Payment found")
  @ApiResponse(responseCode = "404", description = "Payment not found",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public Payment getPayment(@PathVariable UUID id) {
    return paymentGatewayService.getPayment(id);
  }
}
