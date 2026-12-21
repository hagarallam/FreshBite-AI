package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;
import com.freshbite.support.MutableClockConfig;

/** Updating "My account" (F6 US4; data-model.md "Field rules"). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("My account: name, mobile and default address are checked like checkout and saved all or nothing (F6)")
class AccountServiceTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerPasswordHasher hasher;

    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        accounts.deleteAll();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    private static AccountForm form(String name, String mobile, String address) {
        AccountForm form = new AccountForm();
        form.setName(name);
        form.setMobile(mobile);
        form.setDefaultAddress(address);
        return form;
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    private FormErrorsView errors(AccountForm form) {
        AccountUpdateResult result = accountService.update(sara.getId(), form);
        assertThat(result).isInstanceOf(AccountUpdateResult.Invalid.class);
        return new FormErrorsView(((AccountUpdateResult.Invalid) result).errors().fields());
    }

    private record FormErrorsView(java.util.Map<String, String> fields) {
    }

    @Test
    @DisplayName("The account page shows the email, name, mobile and default address")
    void view() {
        AccountView view = accountService.view(sara.getId()).orElseThrow();

        assertThat(view).isEqualTo(new AccountView("sara@example.com", AccountFixtures.NAME, AccountFixtures.MOBILE,
                AccountFixtures.ADDRESS));
    }

    @Test
    @DisplayName("New valid details are saved; the mobile 0507654321 is stored as +971507654321")
    void saved() {
        AccountUpdateResult result = accountService.update(sara.getId(),
                form("  Sara Ali ", "0507654321", " Apartment 804, Marina Gate 1, Dubai Marina "));

        assertThat(result).isInstanceOf(AccountUpdateResult.Saved.class);
        assertThat(((AccountUpdateResult.Saved) result).view())
                .isEqualTo(new AccountView("sara@example.com", "Sara Ali", "+971507654321",
                        "Apartment 804, Marina Gate 1, Dubai Marina"));
        CustomerAccount after = reload();
        assertThat(after.getName()).isEqualTo("Sara Ali");
        assertThat(after.getMobile()).isEqualTo("+971507654321");
        assertThat(after.getDefaultAddress()).isEqualTo("Apartment 804, Marina Gate 1, Dubai Marina");
    }

    @Test
    @DisplayName("A blank default address removes it")
    void blankAddressRemoves() {
        accountService.update(sara.getId(), form("Sara Hassan", "0501234567", "  "));

        assertThat(reload().getDefaultAddress()).isNull();
    }

    @ParameterizedTest(name = "name \"{0}\"")
    @ValueSource(strings = {"", "S", "Sara 2"})
    @DisplayName("A wrong name gets \"Enter your name (2 to 80 characters).\" and nothing changes")
    void wrongName(String name) {
        assertThat(errors(form(name, "0507654321", "Villa 1, Jumeirah, Dubai")).fields())
                .containsExactly(java.util.Map.entry("name", UserMessages.NAME_INVALID));
        assertThat(reload().getMobile()).isEqualTo(AccountFixtures.MOBILE);
    }

    @ParameterizedTest(name = "mobile \"{0}\"")
    @ValueSource(strings = {"", "0511234567", "050 123 4567"})
    @DisplayName("A wrong mobile gets \"Enter a UAE mobile number, e.g. 0501234567 or +971501234567.\" and nothing changes")
    void wrongMobile(String mobile) {
        assertThat(errors(form("Sara Ali", mobile, "Villa 1, Jumeirah, Dubai")).fields())
                .containsExactly(java.util.Map.entry("mobile", UserMessages.MOBILE_INVALID));
        assertThat(reload().getName()).isEqualTo(AccountFixtures.NAME);
    }

    @Test
    @DisplayName("A default address of 1 to 4 characters gets \"Enter your delivery address (5 to 300 characters).\"")
    void wrongAddress() {
        assertThat(errors(form("Sara Ali", "0507654321", "Vila")).fields())
                .containsExactly(java.util.Map.entry("defaultAddress", UserMessages.ADDRESS_INVALID));
        assertThat(reload().getDefaultAddress()).isEqualTo(AccountFixtures.ADDRESS);
    }

    @Test
    @DisplayName("Every wrong field is reported at once, in form order, and nothing is saved")
    void allOrNothing() {
        assertThat(errors(form("S", "123", "Vila")).fields().keySet())
                .containsExactly("name", "mobile", "defaultAddress");

        CustomerAccount after = reload();
        assertThat(after.getName()).isEqualTo(AccountFixtures.NAME);
        assertThat(after.getMobile()).isEqualTo(AccountFixtures.MOBILE);
        assertThat(after.getDefaultAddress()).isEqualTo(AccountFixtures.ADDRESS);
    }

    @Test
    @DisplayName("The email never changes, and past orders keep the details they were placed with")
    void emailAndOrdersUnchanged() {
        CustomerOrder order = new CustomerOrder(UUID.randomUUID().toString(), AccountFixtures.NAME,
                AccountFixtures.MOBILE, AccountFixtures.ADDRESS, PaymentMethod.CASH, OrderStatus.NEW,
                MutableClockConfig.START);
        order.linkToCustomer(sara.getId());
        order.addLine(1L, "Koshari", new java.math.BigDecimal("65.00"), 1);
        CustomerOrder saved = orders.saveAndFlush(order);

        accountService.update(sara.getId(), form("Sara Ali", "0507654321", "Apartment 804, Dubai Marina"));

        assertThat(reload().getEmail()).isEqualTo("sara@example.com");
        CustomerOrder after = orders.findById(saved.getId()).orElseThrow();
        assertThat(after.getCustomerName()).isEqualTo(AccountFixtures.NAME);
        assertThat(after.getMobile()).isEqualTo(AccountFixtures.MOBILE);
        assertThat(after.getAddress()).isEqualTo(AccountFixtures.ADDRESS);
    }
}
