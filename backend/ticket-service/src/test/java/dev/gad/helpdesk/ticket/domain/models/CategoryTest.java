package dev.gad.helpdesk.ticket.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.gad.helpdesk.ticket.domain.exception.InvalidCategoryNameException;

import org.junit.jupiter.api.Test;

class CategoryTest {
    @Test
    void normalizesValidNameWhenCreatingCategory() {
        Category category = Category.create("  Hardware  ");

        assertEquals("Hardware", category.name());
        assertTrue(category.active());
    }

    @Test
    void rejectsInvalidNamesWithoutWebValidation() {
        assertThrows(InvalidCategoryNameException.class, () -> Category.create(null));
        assertThrows(InvalidCategoryNameException.class, () -> Category.create("   "));
        assertThrows(InvalidCategoryNameException.class, () -> Category.create("A"));
        assertThrows(InvalidCategoryNameException.class, () -> Category.create("A".repeat(81)));
    }
}
