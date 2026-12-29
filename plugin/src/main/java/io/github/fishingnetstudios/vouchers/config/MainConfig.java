package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Denormalizer;
import io.github.fishingnetstudios.config.meta.Describe;
import io.github.fishingnetstudios.config.meta.Exclude;
import io.github.fishingnetstudios.config.meta.Optional;
import java.time.format.DateTimeFormatter;
import org.bukkit.Material;
import org.bukkit.Sound;

public class MainConfig {
  @Describe("Reserved for development. This flag currently has no effect.")
  @Optional
  public boolean devMode;

  @Describe(
      """
      Use 0 to disable debug logs, 1 for reward summaries or 2 for detailed checks.
      Level 2 logs commands and conditions before and after placeholder expansion.
      """)
  @Optional
  public int debugLevel;

  @Describe("Material used when a voucher omits icon. Defaults to PAPER.")
  @Optional
  public Material defaultVoucherIcon = Material.PAPER;

  @Describe(
      """
      Sound played once to the player after a successful redemption, even in bulk.
      Defaults to ENTITY_PLAYER_LEVELUP.
      """)
  @Optional
  public Sound defaultUseSound = Sound.ENTITY_PLAYER_LEVELUP;

  @Describe(
      """
      Lines appended below the voucher description.
      Use an empty list to omit the footer.
      Custom items with their own lore skip both the description and footer.
      """)
  public String[] defaultVoucherFooter;

  @Describe(
      """
      Keep the items if no reward qualifies across the entire redemption.
      This checks reward selection before execution, so a failed command does not refund
      items.
      """)
  @Optional
  public boolean preventNoRewards;

  @Describe(
      """
      Set to true to skip redemption when the interaction event already denies use of the
      held item.
      By default, Vouchers still checks the item.
      """)
  @Optional
  public boolean ignoreDeniedInteract;

  @Describe(
      """
      Java DateTimeFormatter pattern for voucher log timestamps.
      The bundled pattern dd/MM/yyyy HH:mm:ss uses a 24-hour clock.
      """)
  @Optional
  private String dateFormat;

  @Exclude public DateTimeFormatter dateTimeFormat;

  @Describe(
      """
      Seconds allowed for a second right-click on the same voucher type when double-check is
      enabled.
      The bundled value is 3.
      Update the prompt in messages.yml if you change it.
      """)
  @Optional
  public int doubleCheckTimeout;

  @Denormalizer("dateFormat")
  private String parseDateFormat(String value) {
    String pattern = value == null ? "dd/MM/yyyy HH:mm:ss" : value;
    dateTimeFormat = DateTimeFormatter.ofPattern(pattern);
    return pattern;
  }
}
