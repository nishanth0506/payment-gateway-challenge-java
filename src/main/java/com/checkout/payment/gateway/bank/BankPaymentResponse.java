package com.checkout.payment.gateway.bank;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
record BankPaymentResponse(boolean authorized, String authorizationCode) {

}
