package com.freshbite.payment;

import java.time.Clock;
import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Chooses the payment gateway at startup and refuses unsafe settings (research.md R2):
 * <ul>
 *   <li>no Stripe key: the practice page, except in the {@code prod} profile, which refuses to start;</li>
 *   <li>a Stripe key outside {@code prod} must be a test key ({@code sk_test_} or {@code rk_test_});</li>
 *   <li>{@code prod} with a key also needs the webhook secret.</li>
 * </ul>
 * The key comes only from {@code FRESHBITE_STRIPE_SECRET_KEY} and is never logged (SEC-1).
 */
@Configuration
public class PaymentGatewayConfig {

    private static final Logger log = LoggerFactory.getLogger(PaymentGatewayConfig.class);

    static final String SECRET_KEY = "freshbite.stripe.secret-key";
    static final String WEBHOOK_SECRET = "freshbite.stripe.webhook-secret";

    @Bean
    @Conditional(StripeKeySet.class)
    StripePaymentGateway stripePaymentGateway(Environment environment) {
        String key = environment.getProperty(SECRET_KEY, "");
        boolean prod = isProd(environment);
        if (!prod && !(key.startsWith("sk_test_") || key.startsWith("rk_test_"))) {
            throw new IllegalStateException("Outside the prod profile FRESHBITE_STRIPE_SECRET_KEY must be a Stripe "
                    + "test key (sk_test_...). Live keys are for production only.");
        }
        if (prod && !StringUtils.hasText(environment.getProperty(WEBHOOK_SECRET))) {
            throw new IllegalStateException("The prod profile needs FRESHBITE_STRIPE_WEBHOOK_SECRET as well as the "
                    + "Stripe key.");
        }
        log.info("Card payments: Stripe Checkout ({} mode)", key.startsWith("sk_live_") || key.startsWith("rk_live_")
                ? "live" : "test");
        return new StripePaymentGateway(key);
    }

    @Bean
    @Conditional(NoStripeKey.class)
    SimulatedPaymentGateway simulatedPaymentGateway(Environment environment, Clock clock) {
        if (isProd(environment)) {
            throw new IllegalStateException("The prod profile needs FRESHBITE_STRIPE_SECRET_KEY: the practice "
                    + "payment page is for local runs only.");
        }
        log.info("Card payments: practice payment page (no Stripe key set; no real money is taken)");
        return new SimulatedPaymentGateway(clock);
    }

    private static boolean isProd(Environment environment) {
        return Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }

    static final class StripeKeySet implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return StringUtils.hasText(context.getEnvironment().getProperty(SECRET_KEY));
        }
    }

    /** Also on {@link SimulatedPaymentController}: its routes exist only with the practice gateway (R11). */
    static final class NoStripeKey implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return !StringUtils.hasText(context.getEnvironment().getProperty(SECRET_KEY));
        }
    }
}
