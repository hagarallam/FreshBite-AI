package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Default profile, so the local sample data (data.sql) is loaded. */
@SpringBootTest
@DisplayName("Sample data for local runs")
class SampleDataTest {

    @Autowired
    private MenuItemRepository repository;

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
    @DisplayName("The sample data has Koshari at 65.00 and Basbousa at 30.00 for the F1 and F2 examples")
    void hasExampleDishes() {
        List<MenuItem> all = repository.findAll();

        assertThat(all).anyMatch(item -> item.getName().equals("Koshari")
                && item.getPrice().toPlainString().equals("65.00") && item.isActive());
        assertThat(all).anyMatch(item -> item.getName().equals("Basbousa")
                && item.getPrice().toPlainString().equals("30.00") && item.isActive());
    }
}
