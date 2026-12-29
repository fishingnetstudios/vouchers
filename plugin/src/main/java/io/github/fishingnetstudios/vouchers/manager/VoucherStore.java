package io.github.fishingnetstudios.vouchers.manager;

import io.github.fishingnetstudios.ghe.config.internal.YamlNode;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.api.entity.VoucherBuilder;
import io.github.fishingnetstudios.vouchers.api.util.GroupSettings;
import io.github.fishingnetstudios.vouchers.config.MainConfig;
import io.github.fishingnetstudios.vouchers.config.SettingsLoader;
import io.github.fishingnetstudios.vouchers.config.VoucherConfig;
import io.github.fishingnetstudios.vouchers.util.ColorUtil;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public class VoucherStore {
  public static Map<String, Voucher> prepare(
      SettingsLoader loader, YamlNode root, MainConfig defaults) {
    Map<String, Voucher> next = new ConcurrentHashMap<>();
    for (var entry : root.section().entrySet()) {
      String id = entry.getKey();
      YamlNode node = entry.getValue();
      VoucherConfig config = loader.loadVoucher(node);
      VoucherBuilder voucherBuilder = new VoucherBuilder();
      Material icon = Objects.requireNonNullElse(config.icon, defaults.defaultVoucherIcon);
      voucherBuilder.icon(icon);
      voucherBuilder.name(config.name);
      voucherBuilder.description(config.description);
      voucherBuilder.physicalId(config.physicalId);
      ItemStack item = config.buildCustomItem(icon);
      if (item != null) {
        applyDefaults(item, config.name, config.description, defaults);
        voucherBuilder.customItem(item);
      }
      voucherBuilder.rewards(config.rewards);
      if (config.cooldown != null) {
        voucherBuilder.cooldown(
            GroupSettings.of(GroupSettings.COOLDOWN_PERM, config.cooldown, false));
      }
      if (config.usageLimit != null) {
        voucherBuilder.usageLimit(
            GroupSettings.of(GroupSettings.USAGE_LIMIT_PERM, config.usageLimit, true));
      }
      voucherBuilder.condition(config.condition);
      voucherBuilder.doubleCheck(config.doubleCheck);
      voucherBuilder.useMessage(config.useMessage);
      next.put(id, voucherBuilder.build());
    }
    return next;
  }

  static void applyDefaults(
      ItemStack item, String name, String[] description, MainConfig defaults) {
    item.setAmount(1);
    item.editMeta(meta -> {
      if (!meta.hasDisplayName()) meta.setDisplayName(ColorUtil.colorize(name));
      if (!meta.hasLore())
        meta.setLore(
            Stream.concat(Arrays.stream(description), Arrays.stream(defaults.defaultVoucherFooter))
                .map(ColorUtil::colorize)
                .toList());
    });
  }
}
