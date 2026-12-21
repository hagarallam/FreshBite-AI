package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderLine;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/** Default profile, so the local sample data (data.sql) is loaded. */
@SpringBootTest
@DisplayName("Sample data for local runs")
class SampleDataTest {

    @Autowired
    private MenuItemRepository repository;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private Clock clock;

    @Test
    @DisplayName("The sample data has at least one visible dish that is sold out")
    void hasSoldOutDish() {
        List<MenuItem> all = repository.findAll();

        assertThat(all).anyMatch(item -> item.isActive() && item.getStock() == 0);
    }

    @Test
    @DisplayName("The sample data has at least one hidden dish")
    void hasHiddenDish() {
        List<MenuItem> all = repository.findAll();

        assertThat(all).anyMatch(item -> !item.isActive());
    }

    @Test
    @DisplayName("The sample orders cover every counted status and the cancelled cases, all within the last 10 days (F8)")
    void sampleOrdersCoverTheReportCases() {
        List<CustomerOrder> all = orders.findAll();
        Instant now = clock.instant();

        assertThat(all).hasSize(28);
        assertThat(all).allMatch(o -> o.getCreatedAt().isBefore(now)
                && o.getCreatedAt().isAfter(now.minus(Duration.ofDays(10))));
        for (OrderStatus status : List.of(OrderStatus.NEW, OrderStatus.PREPARING, OrderStatus.OUT_FOR_DELIVERY,
                OrderStatus.DELIVERED)) {
            assertThat(all).as(status.name()).anyMatch(o -> o.getStatus() == status);
        }
        assertThat(all).anyMatch(o -> o.getStatus() == OrderStatus.CANCELLED && o.getPaymentMethod() == PaymentMethod.CASH);
        assertThat(all).anyMatch(o -> o.getStatus() == OrderStatus.CANCELLED && o.getPaymentMethod() == PaymentMethod.CARD
                && o.isPaid());
        assertThat(all).anyMatch(o -> o.getStatus() == OrderStatus.CANCELLED && o.getPaymentMethod() == PaymentMethod.CARD
                && !o.isPaid());
        assertThat(all).anyMatch(o -> o.getPaymentMethod() == PaymentMethod.CARD && o.isPaid()
                && o.getStatus() != OrderStatus.CANCELLED);
        assertThat(all).noneMatch(o -> o.getStatus() == OrderStatus.AWAITING_PAYMENT);
    }

    @Test
    @DisplayName("Each sample order has an FB number, and a total equal to its copied lines, including Koshari at an older 60.00 (F8)")
    @Transactional
    void sampleOrdersAreConsistent() {
        List<CustomerOrder> all = orders.findAll();

        assertThat(all).allMatch(o -> o.getOrderNumber() != null && o.getOrderNumber().matches("FB-[0-9]{4,}"));
        assertThat(all).allMatch(o -> o.getTotal().compareTo(o.getLines().stream().map(OrderLine::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)) == 0);
        assertThat(all).flatMap(CustomerOrder::getLines).anyMatch(l -> l.getItemName().equals("Koshari")
                && l.getUnitPrice().toPlainString().equals("60.00"));
        assertThat(all).flatMap(CustomerOrder::getLines).extracting(OrderLine::getItemName)
                .contains("Hawawshi", "Fatta");
    }

    @Test
    @DisplayName("The sample orders leave stock alone: Hawawshi is still sold out and Fatta still hidden (F8)")
    void sampleOrdersKeepStock() {
        List<MenuItem> all = repository.findAll();

        assertThat(all).anyMatch(item -> item.getName().equals("Hawawshi") && item.getStock() == 0 && item.isActive());
        assertThat(all).anyMatch(item -> item.getName().equals("Fatta") && !item.isActive() && item.getStock() == 8);
        assertThat(all).anyMatch(item -> item.getName().equals("Koshari") && item.getStock() == 30);
    }

    @Test
    @DisplayName("The sample menu has at least 24 visible dishes and at least 5 in each category (F1, UI-11)")
    void richMenu() {
        List<MenuItem> visible = repository.findAll().stream().filter(MenuItem::isActive).toList();

        assertThat(visible).hasSizeGreaterThanOrEqualTo(24);
        for (Category category : Category.values()) {
            assertThat(visible).as(category.displayName()).filteredOn(item -> item.getCategory() == category)
                    .hasSizeGreaterThanOrEqualTo(5);
        }
        assertThat(repository.findAll()).extracting(MenuItem::getName).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("Every sample dish has a portion, and drinks are sold by the glass (data-model.md MenuItem.portion)")
    void everyDishHasAPortion() {
        List<MenuItem> all = repository.findAll();

        assertThat(all).allMatch(item -> item.getPortion() != null);
        assertThat(all).filteredOn(item -> item.getCategory() == Category.DRINKS)
                .allMatch(item -> item.getPortion() == Portion.GLASS);
        assertThat(all).filteredOn(item -> item.getCategory() == Category.SANDWICHES)
                .allMatch(item -> item.getPortion() == Portion.SANDWICH);
        assertThat(all).anyMatch(item -> item.getName().equals("Koshari") && item.getPortion() == Portion.PLATE);
        assertThat(all).anyMatch(item -> item.getName().equals("Basbousa") && item.getPortion() == Portion.PIECE);
        assertThat(all).anyMatch(item -> item.getName().equals("Om Ali") && item.getPortion() == Portion.BOWL);
    }

    @Test
    @DisplayName("Every sample order line still points at an existing dish (F8)")
    @Transactional
    void sampleOrderLinesResolve() {
        List<OrderLine> lines = orders.findAll().stream().flatMap(o -> o.getLines().stream()).toList();
        List<String> names = repository.findAll().stream().map(MenuItem::getName).toList();

        assertThat(lines).isNotEmpty();
        assertThat(lines).allMatch(line -> line.getMenuItemId() > 0 && names.contains(line.getItemName()));
    }

    @Test
    @DisplayName("The sample data has Koshari at 65.00 and Basbousa at 30.00 for the F1 and F2 examples")
    void hasExampleDishes() {
        List<MenuItem> all = repository.findAll();

        assertThat(all).anyMatch(item -> item.getName().equals("Koshari")
                && item.getPrice().toPlainString().equals("65.00") && item.isActive());
        assertThat(all).anyMatch(item -> item.getName().equals("Basbousa")
                && item.getPrice().toPlainString().equals("30.00") && item.isActive());
    }
}
