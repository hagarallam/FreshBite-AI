package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Choosing the payment gateway at startup, and refusing unsafe settings (F4, research.md R2)")
class PaymentGatewayConfigTest {

    private static final String TEST_KEY = "sk_test_madeUpForTestsOnly";
    private static final String LIVE_KEY = "sk_live_madeUpForTestsOnly";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PaymentGatewayConfig.class)
            .withBean(Clock.class, Clock::systemUTC);

    private ApplicationContextRunner prod() {
        return runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"));
    }

    @Test
    @DisplayName("prod with no Stripe key refuses to start")
    void prodWithoutKey() {
        prod().run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("FRESHBITE_STRIPE_SECRET_KEY");
        });
    }

    @Test
    @DisplayName("prod with a key but no webhook secret refuses to start")
    void prodWithoutWebhookSecret() {
        prod().withPropertyValues("freshbite.stripe.secret-key=" + LIVE_KEY).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("FRESHBITE_STRIPE_WEBHOOK_SECRET");
        });
    }

    @Test
    @DisplayName("Outside prod a live key (sk_live_...) refuses to start")
    void liveKeyOutsideProd() {
        runner.withPropertyValues("freshbite.stripe.secret-key=" + LIVE_KEY).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("test key");
        });
    }

    @Test
    @DisplayName("No key: the practice page gateway")
    void noKey() {
        runner.withPropertyValues("freshbite.stripe.secret-key=").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(SimulatedPaymentGateway.class)
                    .doesNotHaveBean(StripePaymentGateway.class);
        });
    }

    @Test
    @DisplayName("A test key: the Stripe gateway")
    void testKey() {
        runner.withPropertyValues("freshbite.stripe.secret-key=" + TEST_KEY).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(StripePaymentGateway.class)
                    .doesNotHaveBean(SimulatedPaymentGateway.class);
        });
    }

    @Test
    @DisplayName("prod with a live key and a webhook secret: the Stripe gateway in live mode")
    void prodLive(CapturedOutput output) {
        prod().withPropertyValues("freshbite.stripe.secret-key=" + LIVE_KEY,
                "freshbite.stripe.webhook-secret=made-up-webhook-secret").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(StripePaymentGateway.class);
        });
        assertThat(output.getAll()).contains("Card payments: Stripe Checkout (live mode)");
    }

    @Test
    @DisplayName("The key never appears in the log output, whether startup works or fails")
    void keyNeverLogged(CapturedOutput output) {
        runner.withPropertyValues("freshbite.stripe.secret-key=" + TEST_KEY).run(context -> {
            assertThat(context).hasNotFailed();
        });
        runner.withPropertyValues("freshbite.stripe.secret-key=" + LIVE_KEY).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure().toString()).doesNotContain(LIVE_KEY);
        });

        assertThat(output.getAll()).contains("Card payments: Stripe Checkout (test mode)")
                .doesNotContain(TEST_KEY, LIVE_KEY, "madeUpForTestsOnly");
    }
}
