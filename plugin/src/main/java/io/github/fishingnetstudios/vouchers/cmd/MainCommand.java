package io.github.fishingnetstudios.vouchers.cmd;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static org.bukkit.ChatColor.*;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class MainCommand {
  private final Vouchers plugin;

  public MainCommand(Vouchers plugin) {
    this.plugin = plugin;
  }

  public LiteralCommandNode<CommandSourceStack> build() {
    var amount =
        Commands.argument("amount", IntegerArgumentType.integer(0, VoucherDelivery.MAX_AMOUNT))
            .suggests((ctx, builder) -> {
              for (int i = 1; i <= 5; i++) {
                if (String.valueOf(i).startsWith(builder.getRemaining())) builder.suggest(i);
              }
              return builder.buildFuture();
            })
            .executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "amount"), null))
            .then(
                player("owner")
                    .executes(ctx ->
                        give(
                            ctx,
                            IntegerArgumentType.getInteger(ctx, "amount"),
                            getString(ctx, "owner"))));

    return Commands.literal("voucher")
        .executes(this::help)
        .then(Commands.literal("help").executes(this::help))
        .then(
            Commands.literal("list")
                .requires(src -> src.getSender().hasPermission("vouchers.list"))
                .executes(ctx -> {
                  ctx.getSource()
                      .getSender()
                      .sendMessage(
                          GREEN
                              + "All vouchers: "
                              + WHITE
                              + String.join(", ", plugin.vouchersManager.getVouchers().keySet()));
                  return 1;
                }))
        .then(
            Commands.literal("give")
                .requires(src -> src.getSender().hasPermission("vouchers.give"))
                .then(
                    player("recipient")
                        .then(voucher().executes(ctx -> give(ctx, 1, null)).then(amount))))
        .then(
            Commands.literal("set")
                .requires(src ->
                    src.getSender() instanceof Player p
                        && p.hasPermission("vouchers.set.exclusivity"))
                .then(
                    Commands.literal("exclusivity")
                        .executes(ctx -> setExclusivity((Player) ctx.getSource().getSender(), null))
                        .then(
                            player("owner")
                                .executes(ctx ->
                                    setExclusivity(
                                        (Player) ctx.getSource().getSender(),
                                        getString(ctx, "owner"))))))
        .then(
            Commands.literal("reset")
                .requires(src ->
                    src.getSender().hasPermission("vouchers.reset.cooldown")
                        || src.getSender().hasPermission("vouchers.reset.limit"))
                .then(
                    Commands.literal("cooldown")
                        .requires(src -> src.getSender().hasPermission("vouchers.reset.cooldown"))
                        .then(
                            player("player")
                                .then(voucher().executes(ctx -> resetPlayer(ctx, false)))))
                .then(
                    Commands.literal("limit")
                        .requires(src -> src.getSender().hasPermission("vouchers.reset.limit"))
                        .then(
                            Commands.literal("*")
                                .then(
                                    voucher()
                                        .executes(ctx -> {
                                          Vouchers.getApi()
                                              .getServerData()
                                              .setUsageLimitCount(getString(ctx, "voucher"), 0);
                                          ctx.getSource()
                                              .getSender()
                                              .sendMessage(GREEN + "Usage limit reset");
                                          return 1;
                                        })))
                        .then(
                            player("player")
                                .then(voucher().executes(ctx -> resetPlayer(ctx, true))))))
        .then(
            Commands.literal("reload")
                .requires(src -> src.getSender().hasPermission("vouchers.reload"))
                .executes(ctx -> {
                  plugin.reloadAsync(ctx.getSource().getSender());
                  return 1;
                }))
        .build();
  }

  private static RequiredArgumentBuilder<CommandSourceStack, String> player(String name) {
    return Commands.argument(name, StringArgumentType.word())
        .suggests((ctx, builder) -> {
          CommandSender sender = ctx.getSource().getSender();
          String prefix = builder.getRemaining();
          for (Player online : Bukkit.getOnlinePlayers()) {
            if (sender instanceof Player viewer && !viewer.canSee(online)) continue;
            if (online.getName().regionMatches(true, 0, prefix, 0, prefix.length()))
              builder.suggest(online.getName());
          }
          return builder.buildFuture();
        });
  }

  private RequiredArgumentBuilder<CommandSourceStack, String> voucher() {
    return Commands.argument("voucher", StringArgumentType.string())
        .suggests((ctx, builder) -> {
          String prefix = builder.getRemaining();
          for (String id : plugin.vouchersManager.getVouchers().keySet()) {
            String escaped = StringArgumentType.escapeIfRequired(id);
            if (id.regionMatches(true, 0, prefix, 0, prefix.length()) || escaped.startsWith(prefix))
              builder.suggest(escaped);
          }
          return builder.buildFuture();
        });
  }

  private int help(CommandContext<CommandSourceStack> ctx) {
    CommandSender sender = ctx.getSource().getSender();
    sender.sendMessage(GREEN + "Voucher commands");
    if (sender.hasPermission("vouchers.list")) sender.sendMessage("/voucher list");
    if (sender.hasPermission("vouchers.give"))
      sender.sendMessage(
          "/voucher give <recipient> <voucher> [amount 0-"
              + VoucherDelivery.MAX_AMOUNT
              + "] [owner]");
    if (sender instanceof Player && sender.hasPermission("vouchers.set.exclusivity"))
      sender.sendMessage("/voucher set exclusivity [owner]");
    if (sender.hasPermission("vouchers.reset.cooldown"))
      sender.sendMessage("/voucher reset cooldown <player> <voucher>");
    if (sender.hasPermission("vouchers.reset.limit"))
      sender.sendMessage("/voucher reset limit <player|*> <voucher>");
    if (sender.hasPermission("vouchers.reload")) sender.sendMessage("/voucher reload");
    return 1;
  }

  private int give(CommandContext<CommandSourceStack> ctx, int amount, String exclusivePlayerName) {
    CommandSender sender = ctx.getSource().getSender();
    String voucherId = getString(ctx, "voucher");
    Player recipient = plugin.getServer().getPlayerExact(getString(ctx, "recipient"));
    if (recipient == null || (sender instanceof Player viewer && !viewer.canSee(recipient))) {
      sender.sendMessage(RED + "Player not found");
      return 0;
    }
    if (amount == 0) {
      sender.sendMessage(YELLOW + "Given none of " + voucherId + " to " + recipient.getName());
      return 0;
    }
    Voucher voucher = plugin.vouchersManager.getVouchers().get(voucherId);
    if (voucher == null) {
      sender.sendMessage(RED + "Voucher not found: " + voucherId);
      return 0;
    }
    if (exclusivePlayerName == null) {
      return new VoucherDelivery(plugin, sender, recipient, voucherId, voucher, amount, null)
              .schedule()
          ? 1
          : 0;
    }
    return new PlayerLookup(plugin, sender, "vouchers.give")
        .resolve(
            exclusivePlayerName,
            owner -> {
              if (plugin.getServer().getPlayer(recipient.getUniqueId()) != recipient
                  || (sender instanceof Player viewer && !viewer.canSee(recipient))) {
                sender.sendMessage(RED + "Player not found");
                return 0;
              }
              return new VoucherDelivery(
                          plugin, sender, recipient, voucherId, voucher, amount, owner)
                      .schedule()
                  ? 1
                  : 0;
            });
  }

  private int setExclusivity(Player sender, String exclusivePlayerName) {
    var inventory = sender.getInventory();
    ItemStack item = inventory.getItemInMainHand();
    if (item.isEmpty()) {
      sender.sendMessage(RED + "You must have an item in your main hand");
      return 0;
    }
    if (plugin.vouchersManager.scanVoucher(item) == null) {
      sender.sendMessage(RED + "This item is not a voucher!");
      return 0;
    }
    if (exclusivePlayerName == null) {
      inventory.setItemInMainHand(plugin.vouchersManager.changeExclusivity(item, null));
      sender.sendMessage(GREEN + "The item is now publicly usable");
      return 1;
    }
    int slot = inventory.getHeldItemSlot();
    ItemStack snapshot = item.clone();
    return new PlayerLookup(plugin, sender, "vouchers.set.exclusivity")
        .resolve(
            exclusivePlayerName,
            owner -> {
              var current = sender.getInventory();
              if (current.getHeldItemSlot() != slot
                  || !snapshot.equals(current.getItemInMainHand())) {
                sender.sendMessage(RED + "The held voucher changed. Try again.");
                return 0;
              }
              current.setItemInMainHand(plugin.vouchersManager.changeExclusivity(snapshot, owner));
              sender.sendMessage(YELLOW + "The item is now exclusive to " + exclusivePlayerName);
              return 1;
            });
  }

  private int resetPlayer(CommandContext<CommandSourceStack> ctx, boolean limit) {
    CommandSender sender = ctx.getSource().getSender();
    String voucherId = getString(ctx, "voucher");
    var lookup =
        new PlayerLookup(
            plugin, sender, limit ? "vouchers.reset.limit" : "vouchers.reset.cooldown");
    return lookup.resolve(
        getString(ctx, "player"),
        id -> {
          if (plugin.getServer().getPlayer(id) == null)
            sender.sendMessage(YELLOW + "Fetching offline player data...");
          plugin
              .playerDataManager
              .requireData(id)
              .whenComplete((playerData, failure) ->
                  lookup.resume(() -> {
                    if (failure != null) {
                      sender.sendMessage(RED + failure.getMessage());
                      return;
                    }
                    if (plugin.playerDataManager.getData(id).orElse(null) != playerData) {
                      sender.sendMessage(RED + "Player data changed. Try again.");
                      return;
                    }
                    if (limit) playerData.setUsageLimitCount(voucherId, 0);
                    else playerData.setLastUsed(voucherId, 0);
                    sender.sendMessage(GREEN + (limit ? "Usage limit reset" : "Cooldown reset"));
                  }));
          return 1;
        });
  }
}
