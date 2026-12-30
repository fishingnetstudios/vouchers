package io.github.fishingnetstudios.vouchers.manager;

import com.ezylang.evalex.EvaluationException;
import com.ezylang.evalex.Expression;
import com.ezylang.evalex.parser.ParseException;
import com.google.common.base.MoreObjects;
import com.jeff_media.morepersistentdatatypes.DataType;
import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.data.PlayerData;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.util.TimeUtils;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class VouchersManager {
  private final Vouchers plugin;
  private final RewardExecutor rewardExecutor;

  private record ConfirmationKey(UUID playerId, String voucherId) {}

  private final Map<ConfirmationKey, Long> doubleCheckQueue = new ConcurrentHashMap<>();
  private final NamespacedKey voucherIdentifier;
  private final NamespacedKey physicalIdentifier;
  private final NamespacedKey exclusivePlayerIdentifier;

  public VouchersManager(Vouchers plugin) {
    this.plugin = plugin;
    this.rewardExecutor = new RewardExecutor(plugin);
    voucherIdentifier = new NamespacedKey(plugin, "voucher");
    physicalIdentifier = new NamespacedKey(plugin, "physical-id");
    exclusivePlayerIdentifier = new NamespacedKey(plugin, "exclusive-player");
  }

  public void cleanData(UUID player) {
    doubleCheckQueue.keySet().removeIf(key -> key.playerId().equals(player));
  }

  public Map<String, Voucher> getVouchers() {
    return plugin.settings().vouchers();
  }

  static long remainingCooldownSeconds(long lastUsedMillis, int cooldownSeconds, long nowMillis) {
    long remainingMillis = lastUsedMillis + cooldownSeconds * 1000L - nowMillis;
    return remainingMillis > 0 ? Math.ceilDiv(remainingMillis, 1000L) : 0;
  }

  public int preUse(
      Player player,
      PlayerData playerData,
      String id,
      String physicalId,
      Voucher voucher,
      int expectedBulkSize) {
    plugin.debug(2, "Checking '%s' prerequisite for '%s'", id, player.getName());

    if (voucher.hasPhysicalId()) {
      if (physicalId == null || plugin.serverDataManager.getData().isPhysicalIdUsed(physicalId)) {
        plugin.msg(player, plugin.settings().messages().physicalVoucherUsed);
        return 0;
      }
    }

    var globalUsage = plugin.serverDataManager.getData().getUsageLimitCount(id);
    var globalUsageLimit = voucher.getUsageLimit().getGlobal();
    plugin.debug(2, "- Global usage limit: %d/%d", globalUsage, globalUsageLimit);
    if (globalUsageLimit > 0
        && (expectedBulkSize = Math.min(expectedBulkSize, globalUsageLimit - globalUsage)) < 1) {
      plugin.msg(
          player,
          plugin
              .settings()
              .messages()
              .globalUsageLimit
              .replace("{max}", String.valueOf(globalUsageLimit)));
      return 0;
    }

    expectedBulkSize = playerAllowance(player, playerData, id, voucher, expectedBulkSize);
    if (expectedBulkSize < 1) return 0;

    if (voucher.shouldDoubleCheck()) {
      var key = new ConfirmationKey(player.getUniqueId(), id);
      Long expiresAt = doubleCheckQueue.get(key);
      if (expiresAt != null && expiresAt >= System.currentTimeMillis()) {
        return expectedBulkSize;
      }
      plugin.msg(player, plugin.settings().messages().doubleCheck);
      doubleCheckQueue.put(
          key, System.currentTimeMillis() + plugin.settings().main().doubleCheckTimeout * 1000L);
      return 0;
    }

    return expectedBulkSize;
  }

  public int playerAllowance(
      Player player, PlayerData playerData, String id, Voucher voucher, int expectedBulkSize) {
    var condition = voucher.getCondition();
    if (condition != null) {
      plugin.debug(2, "- Before PlaceholderAPI-applied condition: %s", condition);
      condition = PlaceholderAPI.setPlaceholders(player, condition);
      plugin.debug(2, "- After PlaceholderAPI-applied condition: %s", condition);
      try {
        // Currently EvalEx does not support single quotes so this is a weird workaround
        var expression = new Expression(condition.replace("'", "\"")).evaluate();
        if (!expression.isBooleanValue() || !expression.getBooleanValue()) {
          plugin.msg(player, plugin.settings().messages().conditionNotSatisfied);
          return 0;
        }
      } catch (EvaluationException | ParseException e) {
        plugin.debug(2, "- Failed to evaluate condition: %s", condition);
        plugin.msg(player, plugin.settings().messages().conditionNotSatisfied);
        return 0;
      }
    }

    var playerUsage = playerData.getUsageLimitCount(id);
    var playerUsageLimit = voucher.getUsageLimit().evaluate(player);
    plugin.debug(2, "- Player usage limit: %d/%d", playerUsage, playerUsageLimit);
    if (playerUsageLimit > 0
        && (expectedBulkSize = Math.min(expectedBulkSize, playerUsageLimit - playerUsage)) < 1) {
      plugin.msg(
          player,
          plugin
              .settings()
              .messages()
              .playerUsageLimit
              .replace("{max}", String.valueOf(playerUsageLimit)));
      return 0;
    }

    var cooldown = voucher.getCooldown().evaluate(player);
    if (cooldown > 0) {
      var remainTime =
          remainingCooldownSeconds(
              playerData.getLastUsed(id), cooldown, System.currentTimeMillis());
      plugin.debug(2, "- Cooldown remain: %d", remainTime);
      if (remainTime > 0) {
        plugin.msg(
            player,
            plugin
                .settings()
                .messages()
                .inCooldown
                .replace("{time}", TimeUtils.format(remainTime)));
        return 0;
      }
      // If cooldown exists, then we cannot bulk open
      expectedBulkSize = 1;
      // TODO An option to allow bypass cooldown in bulk?
    }

    return expectedBulkSize;
  }

  public List<String> prepare(Player player, String id, Voucher voucher, List<Runnable> actions) {
    return rewardExecutor.prepare(player, id, voucher, actions);
  }

  public void postUse(Player player, Voucher voucher, int bulkSize) {
    for (String str :
        MoreObjects.firstNonNull(
            voucher.getUseMessage(), plugin.settings().messages().defaultUseMessage)) {
      if (str == null) continue;
      plugin.rawMsg(
          player,
          PlaceholderAPI.setPlaceholders(player, str)
              .replace("{voucher-name}", voucher.getName())
              .replace("{bulk-size}", String.valueOf(bulkSize)));
    }
    player.playSound(player.getLocation(), plugin.settings().main().defaultUseSound, 1.0f, 1.0f);
  }

  public ItemStack buildVoucher(String id, Voucher voucher) {
    ItemStack item = voucher.getCustomItem();
    if (item == null) {
      item = new ItemStack(voucher.getIcon());
      VoucherStore.applyDefaults(
          item, voucher.getName(), voucher.getDescription(), plugin.settings().main());
      item.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
    }
    ItemMeta meta = item.getItemMeta();
    if (meta != null) {
      meta.getPersistentDataContainer().remove(exclusivePlayerIdentifier);
      meta.getPersistentDataContainer().remove(physicalIdentifier);
      meta.getPersistentDataContainer().set(voucherIdentifier, PersistentDataType.STRING, id);
      if (voucher.hasPhysicalId()) {
        String physicalId = id + "/" + System.currentTimeMillis() + "/" + UUID.randomUUID();
        meta.getPersistentDataContainer()
            .set(physicalIdentifier, PersistentDataType.STRING, physicalId);
      }
      item.setItemMeta(meta);
    }
    return item;
  }

  public String scanVoucher(ItemStack item) {
    if (item == null || item.isEmpty()) return null;
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return null;
    return meta.getPersistentDataContainer().get(voucherIdentifier, PersistentDataType.STRING);
  }

  public UUID identifyExclusivity(ItemStack item) {
    if (item == null || item.isEmpty()) return null;
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return null;
    if (!meta.getPersistentDataContainer().has(voucherIdentifier, PersistentDataType.STRING))
      return null;
    return meta.getPersistentDataContainer().get(exclusivePlayerIdentifier, DataType.UUID);
  }

  public ItemStack changeExclusivity(ItemStack item, UUID id) {
    if (item == null || item.isEmpty()) return item;
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return item;
    if (!meta.getPersistentDataContainer().has(voucherIdentifier, PersistentDataType.STRING))
      return item;
    if (id != null)
      meta.getPersistentDataContainer().set(exclusivePlayerIdentifier, DataType.UUID, id);
    else meta.getPersistentDataContainer().remove(exclusivePlayerIdentifier);
    item.setItemMeta(meta);
    return item;
  }

  public String getPhysicalId(ItemStack item) {
    if (item == null || item.isEmpty()) return null;
    ItemMeta meta = item.getItemMeta();
    if (meta == null) return null;
    return meta.getPersistentDataContainer().get(physicalIdentifier, PersistentDataType.STRING);
  }
}
