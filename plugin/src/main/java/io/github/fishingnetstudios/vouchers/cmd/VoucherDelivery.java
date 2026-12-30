package io.github.fishingnetstudios.vouchers.cmd;

import static org.bukkit.ChatColor.GREEN;
import static org.bukkit.ChatColor.RED;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.util.ColorUtil;
import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

record VoucherDelivery(
    Vouchers plugin,
    CommandSender sender,
    Player recipient,
    String id,
    Voucher voucher,
    int amount,
    UUID owner) {
  static final int MAX_AMOUNT = 256;
  private static final int BATCH_SIZE = 16;

  boolean schedule() {
    return schedule(0);
  }

  private boolean schedule(int delivered) {
    Runnable retired = () -> stopped(delivered, "Recipient disconnected");
    boolean accepted =
        recipient.getScheduler().execute(plugin, () -> deliver(delivered), retired, 1);
    if (!accepted) retired.run();
    return accepted;
  }

  private void stopped(int delivered, String reason) {
    if (plugin.isEnabled()) {
      plugin.reply(
          sender,
          RED + reason + ". Given " + delivered + " of " + amount + " vouchers (" + id + ")");
    }
  }

  private void deliver(int delivered) {
    int end = Math.min(amount, delivered + BATCH_SIZE);
    while (delivered < end) {
      if (!plugin.isEnabled()) return;
      if (!recipient.isOnline()
          || plugin.getServer().getPlayer(recipient.getUniqueId()) != recipient) {
        stopped(delivered, "Recipient disconnected");
        return;
      }
      if (plugin.vouchersManager.getVouchers().get(id) != voucher) {
        stopped(delivered, "Voucher changed");
        return;
      }
      ItemStack item = plugin.vouchersManager.buildVoucher(id, voucher);
      if (owner != null) item = plugin.vouchersManager.changeExclusivity(item, owner);
      int count = voucher.hasPhysicalId() ? 1 : Math.min(end - delivered, item.getMaxStackSize());
      if (count <= 0) {
        stopped(delivered, "Invalid voucher stack size");
        return;
      }
      item.setAmount(count);
      for (ItemStack leftover : recipient.getInventory().addItem(item).values()) {
        if (!leftover.isEmpty()) recipient.getWorld().dropItem(recipient.getLocation(), leftover);
      }
      // Inventory.addItem may change the supplied stack's amount.
      delivered += count;
    }
    if (delivered < amount) {
      schedule(delivered);
      return;
    }
    plugin.reply(
        sender,
        GREEN
            + "Given "
            + amount
            + " of "
            + ColorUtil.colorize(voucher.getName())
            + GREEN
            + " to "
            + recipient.getName());
  }
}
