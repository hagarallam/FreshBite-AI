package com.freshbite.menu;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The prod profile's starting menu (db/starting-menu.sql) is the same list of dishes as the local
 * sample menu in data.sql, and holds nothing else: no orders, no customers (Lab 6.4).
 */
@DisplayName("The starting menu for a new production database: the same dishes as locally, and nothing else")
class StartingMenuTest {

    private static final String DISH_INSERT =
            "INSERT INTO menu_item (name, description, category, price, stock, active, portion) VALUES";

    @Test
    @DisplayName("Its dish rows are exactly the dish rows of data.sql (28 dishes)")
    void sameDishesAsDataSql() throws IOException {
        List<String> starting = dishRows(read("src/main/resources/db/starting-menu.sql"));
        List<String> sample = dishRows(read("src/main/resources/data.sql"));

        assertThat(starting).hasSize(28).containsExactlyElementsOf(sample);
    }

    @Test
    @DisplayName("It only inserts dishes: one statement, no orders, customers, updates or deletes")
    void onlyDishes() throws IOException {
        String sql = read("src/main/resources/db/starting-menu.sql");
        String statements = sql.lines().filter(line -> !line.startsWith("--")).reduce("", (a, b) -> a + b + "\n");

        assertThat(statements.toLowerCase()).containsOnlyOnce("insert into")
                .doesNotContain("customer", "order_line", "update ", "delete ", "drop ", "truncate ");
        assertThat(statements.chars().filter(c -> c == ';').count()).isEqualTo(1);
    }

    private static List<String> dishRows(String sql) {
        int start = sql.indexOf(DISH_INSERT);
        assertThat(start).as("menu_item insert").isNotNegative();
        int end = sql.indexOf(";\n", start) >= 0 ? sql.indexOf(";\n", start) : sql.indexOf(";\r\n", start);
        return sql.substring(start + DISH_INSERT.length(), end).lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .map(line -> line.endsWith(",") ? line.substring(0, line.length() - 1) : line)
                .toList();
    }

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8);
    }
}
