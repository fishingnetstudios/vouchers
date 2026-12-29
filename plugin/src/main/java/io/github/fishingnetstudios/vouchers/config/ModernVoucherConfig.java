package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Describe;
import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Shape;
import io.github.fishingnetstudios.ghe.config.model.ItemStackConfig;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

@Shape(discriminator = "customItemSchema", value = "MODERN")
public final class ModernVoucherConfig extends VoucherConfig {
  @Describe(
      """
      Ghe item definition used when custom-item-schema is MODERN.
      The rendered item keeps its own name and lore when supplied.
      """)
  @Optional
  public @Nullable ItemStackConfig customItem;

  @Override
  public @Nullable ItemStack buildCustomItem(Material icon) {
    return customItem == null ? null : customItem.render();
  }
}
