package io.github.fishingnetstudios.vouchers.listener;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.data.PlayerData;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.api.event.VoucherRedeemEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class PlayerListener implements Listener {
  private final Vouchers plugin;
  private final Set<UUID> redeeming = ConcurrentHashMap.newKeySet();

  public PlayerListener(Vouchers plugin) {
    this.plugin = plugin;
  }

  @EventHandler
  private void quit(PlayerQuitEvent e) {
    plugin.vouchersManager.cleanData(e.getPlayer().getUniqueId());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void interact(PlayerInteractEvent e) {
    if ((e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.RIGHT_CLICK_AIR)
        || e.getHand() != EquipmentSlot.HAND) return;
    if (e.useItemInHand() == Event.Result.DENY && plugin.settings().main().ignoreDeniedInteract)
      return;

    ItemStack item = e.getItem();
    if (item == null || item.isEmpty()) return;
    String id = plugin.vouchersManager.scanVoucher(item);
    if (id == null) return;

    Voucher voucher = plugin.vouchersManager.getVouchers().get(id);
    if (voucher == null) {
      plugin.msg(e.getPlayer(), plugin.settings().messages().invalidVoucher);
      return;
    }
    e.setCancelled(true);
    Player player = e.getPlayer();
    UUID playerId = player.getUniqueId();
    if (!redeeming.add(playerId)) return;
    try {
      redeem(player, id, voucher, item.clone(), player.getInventory().getHeldItemSlot());
    } finally {
      redeeming.remove(playerId);
    }
  }

  private boolean currentSession(Player player, PlayerData data) {
    return plugin.isEnabled()
        && player.isOnline()
        && player.isValid()
        && plugin.getServer().getPlayer(player.getUniqueId()) == player
        && plugin.playerDataManager.getData(player.getUniqueId()).orElse(null) == data;
  }

  private void redeem(Player player, String id, Voucher voucher, ItemStack item, int slot) {

    UUID exclusivePlayer = plugin.vouchersManager.identifyExclusivity(item);
    if (exclusivePlayer != null && !exclusivePlayer.equals(player.getUniqueId())) {
      plugin.msg(player, plugin.settings().messages().exclusivityNotSatisfied);
      return;
    }

    String physicalId = plugin.vouchersManager.getPhysicalId(item);

    int expectedBulkSize = 1;

    if (player.isSneaking() && player.hasPermission("vouchers.redeem.bulk"))
      expectedBulkSize = item.getAmount();

    var data = plugin.playerDataManager.getData(player.getUniqueId()).orElse(null);
    if (data == null) {
      plugin.msg(player, "&cVoucher data unavailable. Please try again later.");
      return;
    }
    if (voucher.hasPhysicalId()) expectedBulkSize = 1;
    int actualBulkSize;
    if ((actualBulkSize =
            plugin.vouchersManager.preUse(player, data, id, physicalId, voucher, expectedBulkSize))
        < 1) {
      return;
    }

    VoucherRedeemEvent event =
        new VoucherRedeemEvent(player, voucher, item, expectedBulkSize, actualBulkSize);
    plugin.getServer().getPluginManager().callEvent(event);
    if (event.isCancelled()) {
      plugin
          .pluginLogger
          .scope("redeem")
          .add("player", player)
          .add("voucher", id)
          .add("virtual", false)
          .add("physicalId", physicalId)
          .add("expectedBulk", expectedBulkSize)
          .add("actualBulk", actualBulkSize)
          .add("success", false)
          .add("error", "cancelled")
          .flush();
      return;
    }

    if (!currentSession(player, data)) return;
    UUID redemptionId = UUID.randomUUID();
    List<Runnable> actions = new ArrayList<>();
    List<String> selectedRewards = new ArrayList<>();

    for (int i = 0; i < actualBulkSize; i++) {
      selectedRewards.addAll(
          plugin.vouchersManager.prepare(player, id, voucher, actions, redemptionId));
    }

    if (selectedRewards.isEmpty() && plugin.settings().main().preventNoRewards) {
      plugin.msg(player, plugin.settings().messages().noRewardsGiven);
      plugin
          .pluginLogger
          .scope("redeem")
          .add("player", player)
          .add("voucher", id)
          .add("virtual", false)
          .add("expectedBulk", expectedBulkSize)
          .add("actualBulk", actualBulkSize)
          .add("success", false)
          .add("error", "empty")
          .flush();
      return;
    }
    // The event or a concurrent region may have invalidated the initial checks.
    if (!currentSession(player, data)
        || (actualBulkSize > 1
            && (!player.isSneaking() || !player.hasPermission("vouchers.redeem.bulk")))
        || plugin.vouchersManager.playerAllowance(player, data, id, voucher, actualBulkSize)
            != actualBulkSize
        || !currentSession(player, data)
        || plugin.vouchersManager.getVouchers().get(id) != voucher
        || player.getInventory().getHeldItemSlot() != slot
        || !item.equals(player.getInventory().getItemInMainHand())) return;
    var server = plugin.serverDataManager.getData();
    int limit = voucher.getUsageLimit().getGlobal();
    if (!server.claim(id, voucher.hasPhysicalId() ? physicalId : null, actualBulkSize, limit)) {
      plugin.msg(
          player,
          voucher.hasPhysicalId() && server.isPhysicalIdUsed(physicalId)
              ? plugin.settings().messages().physicalVoucherUsed
              : plugin
                  .settings()
                  .messages()
                  .globalUsageLimit
                  .replace("{max}", String.valueOf(limit)));
      return;
    }
    data.setLastUsed(id, System.currentTimeMillis());
    data.increaseUsageLimitCount(id, actualBulkSize);

    int remainAmount = item.getAmount() - actualBulkSize;
    if (remainAmount == 0) player.getInventory().setItemInMainHand(null);
    else {
      item.setAmount(remainAmount);
      player.getInventory().setItemInMainHand(item);
    }

    // The claim has committed. Reward dispatch can complete on a later tick.
    try {
      plugin
          .pluginLogger
          .scope("redeem")
          .add("redemptionId", redemptionId)
          .add("player", player)
          .add("voucher", id)
          .add("virtual", false)
          .add("expectedBulk", expectedBulkSize)
          .add("actualBulk", actualBulkSize)
          .add("success", true)
          .add("status", "committed")
          .add("selectedRewards", selectedRewards)
          .flush();
    } catch (RuntimeException failure) {
      plugin
          .getLogger()
          .log(
              java.util.logging.Level.WARNING, "Could not log redemption " + redemptionId, failure);
    }
    for (Runnable action : actions) {
      try {
        action.run();
      } catch (RuntimeException failure) {
        plugin.getLogger().log(java.util.logging.Level.SEVERE, "Reward failed for " + id, failure);
      }
    }
    plugin.vouchersManager.postUse(player, voucher, actualBulkSize);
  }
}
