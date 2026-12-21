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
    @DisplayName("The sample data has Koshari at 65.00 and Basbousa at 30.00 for the F1 and F2 examples")
    void hasExampleDishes() {
        List<MenuItem> all = repository.findAll();

        assertThat(all).anyMatch(item -> item.getName().equals("Koshari")
                && item.getPrice().toPlainString().equals("65.00") && item.isActive());
        assertThat(all).anyMatch(item -> item.getName().equals("Basbousa")
                && item.getPrice().toPlainString().equals("30.00") && item.isActive());
    }
}
