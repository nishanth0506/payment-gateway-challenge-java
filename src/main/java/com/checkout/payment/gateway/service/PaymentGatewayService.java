package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.bank.AcquiringBank;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.model.Payment;
import com.checkout.payment.gateway.model.PostPaymentRequest;
import com.checkout.payment.gateway.observability.PaymentMetrics;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentGatewayService {

  private static final Logger LOG = LoggerFactory.getLogger(PaymentGatewayService.class);

  private final AcquiringBank acquiringBank;
  private final PaymentsRepository paymentsRepository;
  private final PaymentMetrics paymentMetrics;

  public PaymentGatewayService(AcquiringBank acquiringBank, PaymentsRepository paymentsRepository,
      PaymentMetrics paymentMetrics) {
    this.acquiringBank = acquiringBank;
    this.paymentsRepository = paymentsRepository;
    this.paymentMetrics = paymentMetrics;
  }

  public Payment processPayment(PostPaymentRequest request) {
    PaymentStatus status = acquiringBank.authorize(request);
    Payment payment = Payment.create(request, status);
    paymentsRepository.save(payment);
    paymentMetrics.recordPayment(status);
    LOG.info("Processed payment id={} status={} currency={} amount={}",
        payment.id(), status.getName(), payment.currency(), payment.amount());
    return payment;
  }

  public Payment getPayment(UUID id) {
    return paymentsRepository.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
  }
}
