package com.freshbite.payment;

import java.util.Optional;

import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.util.UriComponentsBuilder;

import com.freshbite.common.AedFormat;

/**
 * The practice payment page (contracts/ui-routes.md "Practice payment page"; research.md R11).
 * It exists only when no Stripe key is set: with a key these routes are not served at all.
 *
 * <p>It has no input fields: there is nothing to type, and no card data ever reaches this site
 * (SEC-5). "Pay" only marks the practice session paid; the order itself still becomes paid
 * through the same return page and {@link PaymentService} as a real Stripe payment.
 */
@Controller
@Conditional(PaymentGatewayConfig.NoStripeKey.class)
public class SimulatedPaymentController {

    private final SimulatedPaymentGateway gateway;

    public SimulatedPaymentController(SimulatedPaymentGateway gateway) {
        this.gateway = gateway;
    }

    @GetMapping("/payment/simulated/{sessionId}")
    public String page(@PathVariable("sessionId") String sessionId, Model model) {
        Optional<SimulatedPaymentGateway.PracticeSession> practice = gateway.current(sessionId)
                .filter(s -> s.state() == SimulatedPaymentGateway.State.OPEN);
        if (practice.isEmpty()) {
            return PaymentController.notConfirmed(model);   // unknown, expired or already used (FR-028, FR-040)
        }
        SimulatedPaymentGateway.PracticeSession session = practice.get();
        model.addAttribute("sessionId", session.sessionId());
        model.addAttribute("orderNumber", session.orderNumber());
        model.addAttribute("amountText", AedFormat.format(session.amount()));
        model.addAttribute("noIndex", true);
        return "payment/simulated";
    }

    @PostMapping("/payment/simulated/{sessionId}/pay")
    public Object pay(@PathVariable("sessionId") String sessionId, Model model) {
        if (!gateway.markPaidByVisitor(sessionId)) {
            return PaymentController.notConfirmed(model);
        }
        return PaymentController.seeOther(UriComponentsBuilder.fromPath("/payment/return")
                .queryParam("session_id", sessionId).build().encode().toUriString());
    }

    @PostMapping("/payment/simulated/{sessionId}/cancel")
    public Object cancel(@PathVariable("sessionId") String sessionId, Model model) {
        Optional<SimulatedPaymentGateway.PracticeSession> practice = gateway.current(sessionId);
        if (practice.isEmpty()) {
            return PaymentController.notConfirmed(model);
        }
        return PaymentController.seeOther(UriComponentsBuilder.fromPath("/payment/cancel")
                .queryParam("order", practice.get().publicId()).build().encode().toUriString());
    }
}
