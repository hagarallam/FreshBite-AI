package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Reading dishes from the database")
class MenuItemRepositoryTest {

    @Autowired
    private MenuItemRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    @DisplayName("Only visible dishes are returned, ordered by name A to Z")
    void onlyVisibleDishesByName() {
        entityManager.persist(dish("Sugarcane Juice", Category.DRINKS, true));
        entityManager.persist(dish("Fatta", Category.MAINS, false));
        entityManager.persist(dish("Basbousa", Category.DESSERTS, true));
        entityManager.persist(dish("Koshari", Category.MAINS, true));
        entityManager.flush();

        List<String> names = repository.findByActiveTrueOrderByNameAsc().stream()
                .map(MenuItem::getName)
                .toList();

        assertThat(names).containsExactly("Basbousa", "Koshari", "Sugarcane Juice");
    }

    @Test
    @DisplayName("A price of 65.00 is read back as 65.00, with 2 decimals")
    void priceKeepsTwoDecimals() {
        MenuItem saved = entityManager.persistFlushFind(dish("Koshari", Category.MAINS, true));
        entityManager.clear();

        MenuItem read = repository.findById(saved.getId()).orElseThrow();

        assertThat(read.getPrice().toPlainString()).isEqualTo("65.00");
    }

    @Test
    @DisplayName("Locking dishes for an order returns only the asked-for dishes, hidden ones too, in id order")
    void lockForOrderInIdOrder() {
        MenuItem first = entityManager.persist(dish("Koshari", Category.MAINS, true));
        MenuItem second = entityManager.persist(dish("Fatta", Category.MAINS, false));
        entityManager.persist(dish("Basbousa", Category.DESSERTS, true));
        entityManager.flush();

        List<MenuItem> locked = repository.findAllByIdInForUpdate(List.of(second.getId(), first.getId()));

        assertThat(locked).extracting(MenuItem::getName).containsExactly("Koshari", "Fatta");
    }

    @Test
    @DisplayName("A dish made without a portion is served \"per plate\"")
    void portionDefaultsToPlate() {
        MenuItem saved = entityManager.persistFlushFind(dish("Koshari", Category.MAINS, true));
        entityManager.clear();

        MenuItem read = repository.findById(saved.getId()).orElseThrow();

        assertThat(read.getPortion()).isEqualTo(Portion.PLATE);
        assertThat(read.getPortion().text()).isEqualTo("per plate");
    }

    @Test
    @DisplayName("A dish's portion is stored by name and read back the same (per glass)")
    void portionIsStoredByName() {
        MenuItem drink = new MenuItem("Karkadeh", "Fake description", Category.DRINKS, new BigDecimal("12.00"), 10,
                true, Portion.GLASS);
        MenuItem saved = entityManager.persistFlushFind(drink);
        entityManager.clear();

        MenuItem read = repository.findById(saved.getId()).orElseThrow();
        Object stored = entityManager.getEntityManager()
                .createNativeQuery("select portion from menu_item where id = :id")
                .setParameter("id", saved.getId())
                .getSingleResult();

        assertThat(read.getPortion()).isEqualTo(Portion.GLASS);
        assertThat(stored).isEqualTo("GLASS");
    }

    @Test
    @DisplayName("Every portion reads as plain English: per plate, per sandwich, per piece, per glass, per bowl")
    void portionTexts() {
        assertThat(Portion.values()).extracting(Portion::text)
                .containsExactly("per plate", "per sandwich", "per piece", "per glass", "per bowl");
    }

    @Test
    @DisplayName("The same-name check ignores capital letters (feature 008, FR-004)")
    void sameNameIgnoresCapitals() {
        entityManager.persistAndFlush(dish("Koshari", Category.MAINS, true));

        assertThat(repository.existsSameName("koshari")).isTrue();
    }

    @Test
    @DisplayName("The same-name check also finds a name stored with spaces around it (added earlier with SQL)")
    void sameNameIgnoresStoredSpaces() {
        entityManager.persistAndFlush(dish("  Mahshi ", Category.MAINS, true));

        assertThat(repository.existsSameName("mahshi")).isTrue();
    }

    @Test
    @DisplayName("The same-name check includes hidden dishes")
    void sameNameIncludesHiddenDishes() {
        entityManager.persistAndFlush(dish("Fatta", Category.MAINS, false));

        assertThat(repository.existsSameName("fatta")).isTrue();
    }

    @Test
    @DisplayName("The same-name check finds nothing for a different or longer name")
    void sameNameNoMatch() {
        entityManager.persistAndFlush(dish("Koshari", Category.MAINS, true));

        assertThat(repository.existsSameName("koshari special")).isFalse();
        assertThat(repository.existsSameName("kosh")).isFalse();
    }

    private static MenuItem dish(String name, Category category, boolean active) {
        return new MenuItem(name, "Fake description", category, new BigDecimal("65.00"), 10, active);
    }
}
