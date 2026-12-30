package io.github.fishingnetstudios.vouchers.api.event;

import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Fired synchronously on the player's owning thread before committing a redemption.
 * Treat the shared voucher definition as read-only. Cancellation prevents use claims,
 * item consumption and rewards. An uncancelled attempt can still fail final checks.
 */
public class VoucherRedeemEvent extends PlayerEvent implements Cancellable {
  private static final HandlerList handlers = new HandlerList();

  private final Voucher voucher;
  private final ItemStack itemStack;
  private final int expectedBulkSize;
  private final int actualBulkSize;
  private boolean cancelled;

  public VoucherRedeemEvent(
      @NotNull Player who,
      Voucher voucher,
      @Nullable ItemStack itemStack,
      int expectedBulkSize,
      int actualBulkSize) {
    super(who);
    this.voucher = voucher;
    this.itemStack = itemStack == null ? null : itemStack.clone();
    this.expectedBulkSize = expectedBulkSize;
    this.actualBulkSize = actualBulkSize;
  }

  @NotNull public Voucher getVoucher() {
    return voucher;
  }

  /**
   * Returns a fresh, mutable copy of the original item. Changes to it do not affect
   * the player's inventory, other listeners or the amount redeemed.
   * @return the item stack or {@code null} if the voucher used is virtual
   */
  @Nullable public ItemStack getItemStack() {
    return itemStack == null ? null : itemStack.clone();
  }

  /**
   * Gets the expected size of bulk operation
   * @return bulk size
   */
  public int getExpectedBulkSize() {
    return expectedBulkSize;
  }

  /**
   * Gets the actual size of bulk operation
   * @return bulk size
   */
  public int getActualBulkSize() {
    return actualBulkSize;
  }

  @NotNull @Override
  public HandlerList getHandlers() {
    return handlers;
  }

  @NotNull public static HandlerList getHandlerList() {
    return handlers;
  }

  @Override
  public boolean isCancelled() {
    return cancelled;
  }

  @Override
  public void setCancelled(boolean cancel) {
    cancelled = cancel;
  }
}
