package com.freshbite.account;

/**
 * What the customer typed on "My account", exactly as typed (F6 US4). Only these three fields are
 * read from the request; the email can never be changed from the website.
 */
public class AccountForm {

    private String name;
    private String mobile;
    private String defaultAddress;

    public static AccountForm of(AccountView view) {
        AccountForm form = new AccountForm();
        form.name = view.name();
        form.mobile = view.mobile();
        form.defaultAddress = view.defaultAddress();
        return form;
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

    public String getDefaultAddress() {
        return defaultAddress;
    }

    public void setDefaultAddress(String defaultAddress) {
        this.defaultAddress = defaultAddress;
    }

    /** Never the personal details (PRI-3). */
    @Override
    public String toString() {
        return "AccountForm";
    }
}
