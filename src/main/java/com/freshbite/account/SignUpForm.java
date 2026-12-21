package com.freshbite.account;

/**
 * What the visitor typed on the sign-up page, exactly as typed (F6). Only these five fields are
 * read from the request (FR-011): no role, id or anything else can be posted.
 */
public class SignUpForm {

    private String name;
    private String email;
    private String mobile;
    private String password;
    private String defaultAddress;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getDefaultAddress() {
        return defaultAddress;
    }

    public void setDefaultAddress(String defaultAddress) {
        this.defaultAddress = defaultAddress;
    }

    /** The password is never shown again on the page after an error. */
    public void forgetPassword() {
        this.password = null;
    }

    /** Never the password or the personal details (PRI-3). */
    @Override
    public String toString() {
        return "SignUpForm";
    }
}
