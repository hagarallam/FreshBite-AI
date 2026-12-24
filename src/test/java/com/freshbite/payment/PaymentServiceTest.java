package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.freshbite.account.AccountFixtures;
import com.freshbite.cart.Cart;
import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;
import com.freshbite.order.PlaceOrderResult;

@DisplayName("Card payment rules (F4)")
class PaymentServiceTest extends CardOrderTestBase {

    @Nested
    @DisplayName("Card placement")
    class CardPlacement {

        @Test
        @DisplayName("A card order waits for payment, is not paid, keeps its payment session, takes the stock and empties the cart")
        void cardOrderWaits() {
            Cart cart = new Cart();
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, basbousa.getId());

            PlaceOrderResult result = orderService.placeOrder(cart, CARD_FORM, BASE_URL, AccountFixtures.buyer(accounts));

            assertThat(result).isInstanceOf(PlaceOrderResult.Placed.class);
            PlaceOrderResult.Placed placed = (PlaceOrderResult.Placed) result;
            CustomerOrder order = order(placed.orderId());
            assertThat(order.getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
            assertThat(order.getPaymentMethod()).isEqualTo(PaymentMethod.CARD);
            assertThat(order.isPaid()).isFalse();
            assertThat(order.getTotal()).isEqualByComparingTo("160.00");
            assertThat(order.getStripeSessionId()).startsWith("cs_test_fake_");
            assertThat(placed.awaitingPayment()).isTrue();
            assertThat(placed.redirect()).isEqualTo(FakePaymentGateway.REDIRECT_PREFIX + order.getStripeSessionId());
            assertThat(gateway.createdFor()).containsExactly(order.getPublicId());
            assertThat(stockOf(koshari)).isEqualTo(28);
            assertThat(stockOf(basbousa)).isEqualTo(19);
            assertThat(cart.lines()).isEmpty();
        }

        @Test
        @DisplayName("A cash order never opens a payment page")
        void cashNeverAsksTheProvider() {
            CustomerOrder order = place(CASH_FORM, new Cart());

            assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);
            assertThat(order.getStripeSessionId()).isNull();
            assertThat(gateway.createdFor()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Provider down")
    class ProviderDown {

        @Test
        @DisplayName("Provider unreachable: \"Card payment is unavailable right now. Please choose cash on delivery.\", no order, stock and cart unchanged")
        void nothingCreated() {
            gateway.unavailable(true);
            Cart cart = new Cart();
            cartService.addOne(cart, koshari.getId());
            cartService.addOne(cart, koshari.getId());

            PlaceOrderResult result = orderService.placeOrder(cart, CARD_FORM, BASE_URL, AccountFixtures.buyer(accounts));

            assertThat(result).isEqualTo(new PlaceOrderResult.CardUnavailable(
                    "Card payment is unavailable right now. Please choose cash on delivery."));
            assertThat(orders.count()).isZero();
            assertThat(stockOf(koshari)).isEqualTo(30);
            assertThat(cart.lines()).isEqualTo(Map.of(koshari.getId(), 2));
        }

        @Test
        @DisplayName("While the provider is down, cash orders still work")
        void cashStillWorks() {
            gateway.unavailable(true);

            CustomerOrder order = place(CASH_FORM, new Cart());

            assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);
        }
    }

    @Nested
    @DisplayName("Return page")
    class Return {

        @Test
        @DisplayName("The provider says PAID: the order becomes Received (NEW) and paid")
        void paid() {
            CustomerOrder order = placeCardOrder();
            gateway.answer(order.getStripeSessionId(), ProviderStatus.PAID);

            PaymentService.ReturnResult result = paymentService.confirmReturn(order.getStripeSessionId());

            assertThat(result).isEqualTo(new PaymentService.ReturnResult(PaymentService.ReturnOutcome.PAID,
                    order.getId()));
            CustomerOrder after = order(order.getPublicId());
            assertThat(after.getStatus()).isEqualTo(OrderStatus.NEW);
            assertThat(after.isPaid()).isTrue();
        }

