package io.github.fishingnetstudios.vouchers.config;

import io.github.fishingnetstudios.config.meta.Describe;
import io.github.fishingnetstudios.config.meta.Optional;
import io.github.fishingnetstudios.config.meta.Validate;

public class MessageConfig {
  @Describe(
      """
      Text before redemption errors and confirmation prompts.
      Include a trailing space to separate it from the message.
      Supports colors such as &e and &#72db8c.
      """)
  @Validate("not-null")
  public String prefix;

  @Describe(
      """
      Success lines sent without the prefix unless the voucher sets use-message.
      Use {voucher-name} for the display name and {bulk-size} for the number redeemed.
      PlaceholderAPI tokens such as %player_name% also work.
      """)
  @Validate("not-null")
  public String[] defaultUseMessage;

  @Describe(
      """
      Shown when prevent-no-rewards is enabled and no reward qualifies.
      The player keeps the items.
      """)
  @Validate("not-null")
  public String noRewardsGiven;

  @Describe("Shown when the ID stored on the item no longer matches an entry in vouchers.yml.")
  @Validate("not-null")
  public String invalidVoucher;

  @Describe(
      """
      Shown when the server runs out of uses for this voucher. {max} is the server-wide
      limit.
      """)
  @Validate("not-null")
  public String globalUsageLimit;

  @Describe(
      """
      Shown when the player reaches their personal limit. {max} is the limit selected for
      this player.
      """)
  @Validate("not-null")
  public String playerUsageLimit;

  @Describe(
      """
      Shown while the player must wait. {time} is the remaining duration in hours, minutes
      and seconds, such as 00:02:30.
      """)
  @Validate("not-null")
  public String inCooldown;

  @Describe(
      """
      Shown when the voucher condition is false, returns a non-boolean value or cannot be
      evaluated.
      """)
  @Optional
  public String conditionNotSatisfied = "&cYou do not satisfy the condition";

  @Describe("Shown when the voucher is bound to another player.")
  @Optional
  public String exclusivityNotSatisfied =
      "&cThis voucher is exclusive to someone else. You cannot use it!";

  @Describe(
      """
      Prompts the player to right-click again.
      Any duration in this message is plain text.
      Match it to double-check-timeout in config.yml.
      """)
  @Optional
  public String doubleCheck = "&bRight-click the voucher again to confirm!";

  @Describe(
      """
      Shown when a physical ID is required and the item lacks one or its ID has already been
      redeemed.
      """)
  @Optional
  public String physicalVoucherUsed = "&cThis voucher has been used before! Dupe?";
}
