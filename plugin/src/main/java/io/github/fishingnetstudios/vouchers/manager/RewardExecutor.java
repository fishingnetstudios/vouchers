package io.github.fishingnetstudios.vouchers.manager;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

public class RewardExecutor {
  static final double DEFAULT_CHANCE = 1.0;

  static boolean passesChance(double chance, double roll) {
    return roll < chance;
  }

  private static final Pattern CONDITION_TAG_PATTERN =
      Pattern.compile("\\[[a-z-]+(=[A-Za-z0-9-_.]*)?]");
  private final Vouchers plugin;

  public RewardExecutor(Vouchers plugin) {
    this.plugin = plugin;
  }

  public List<String> prepare(Player player, String id, Voucher voucher, List<Runnable> actions) {
    List<String> executedCommands = new ArrayList<>();

    plugin.debug(
        "Executing %d rewards from '%s' for '%s'",
        voucher.getRewards().length, voucher.getName(), player.getName());

    outer:
    for (String reward : voucher.getRewards()) {
      plugin.debug(2, "- Before PlaceholderAPI-applied: %s", reward);
      reward = PlaceholderAPI.setPlaceholders(player, reward);
      plugin.debug(2, "- After PlaceholderAPI-applied: %s", reward);

      boolean runAsPlayer = false;
      double chance = DEFAULT_CHANCE;
      int delay = 0;
      String permission = null;

      int rewardType = 0; // 0: command, 1: message, 2: sound
      boolean broadcast = false;

      int endOfMatcher = 0;
      Matcher m = CONDITION_TAG_PATTERN.matcher(reward);
      while (m.find()) {
        endOfMatcher = Math.max(endOfMatcher, m.end());
        String tag = m.group();
        String[] args = tag.substring(1, tag.length() - 1).split("=");
        switch (args[0]) {
          case "player":
            plugin.debug(2, "- Run as player: %s", tag);
            runAsPlayer = args.length == 1 || args[1].equalsIgnoreCase("true");
            break;
          case "message":
            plugin.debug(2, "- Message: %s", tag);
            rewardType = (args.length == 1 || args[1].equalsIgnoreCase("true")) ? 1 : 0;
            break;
          case "sound":
            plugin.debug(2, "- Sound: %s", tag);
            rewardType = (args.length == 1 || args[1].equalsIgnoreCase("true")) ? 2 : 0;
            break;
          case "broadcast":
            plugin.debug(2, "- Broadcast: %s", tag);
            broadcast = args.length == 1 || args[1].equalsIgnoreCase("true");
            break;
          case "chance":
            if (args.length == 1) {
              throwError(player, voucher.getName(), reward, tag);
              continue outer;
            }
            try {
              chance = Double.parseDouble(args[1]);
              if (!Double.isFinite(chance) || chance < 0 || chance > 1) {
                throwError(player, voucher.getName(), reward, tag);
                continue outer;
              }
              plugin.debug(2, "- Chance=%f: %s", chance, tag);
            } catch (NumberFormatException e) {
              throwError(player, voucher.getName(), reward, tag);
              continue outer;
            }
            break;
          case "delay":
            if (args.length == 1) {
              throwError(player, voucher.getName(), reward, tag);
              continue outer;
            }
            try {
              delay = Integer.parseInt(args[1]);
              if (delay < 0) {
                throwError(player, voucher.getName(), reward, tag);
                continue outer;
              }
              plugin.debug(2, "- Delay=%ds: %s", delay, tag);
            } catch (NumberFormatException e) {
              throwError(player, voucher.getName(), reward, tag);
              continue outer;
            }
            break;
          case "permission":
            if (args.length == 1) {
              throwError(player, voucher.getName(), reward, tag);
              continue outer;
            }
            permission = args[1];
            plugin.debug(2, "- Permission=%s: %s", args[1], tag);
            break;
        }
      }

      String ctn = reward.substring(endOfMatcher).trim();
      plugin.debug(2, "- Content: %s", ctn);

      if (ctn.isEmpty()) {
        plugin.debug(2, "=> FAILED: Skipped due to empty content given");
        continue;
      }
      if (permission != null && !player.hasPermission(permission)) {
        plugin.debug(2, "=> FAILED: Skipped due to no permission");
        continue;
      }
      if (!passesChance(chance, ThreadLocalRandom.current().nextDouble())) {
        plugin.debug(2, "=> FAILED: Skipped due to unlucky");
        continue;
      }
      plugin.debug(2, "=> SUCCESS");

      int type = rewardType;
      boolean all = broadcast;
      long ticks = delay * 20L;
      if (type == 0 && !runAsPlayer) {
        actions.add(() -> {
          Runnable command = () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), ctn);
          if (ticks == 0 && Bukkit.isGlobalTickThread()) command.run();
          else if (ticks == 0) Bukkit.getGlobalRegionScheduler().execute(plugin, command);
          else Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> command.run(), ticks);
        });
      } else {
        actions.add(() -> deliver(player, id, type, all, ctn, ticks));
      }
      executedCommands.add((type == 1 ? "[message] " : type == 2 ? "[sound] " : "") + ctn);
    }
    return executedCommands;
  }

  private void deliver(
      Player player, String id, int type, boolean all, String content, long ticks) {
    if (all && type != 0) {
      Runnable broadcast =
          () -> {
            for (Player target : Bukkit.getOnlinePlayers()) {
              target.getScheduler().run(plugin, ignored -> send(target, type, content), null);
            }
          };
      if (ticks == 0) Bukkit.getGlobalRegionScheduler().execute(plugin, broadcast);
      else Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> broadcast.run(), ticks);
      return;
    }
    if (ticks == 0) {
      send(player, type, content);
      return;
    }
    var uuid = player.getUniqueId();
    Runnable skip =
        () -> {
          if (type == 0)
            plugin
                .getLogger()
                .warning(
                    "Skipped delayed player command for voucher "
                        + id
                        + ", player "
                        + uuid
                        + " disconnected");
        };
    if (!player
        .getScheduler()
        .execute(
            plugin,
            () -> {
              if (player.isOnline() && Bukkit.getPlayer(uuid) == player)
                send(player, type, content);
              else skip.run();
            },
            skip,
            ticks)) skip.run();
  }

  private void send(Player player, int type, String content) {
    switch (type) {
      case 0 -> Bukkit.dispatchCommand(player, content);
      case 1 -> plugin.rawMsg(player, content);
      case 2 -> {
        try {
          Sound sound = Sound.valueOf(content.toUpperCase(java.util.Locale.ROOT));
          player.playSound(player.getLocation(), sound, 1f, 1f);
        } catch (IllegalArgumentException ignored) {
          player.playSound(player.getLocation(), content, 1f, 1f);
        }
      }
    }
  }

  private void throwError(Player player, String voucher, String reward, String tag) {
    plugin
        .getLogger()
        .warning(
            String.format(
                "Invalid tag '%s' in reward '%s' while '%s' is trying to claim '%s'",
                tag, reward, player.getName(), voucher));
  }
}
