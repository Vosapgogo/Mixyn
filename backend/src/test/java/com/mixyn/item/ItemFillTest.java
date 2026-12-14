package com.mixyn.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ItemFillTest {

    @Test
    void fillsOnlyWhatIsStillEmpty() {
        Item item = new Item(1L, "a.png", ItemType.JEANS, null, List.of());
        item.setMaterial(ItemMaterial.LEATHER); // the user's own choice
        assertTrue(item.missesFabric());

        item.fill(ItemPattern.SOLID, ItemMaterial.DENIM, List.of("Spring", "Summer", "Autumn", "Winter"));

        assertEquals(ItemMaterial.LEATHER, item.getMaterial());
        assertEquals(ItemPattern.SOLID, item.getPattern());
        assertEquals("All", item.getSeason());
        assertFalse(item.missesFabric());
    }
}
