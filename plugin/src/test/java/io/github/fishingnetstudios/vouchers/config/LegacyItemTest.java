package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.vouchers.util.ColorUtil;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LegacyItemTest {
    @Test void mapPreRegistryNames() {
        assertEquals("sharpness", LegacyItem.enchantmentName("damage_all"));
        assertEquals("sharpness", LegacyItem.enchantmentName("Damage All"));
        assertEquals("protection", LegacyItem.enchantmentName("protection-environmental"));
        assertEquals("fortune", LegacyItem.enchantmentName("LOOTBONUSBLOCKS"));
        assertEquals("custom:ice", LegacyItem.enchantmentName("custom:ice"));
    }

    @Test void preserveShortHexExpansion() {
        assertEquals(ColorUtil.colorize("&#abcabcText"), ColorUtil.colorize("&#abcText"));
    }
}
