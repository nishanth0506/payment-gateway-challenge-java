package com.checkout.payment.gateway.bank;

import jakarta.validation.constraints.NotNull;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "bank")
public record BankProperties(@NotNull URI baseUrl) {

}