        @Test
        @DisplayName("Confirmed twice (return page and webhook): the order changes once and stays NEW and paid")
        void paidTwice() {
            CustomerOrder order = placeCardOrder();
            gateway.answer(order.getStripeSessionId(), ProviderStatus.PAID);

            paymentService.confirmReturn(order.getStripeSessionId());
            paymentService.markPaid(order.getStripeSessionId());
            paymentService.confirmReturn(order.getStripeSessionId());

            CustomerOrder after = order(order.getPublicId());
            assertThat(after.getStatus()).isEqualTo(OrderStatus.NEW);
            assertThat(after.isPaid()).isTrue();
            assertThat(stockOf(koshari)).isEqualTo(28);
        }

        @Test
        @DisplayName("Opening the return address by hand while the payment is open never marks the order paid")
        void notPaidByReturnUrl() {
            CustomerOrder order = placeCardOrder();

            PaymentService.ReturnResult result = paymentService.confirmReturn(order.getStripeSessionId());

            assertThat(result.outcome()).isEqualTo(PaymentService.ReturnOutcome.NOT_PAID);
            CustomerOrder after = order(order.getPublicId());
            assertThat(after.getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
            assertThat(after.isPaid()).isFalse();
        }

        @Test
        @DisplayName("An unknown payment session (cs_test_fake) changes nothing")
        void unknownSession() {
            CustomerOrder order = placeCardOrder();

            assertThat(paymentService.confirmReturn("cs_test_fake").outcome())
                    .isEqualTo(PaymentService.ReturnOutcome.UNKNOWN);
            assertThat(paymentService.confirmReturn("").outcome()).isEqualTo(PaymentService.ReturnOutcome.UNKNOWN);
            assertThat(paymentService.confirmReturn(null).outcome()).isEqualTo(PaymentService.ReturnOutcome.UNKNOWN);
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        }

        @Test
        @DisplayName("Provider unreachable on return: treated as not paid, the order keeps waiting")
        void unreachableOnReturn() {
            CustomerOrder order = placeCardOrder();
            gateway.unavailable(true);

            assertThat(paymentService.confirmReturn(order.getStripeSessionId()).outcome())
                    .isEqualTo(PaymentService.ReturnOutcome.NOT_PAID);
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        }
    }

    @Nested
    @DisplayName("Cancel and Back")
    class Cancel {

        @Test
        @DisplayName("Cancelled: status CANCELLED, not paid, stock returned, payment page closed, lines and details given back")
        void cancelled() {
            CustomerOrder order = placeCardOrder();

            PaymentService.CancelResult result = paymentService.cancelByCustomer(String.valueOf(order.getId()));

            assertThat(result.outcome()).isEqualTo(PaymentService.CancelOutcome.CANCELLED);
            assertThat(result.lines()).isEqualTo(Map.of(koshari.getId(), 2, basbousa.getId(), 1));
            assertThat(result.prefill()).isEqualTo(new PaymentService.Prefill(ADDRESS));
            CustomerOrder after = order(order.getPublicId());
            assertThat(after.getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(after.isPaid()).isFalse();
            assertThat(stockOf(koshari)).isEqualTo(30);
            assertThat(stockOf(basbousa)).isEqualTo(20);
            assertThat(gateway.expired()).containsExactly(order.getStripeSessionId());
            assertThat(UserMessages.PAYMENT_FAILED)
                    .isEqualTo("Payment failed. Try another card or choose cash on delivery.");
        }

        @Test
        @DisplayName("The provider already says PAID: the order is marked paid, not cancelled, and the stock stays taken")
        void alreadyPaid() {
            CustomerOrder order = placeCardOrder();
            gateway.answer(order.getStripeSessionId(), ProviderStatus.PAID);

            PaymentService.CancelResult result = paymentService.cancelByCustomer(String.valueOf(order.getId()));

            assertThat(result.outcome()).isEqualTo(PaymentService.CancelOutcome.PAID);
            CustomerOrder after = order(order.getPublicId());
            assertThat(after.getStatus()).isEqualTo(OrderStatus.NEW);
            assertThat(after.isPaid()).isTrue();
            assertThat(stockOf(koshari)).isEqualTo(28);
            assertThat(gateway.expired()).isEmpty();
        }

        @Test
        @DisplayName("The payment completes while the page is being closed: paid, never cancelled")
        void paidDuringExpire() {
            CustomerOrder order = placeCardOrder();
            gateway.paidDuringExpire(true);

            assertThat(paymentService.cancelByCustomer(String.valueOf(order.getId())).outcome())
                    .isEqualTo(PaymentService.CancelOutcome.PAID);
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.NEW);
            assertThat(stockOf(koshari)).isEqualTo(28);
        }

