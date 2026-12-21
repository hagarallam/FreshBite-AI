package com.freshbite.payment;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Import this in a test to use {@link FakePaymentGateway} instead of the practice gateway. */
@TestConfiguration
public class FakeGatewayConfig {

    @Bean
    @Primary
    FakePaymentGateway fakePaymentGateway() {
        return new FakePaymentGateway();
    }
}
