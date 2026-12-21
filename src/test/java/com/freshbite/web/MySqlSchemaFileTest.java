package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The MySQL schema (applied by hand; the app only validates it): the dish table of F1. */
@DisplayName("The MySQL schema file has the dish table")
class MySqlSchemaFileTest {

    private static String schema;

    @BeforeAll
    static void read() throws IOException {
        try (InputStream in = MySqlSchemaFileTest.class.getResourceAsStream("/db/mysql/schema.sql")) {
            assertThat(in).isNotNull();
            schema = new String(in.readAllBytes(), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        }
    }

    @Test
    @DisplayName("The schema has only the dish table (menu and cart, F1 and F2)")
    void onlyTheDishTable() {
        assertThat(schema.split("create table", -1)).hasSize(2);
        assertThat(schema).contains("create table if not exists menu_item (");
    }

    @Test
    @DisplayName("Dishes have a portion column (plate, sandwich, piece, glass or bowl), plate by default (006)")
    void dishPortion() {
        String table = statement("create table if not exists menu_item (");
        assertThat(table).contains("portion     varchar(10)   not null default 'plate'");
        assertThat(table).contains(
                "constraint chk_menu_item_portion check (portion in ('plate', 'sandwich', 'piece', 'glass', 'bowl'))");
    }

    @Test
    @DisplayName("The schema file says how to add the portion column to an existing database, and how to undo it (REL-3)")
    void portionUpgradeAndRollback() {
        assertThat(schema).contains("-- alter table menu_item add column portion varchar(10) not null default 'plate'");
        assertThat(schema).contains("-- alter table menu_item drop check chk_menu_item_portion, drop column portion;");
    }

    private static String statement(String start) {
        int from = schema.indexOf(start);
        assertThat(from).as(start).isNotNegative();
        return schema.substring(from, schema.indexOf(";", from));
    }
}
