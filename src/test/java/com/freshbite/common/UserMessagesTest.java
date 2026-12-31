package com.freshbite.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Feature 008 messages match docs/REQUIREMENTS.md F5 word for word")
class UserMessagesTest {

    private static String requirements;

    @BeforeAll
    static void readRequirements() throws IOException {
        requirements = Files.readString(Path.of("docs", "REQUIREMENTS.md"), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("The add-dish field messages are written in F5 exactly as the site shows them")
    void addDishFieldMessages() {
        assertThat(requirements)
                .contains("\"" + UserMessages.DISH_NAME_INVALID + "\"")
                .contains("\"" + UserMessages.DISH_NAME_TAKEN + "\"")
                .contains("\"" + UserMessages.DISH_DESCRIPTION_INVALID + "\"")
                .contains("\"" + UserMessages.CHOOSE_CATEGORY + "\"")
                .contains("\"" + UserMessages.CHOOSE_PORTION + "\"");
    }

    @Test
    @DisplayName("The photo messages are written in F5 exactly as the site shows them")
    void photoMessages() {
        assertThat(requirements)
                .contains("\"" + UserMessages.PHOTO_TYPE_INVALID + "\"")
                .contains("\"" + UserMessages.PHOTO_TOO_LARGE + "\"")
                .contains("\"" + UserMessages.PHOTO_SAVED + "\"")
                .contains("\"" + UserMessages.PHOTO_REMOVED + "\"");
    }

    @Test
    @DisplayName("\"[name] added.\" and \"Remove the photo of [item]?\" fill in the dish name and match F5")
    void messagesWithADishName() {
        assertThat(UserMessages.dishAdded("Hawawshi with Cheese")).isEqualTo("Hawawshi with Cheese added.");
        assertThat(UserMessages.removePhotoQuestion("Koshari")).isEqualTo("Remove the photo of Koshari?");
        assertThat(requirements)
                .contains("\"" + UserMessages.dishAdded("[name]") + "\"")
                .contains("\"" + UserMessages.removePhotoQuestion("[item]") + "\"");
    }

    @Test
    @DisplayName("The add form reuses the existing F5 price and stock messages")
    void priceAndStockMessagesAreTheExistingOnes() {
        assertThat(requirements)
                .contains("\"" + UserMessages.PRICE_INVALID + "\"")
                .contains("\"" + UserMessages.STOCK_INVALID + "\"");
    }
}
