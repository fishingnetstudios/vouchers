package io.github.fishingnetstudios.vouchers.manager;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
  private final RewardAudit audit;

  public RewardExecutor(Vouchers plugin) {
    this.plugin = plugin;
    this.audit = new RewardAudit(plugin);
  }

  public List<String> prepare(
      Player player, String id, Voucher voucher, List<Runnable> actions, UUID redemptionId) {
    List<String> selectedRewards = new ArrayList<>();

    plugin.debug(
        "Selecting from %d rewards from '%s' for '%s'",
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
      plugin.debug(2, "=> SELECTED");

      int type = rewardType;
      boolean all = broadcast;
      long ticks = delay * 20L;
      boolean console = type == 0 && !runAsPlayer;
      var auditKey = new RewardAudit.Reward(redemptionId, actions.size(), id, null);
      actions.add(() ->
          audit.run(auditKey, () -> deliver(player, auditKey, type, console, all, ctn, ticks)));
      selectedRewards.add(
          (type == 1 ? "[message] " : type == 2 ? "[sound] " : console ? "" : "[player] ") + ctn);
    }
    return selectedRewards;
  }

  void shutdown() {
    audit.shutdown();
  }

  private void deliver(
      Player player,
      RewardAudit.Reward reward,
      int type,
      boolean console,
      boolean broadcast,
      String content,
      long ticks) {
    if (console) {
      Runnable command =
          () ->
              audit.dispatch(
                  reward, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), content));
      if (ticks == 0 && Bukkit.isGlobalTickThread()) command.run();
      else global(reward, command, ticks);
    } else if (broadcast && type != 0) {
      global(
          reward,
          () -> {
            int recipients = 0;
            for (Player target : Bukkit.getOnlinePlayers()) {
              schedulePlayer(target, reward.forRecipient(target.getUniqueId()), type, content, 1);
              recipients++;
            }
            audit.log(
                reward,
                recipients == 0 ? "skipped" : "broadcast_started",
                "recipients=" + recipients);
          },
          ticks);
    } else if (ticks == 0) {
      send(player, reward, type, content);
    } else {
      schedulePlayer(player, reward, type, content, ticks);
    }
  }

  private void global(RewardAudit.Reward reward, Runnable action, long ticks) {
    audit.schedule(
        reward,
        (run, retired) -> {
          if (ticks == 0) Bukkit.getGlobalRegionScheduler().execute(plugin, run);
          else Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> run.run(), ticks);
          return true;
        },
        action);
  }

  private void schedulePlayer(
      Player player, RewardAudit.Reward reward, int type, String content, long ticks) {
    audit.schedule(
        reward,
        (run, retired) -> player.getScheduler().execute(plugin, run, retired, ticks),
        () -> send(player, reward, type, content));
  }

  private void send(Player player, RewardAudit.Reward reward, int type, String content) {
    if (!player.isOnline() || Bukkit.getPlayer(player.getUniqueId()) != player) {
      audit.log(reward, "skipped", "disconnected");
      return;
    }
    audit.dispatch(
        reward,
        () -> {
          switch (type) {
            case 0 -> {
              return Bukkit.dispatchCommand(player, content);
            }
            case 1 -> plugin.rawMsg(player, content);
            case 2 -> {
              Sound sound;
              try {
                sound = Sound.valueOf(content.toUpperCase(java.util.Locale.ROOT));
              } catch (IllegalArgumentException ignored) {
                player.playSound(player.getLocation(), content, 1f, 1f);
                return true;
              }
              player.playSound(player.getLocation(), sound, 1f, 1f);
            }
            default -> throw new IllegalArgumentException("Unknown reward type " + type);
          }
          return true;
        });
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
