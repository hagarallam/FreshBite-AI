package com.freshbite.order;

/**
 * What the customer typed on the checkout page, exactly as typed, so the page can show it again
 * after an error (F3). Only these fields are read from the request; prices, totals and quantities
 * are never taken from the browser (FR-013, data-model.md "Form object: CheckoutForm").
 *
 * <p>Since C-5 (006 US5) there is no name or mobile: they come from the customer's account, and a
 * name or mobile sent by the browser is never bound. {@code saveAddress} is true only when the
 * "Save as my default address" box was ticked; an unticked box sends nothing, which leaves it false.
 */
public class CheckoutForm {

    private String address;
    private String paymentMethod;
    private boolean saveAddress;
    private String checkoutToken;

    public CheckoutForm() {
    }

    public CheckoutForm(String address, String paymentMethod) {
        this(address, paymentMethod, false);
    }

    public CheckoutForm(String address, String paymentMethod, boolean saveAddress) {
        this.address = address;
        this.paymentMethod = paymentMethod;
        this.saveAddress = saveAddress;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public boolean isSaveAddress() {
        return saveAddress;
    }

    public void setSaveAddress(boolean saveAddress) {
        this.saveAddress = saveAddress;
    }

    public String getCheckoutToken() {
        return checkoutToken;
    }

    public void setCheckoutToken(String checkoutToken) {
        this.checkoutToken = checkoutToken;
    }
}
