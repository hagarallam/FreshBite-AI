package com.freshbite.payment;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every minute: card orders still waiting for payment after 30 minutes are settled (FR-040,
 * research.md R10). Paid ones become NEW; the rest are cancelled and their stock returned.
 * Tests switch it off ({@code freshbite.jobs.unpaid-orders.enabled=false}) and call
 * {@link PaymentService#cancelExpiredUnpaid} with a fixed time instead.
 */
@Component
@ConditionalOnProperty(name = "freshbite.jobs.unpaid-orders.enabled", havingValue = "true", matchIfMissing = true)
public class UnpaidOrderJob {

    private static final Logger log = LoggerFactory.getLogger(UnpaidOrderJob.class);

    private final PaymentService paymentService;
    private final Clock clock;

    public UnpaidOrderJob(PaymentService paymentService, Clock clock) {
        this.paymentService = paymentService;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void run() {
        int settled = paymentService.cancelExpiredUnpaid(clock.instant());
        if (settled > 0) {
            log.info("Unpaid card orders settled: {}", settled);
        }
    }
}
