package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Shape;
import io.github.fishingnetstudios.ghe.config.model.ItemStackConfig;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

@Shape(discriminator = "customItemSchema", value = "MODERN")
public final class ModernVoucherConfig extends VoucherConfig {
    @Optional
    public @Nullable ItemStackConfig customItem;

    @Override
    public @Nullable ItemStack buildCustomItem(Material icon) {
        return customItem == null ? null : customItem.render();
    }
}
