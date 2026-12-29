package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Describe;
import io.github.fishingnetstudios.config.meta.Discriminator;
import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Validate;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

public abstract class VoucherConfig {
  static final String DEFAULT_SCHEMA = "LEGACY";

  @Describe(
      """
      Display name used for {voucher-name} and for items without a custom name.
      Keep the top-level key in vouchers.yml stable because existing items use that key as
      their ID.
      """)
  @Validate("not-null")
  public String name;

  @Describe(
      """
      Lore lines above the default footer.
      Supports colors such as &a and &#72db8c.
      Custom lore replaces both the description and footer.
      """)
  @Optional
  public String[] description = new String[0];

  @Describe(
      """
      Item material, such as EXPERIENCE_BOTTLE.
      Falls back to default-voucher-icon in config.yml.
      A modern custom item supplies its own material.
      """)
  @Optional
  @Nullable public Material icon;

  @Describe(
      """
      Each item redeemed runs through this list independently.
      Write console commands without a leading slash.
      PlaceholderAPI expands tokens before reward selection.

      For example, [chance=0.25] exp give %player_name% 25 gives a 25% chance of extra
      experience.
      Use [permission=vip.rank] to require a permission or [delay=2] to wait two seconds.

      Use [player] to run a command as the player, [message] for chat or [sound] for audio.
      Add [broadcast] to send a message or sound to all players.
      """)
  @Validate("not-null")
  public String[] rewards;

  @Describe(
      """
      Selects the custom-item format.
      LEGACY (the default) reads the original item fields.
      MODERN uses Ghe's ItemStackConfig.
      Omit custom-item to use a simple icon.
      """)
  @Discriminator
  @Optional
  public String customItemSchema = DEFAULT_SCHEMA;

  public abstract @Nullable ItemStack buildCustomItem(Material icon);

  @Describe(
      """
      Set global for total uses across the server and default for uses per player.
      A missing or zero limit is unlimited.
      Each item counts separately.

      With {global: 100, default: 1, vip: 5}, players with vouchers.usage-limit.vip can
      redeem five items.
      The highest matching group value replaces default.
      """)
  @Optional
  @Nullable public Map<String, Integer> usageLimit;

  @Describe(
      """
      Seconds between uses per player.
      A positive cooldown limits redemption to one item at a time.
      Omit this field or use 0 for no wait.

      With {default: 180, vip: 60}, players with vouchers.cooldown.vip wait one minute.
      The lowest matching group value replaces default.
      """)
  @Optional
  @Nullable public Map<String, Integer> cooldown;

  @Describe(
      """
      EvalEx expression that must return true after PlaceholderAPI expansion.
      For example, "%player_level% >= 5" requires at least five levels.
      Omit this field to skip the check.
      """)
  @Optional
  @Nullable public String condition;

  @Describe(
      """
      Require another right-click for this voucher ID within double-check-timeout seconds.
      Set the prompt under double-check in messages.yml.
      """)
  @Optional
  public boolean doubleCheck;

  @Describe(
      """
      Give each issued item a unique, single-use ID and disable bulk redemption.
      Enabling this also rejects older items without an ID.
      """)
  @Optional
  public boolean physicalId;

  @Describe(
      """
      Replaces default-use-message from messages.yml.
      Supports {voucher-name}, {bulk-size} and PlaceholderAPI tokens.
      Use an empty list to suppress the success message.
      """)
  @Optional
  @Nullable public String[] useMessage;
}
