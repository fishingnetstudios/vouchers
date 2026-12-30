package io.github.fishingnetstudios.vouchers.cmd;

import static org.bukkit.ChatColor.RED;
import static org.bukkit.ChatColor.YELLOW;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.fishingnetstudios.vouchers.Vouchers;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import java.util.UUID;
import java.util.function.ToIntFunction;
import java.util.logging.Level;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class PlayerLookup {
  private final Vouchers plugin;
  private final CommandSender sender;
  private final String permission;
  private final EntityScheduler scheduler;

  PlayerLookup(Vouchers plugin, CommandSender sender, String permission) {
    this.plugin = plugin;
    this.sender = sender;
    this.permission = permission;
    scheduler = sender instanceof Player player ? player.getScheduler() : null;
  }

  int resolve(String name, ToIntFunction<UUID> action) {
    var server = plugin.getServer();
    Player online = server.getPlayerExact(name);
    if (online != null) return action.applyAsInt(online.getUniqueId());
    var cached = server.getOfflinePlayerIfCached(name);
    if (cached != null) {
      if (cached.hasPlayedBefore()) return action.applyAsInt(cached.getUniqueId());
      sender.sendMessage(RED + "This player has not played before!");
      return 0;
    }

    PlayerProfile profile;
    try {
      profile = server.createProfile(name);
    } catch (IllegalArgumentException invalid) {
      sender.sendMessage(RED + "Invalid player name");
      return 0;
    }
    sender.sendMessage(YELLOW + "Looking up " + name + "...");
    // Only this worker owns the profile. Paper determines online mode and skips textures.
    server
        .getAsyncScheduler()
        .runNow(
            plugin,
            task -> {
              UUID id;
              try {
                id = profile.complete(false) ? profile.getId() : null;
              } catch (RuntimeException failure) {
                plugin.getLogger().log(Level.WARNING, "Player lookup failed for " + name, failure);
                resume(() -> sender.sendMessage(RED + "Player lookup failed. Try again later."));
                return;
              }
              resume(() -> {
                Player current = server.getPlayerExact(name);
                if (id == null || (current != null && !id.equals(current.getUniqueId()))) {
                  sender.sendMessage(RED + "Could not resolve " + name + ". Try again later.");
                } else if (current == null && !server.getOfflinePlayer(id).hasPlayedBefore()) {
                  sender.sendMessage(RED + "This player has not played before!");
                } else {
                  action.applyAsInt(id);
                }
              });
            });
    return 1;
  }

  void resume(Runnable action) {
    if (!plugin.isEnabled()) return;
    Runnable checked =
        () -> {
          if (!plugin.isEnabled()) return;
          if (sender instanceof Player player
              && (!player.isOnline()
                  || plugin.getServer().getPlayer(player.getUniqueId()) != player)) return;
          if (!sender.hasPermission(permission)) {
            sender.sendMessage(RED + "You no longer have permission to run this command.");
            return;
          }
          action.run();
        };
    if (scheduler != null) {
      // A rejected or retired session must not apply the pending command.
      scheduler.execute(plugin, checked, null, 1);
    } else {
      plugin.getServer().getGlobalRegionScheduler().execute(plugin, checked);
    }
  }
}
