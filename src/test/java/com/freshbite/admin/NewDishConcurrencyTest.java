package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;

/** Two add-dish forms with the same name at the same moment (spec Edge Cases, FR-004; research.md R3). */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Two staff tabs adding the same dish name at the same time add exactly one dish (F5)")
class NewDishConcurrencyTest {

    @Autowired
    private AdminMenuService service;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @BeforeEach
    void clear() {
        new StaffFixtures(orders, dishes).clear();
    }

    private static NewDishForm form(String name) {
        return new NewDishForm(name, "Molokhia with chicken and rice", "MAINS", "PLATE", "55", "10", "on");
    }

    @RepeatedTest(20)
    @DisplayName("Exactly one dish is added; the other form gets \"A dish with this name already exists.\"")
    void sameNameAtOnce() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<AddDishResult>> answers = new ArrayList<>();
            for (String name : new String[] {"Molokhia Special", "molokhia special"}) {
                answers.add(pool.submit(() -> {
                    start.await();
                    return service.add(form(name));
                }));
            }
            start.countDown();

            List<AddDishResult> results = new ArrayList<>();
            for (Future<AddDishResult> answer : answers) {
                results.add(answer.get(30, TimeUnit.SECONDS));
            }

            assertThat(results).filteredOn(AddDishResult.Added.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(AddDishResult.Invalid.class::isInstance).singleElement()
                    .extracting(r -> ((AddDishResult.Invalid) r).form().error("name"))
                    .isEqualTo(UserMessages.DISH_NAME_TAKEN);
            assertThat(dishes.count()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
