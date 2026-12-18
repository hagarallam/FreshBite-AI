package com.freshbite.order;

/**
 * What the visitor typed on the checkout page, exactly as typed, so the page can show it again
 * after an error (F3). Only these fields are read from the request; prices, totals and quantities
 * are never taken from the browser (FR-013, data-model.md "Form object: CheckoutForm").
 */
public class CheckoutForm {

    private String name;
    private String mobile;
    private String address;
    private String paymentMethod;
    private String checkoutToken;

    public CheckoutForm() {
    }

    public CheckoutForm(String name, String mobile, String address, String paymentMethod) {
        this.name = name;
        this.mobile = mobile;
        this.address = address;
        this.paymentMethod = paymentMethod;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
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

    public String getCheckoutToken() {
        return checkoutToken;
    }

    public void setCheckoutToken(String checkoutToken) {
        this.checkoutToken = checkoutToken;
    }
}
