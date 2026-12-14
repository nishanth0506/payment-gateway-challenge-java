package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.model.PostPaymentRequest;

public interface AcquiringBank {

  PaymentStatus authorize(PostPaymentRequest request);
}
