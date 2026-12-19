package com.freshbite.account;

/**
 * A customer's own details as shown to them: "My account" and the filled-in checkout (F6). The
 * mobile is the stored international form; the default address may be null.
 */
public record AccountView(String email, String name, String mobile, String defaultAddress) {

    static AccountView of(CustomerAccount account) {
        return new AccountView(account.getEmail(), account.getName(), account.getMobile(),
                account.getDefaultAddress());
    }

    /** Never the personal details (PRI-3). */
    @Override
    public String toString() {
        return "AccountView";
    }
}