        @Test
        @DisplayName("An order already cancelled or paid is not changed again")
        void notPending() {
            CustomerOrder order = placeCardOrder();
            paymentService.cancelByCustomer(String.valueOf(order.getId()));

            PaymentService.CancelResult again = paymentService.cancelByCustomer(String.valueOf(order.getId()));

            assertThat(again.outcome()).isEqualTo(PaymentService.CancelOutcome.NOT_PENDING);
            assertThat(stockOf(koshari)).isEqualTo(30);   // returned once, not twice
        }

        @Test
        @DisplayName("Provider unreachable on cancel: nothing changes, the order keeps waiting")
        void unreachableOnCancel() {
            CustomerOrder order = placeCardOrder();
            gateway.unavailable(true);

            assertThat(paymentService.cancelByCustomer(String.valueOf(order.getId())).outcome())
                    .isEqualTo(PaymentService.CancelOutcome.UNAVAILABLE);
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
            assertThat(stockOf(koshari)).isEqualTo(28);
        }

        @Test
        @DisplayName("An unknown or malformed order link is \"Order not found.\"")
        void unknownOrder() {
            assertThatThrownBy(() -> paymentService.cancelByCustomer("6f1c2b0e-8f2a-4c1e-9b7d-3a5e2d1c0b9a"))
                    .isInstanceOf(OrderNotFoundException.class);
            assertThatThrownBy(() -> paymentService.cancelByCustomer("999999999")).isInstanceOf(OrderNotFoundException.class);
            assertThatThrownBy(() -> paymentService.cancelByCustomer(null)).isInstanceOf(OrderNotFoundException.class);
        }

        @Test
        @DisplayName("Stock comes back even for a dish hidden meanwhile, and never above 10,000")
        void hiddenDishAndCap() {
            CustomerOrder order = placeCardOrder();
            hide(basbousa);
            setStock(koshari, 9_999);

            paymentService.cancelByCustomer(String.valueOf(order.getId()));

            assertThat(stockOf(basbousa)).isEqualTo(20);
            assertThat(stockOf(koshari)).isEqualTo(10_000);
        }
    }

    @Nested
    @DisplayName("Paid after cancel")
    class PaidAfterCancel {

        @Test
        @DisplayName("A payment confirmed after the cancel: stays CANCELLED, paid = true, payment session kept, stock unchanged")
        void paidAfterCancel() {
            CustomerOrder order = placeCardOrder();
            paymentService.cancelByCustomer(String.valueOf(order.getId()));

            assertThat(paymentService.markPaid(order.getStripeSessionId())).contains(order.getId());

            CustomerOrder after = order(order.getPublicId());
            assertThat(after.getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(after.isPaid()).isTrue();
            assertThat(after.getStripeSessionId()).isEqualTo(order.getStripeSessionId());
            assertThat(stockOf(koshari)).isEqualTo(30);
        }

        @Test
        @DisplayName("A confirmation for an unknown payment session changes nothing")
        void unknownSession() {
            assertThat(paymentService.markPaid("cs_test_fake")).isEmpty();
        }
    }
}
