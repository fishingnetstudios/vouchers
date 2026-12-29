package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Shape;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

@Shape(discriminator = "customItemSchema", value = "LEGACY")
public final class LegacyVoucherConfig extends VoucherConfig {
    @Optional
    public @Nullable LegacyItem customItem;

    @Override
    public @Nullable ItemStack buildCustomItem(Material icon) {
        return customItem == null ? null : customItem.build(icon);
    }
}
