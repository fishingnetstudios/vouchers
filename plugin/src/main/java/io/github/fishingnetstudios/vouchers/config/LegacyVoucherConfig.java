package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Describe;
import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Shape;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

@Shape(discriminator = "customItemSchema", value = "LEGACY")
public final class LegacyVoucherConfig extends VoucherConfig {
  @Describe(
      """
      Original item format.
      If material is omitted, the item uses the voucher icon.
      Set name or lore to override the generated display name or lore.
      """)
  @Optional
  public @Nullable LegacyItem customItem;

  @Override
  public @Nullable ItemStack buildCustomItem(Material icon) {
    return customItem == null ? null : customItem.build(icon);
  }
}
