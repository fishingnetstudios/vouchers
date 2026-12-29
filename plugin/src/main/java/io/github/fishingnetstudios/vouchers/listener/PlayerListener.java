package io.github.fishingnetstudios.vouchers.listener;

import dev.anhcraft.palette.util.ItemUtil;
import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.api.event.VoucherRedeemEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PlayerListener implements Listener {
    private final Vouchers plugin;

    public PlayerListener(Vouchers plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    private void quit(PlayerQuitEvent e) {
        plugin.vouchersManager.cleanData(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void interact(PlayerInteractEvent e) {
        if ((e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.RIGHT_CLICK_AIR) || e.getHand() != EquipmentSlot.HAND) return;
        if (e.useItemInHand() == Event.Result.DENY && plugin.settings().main().ignoreDeniedInteract) return;

        ItemStack item = e.getItem();
        if (ItemUtil.isEmpty(item)) return;
        String id = plugin.vouchersManager.scanVoucher(item);
        if (id == null) return;

        Voucher voucher = plugin.vouchersManager.getVouchers().get(id);
        if (voucher == null) {
            plugin.msg(e.getPlayer(), plugin.settings().messages().invalidVoucher);
            return;
        }
        e.setCancelled(true); // always cancel

        UUID exclusivePlayer = plugin.vouchersManager.identifyExclusivity(item);
        if (exclusivePlayer != null && !exclusivePlayer.equals(e.getPlayer().getUniqueId())) {
            plugin.msg(e.getPlayer(), plugin.settings().messages().exclusivityNotSatisfied);
            return;
        }

        String physicalId = plugin.vouchersManager.getPhysicalId(item);

        int expectedBulkSize = 1;

        if (e.getPlayer().isSneaking() && e.getPlayer().hasPermission("vouchers.redeem.bulk"))
            expectedBulkSize = item.getAmount();

        var data = plugin.playerDataManager.getData(e.getPlayer().getUniqueId());
        if (data.isEmpty()) {
            plugin.msg(e.getPlayer(), "&cVoucher data unavailable. Please try again later.");
            return;
        }
        if (voucher.hasPhysicalId()) expectedBulkSize = 1;
        int actualBulkSize;
        if ((actualBulkSize = plugin.vouchersManager.preUse(e.getPlayer(), id, physicalId, voucher, expectedBulkSize)) < 1) {
            return;
        }

        VoucherRedeemEvent event = new VoucherRedeemEvent(e.getPlayer(), voucher, item, expectedBulkSize, actualBulkSize);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            plugin.pluginLogger.scope("redeem")
                    .add("player", e.getPlayer())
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

        List<Runnable> actions = new ArrayList<>();
        List<String> executedCommands = new ArrayList<>();

        for (int i = 0; i < actualBulkSize; i++) {
            executedCommands.addAll(plugin.vouchersManager.prepare(e.getPlayer(), id, voucher, actions));
        }

        if (executedCommands.isEmpty() && plugin.settings().main().preventNoRewards) {
            plugin.msg(e.getPlayer(), plugin.settings().messages().noRewardsGiven);
            plugin.pluginLogger.scope("redeem")
                    .add("player", e.getPlayer())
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
        if (plugin.vouchersManager.getVouchers().get(id) != voucher
                || !item.equals(e.getPlayer().getInventory().getItemInMainHand())) return;
        var server = plugin.serverDataManager.getData();
        int limit = voucher.getUsageLimit().getGlobal();
        if (!server.claim(id, voucher.hasPhysicalId() ? physicalId : null, actualBulkSize, limit)) {
            plugin.msg(e.getPlayer(), voucher.hasPhysicalId() && server.isPhysicalIdUsed(physicalId)
                    ? plugin.settings().messages().physicalVoucherUsed
                    : plugin.settings().messages().globalUsageLimit.replace("{max}", String.valueOf(limit)));
            return;
        }
        data.get().setLastUsed(id, System.currentTimeMillis());
        data.get().increaseUsageLimitCount(id, actualBulkSize);

        int remainAmount = item.getAmount() - actualBulkSize;
        if (remainAmount == 0)
            e.getPlayer().getInventory().setItemInMainHand(null);
        else {
            item.setAmount(remainAmount);
            e.getPlayer().getInventory().setItemInMainHand(item);
        }

        for (Runnable action : actions) {
            try {
                action.run();
            } catch (RuntimeException failure) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Reward failed for " + id, failure);
            }
        }
        plugin.pluginLogger.scope("redeem")
                .add("player", e.getPlayer())
                .add("voucher", id)
                .add("virtual", false)
                .add("expectedBulk", expectedBulkSize)
                .add("actualBulk", actualBulkSize)
                .add("success", true)
                .add("commands", executedCommands)
                .flush();
        plugin.vouchersManager.postUse(e.getPlayer(), voucher, actualBulkSize);
    }
}
