package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The MySQL schema (applied by hand; the app only validates it) has the F6 customer table and the
 * customer link on orders (specs/004-customer-accounts/data-model.md "MySQL schema additions").
 */
@DisplayName("The MySQL schema file has the customer table and the order-to-customer link (F6, F7)")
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
    @DisplayName("The customer table has every column of the data model")
    void customerColumns() {
        String table = statement("create table if not exists customer (");
        for (String column : new String[] {"id ", "name ", "email ", "mobile ", "default_address ", "password_hash ",
                "failed_attempts ", "locked_until ", "must_choose_new_password ", "temp_password_expires_at ",
                "created_at "}) {
            assertThat(table).contains("    " + column);
        }
        assertThat(table).contains("email                     varchar(254)  not null");
        assertThat(table).contains("default_address           varchar(300)  null");
        assertThat(table).contains("password_hash             varchar(60)   not null");
    }

    @Test
    @DisplayName("Emails are unique and the wrong-password count stays between 0 and 4")
    void customerConstraints() {
        String table = statement("create table if not exists customer (");
        assertThat(table).contains("constraint uq_customer_email unique (email)");
        assertThat(table).contains("constraint ck_customer_failed check (failed_attempts between 0 and 4)");
    }

    @Test
    @DisplayName("Orders link to the customer with a foreign key and have an index for \"My orders\"")
    void orderLink() {
        String table = statement("create table if not exists customer_order (");
        assertThat(table).contains("constraint fk_order_customer foreign key (customer_id) references customer (id)");
        assertThat(table).contains("index ix_order_customer (customer_id, created_at, id)");
    }

    @Test
    @DisplayName("The customer table is created before the order table that refers to it")
    void order() {
        assertThat(schema.indexOf("create table if not exists customer ("))
                .isPositive()
                .isLessThan(schema.indexOf("create table if not exists customer_order ("));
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
