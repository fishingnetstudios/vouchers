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
import io.github.fishingnetstudios.vouchers.util.ColorUtil;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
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
        Commands.argument("amount", IntegerArgumentType.integer(0))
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
      sender.sendMessage("/voucher give <recipient> <voucher> [amount] [owner]");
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
    Player recipient = Bukkit.getPlayerExact(getString(ctx, "recipient"));
    if (recipient == null || (sender instanceof Player viewer && !viewer.canSee(recipient))) {
      sender.sendMessage(RED + "Player not found");
      return 0;
    }
    if (amount == 0) {
      sender.sendMessage(YELLOW + "Given none of " + voucherId + " to " + recipient.getName());
      return 0;
    }
    OfflinePlayer exclusivePlayer = null;
    if (exclusivePlayerName != null) {
      exclusivePlayer = Bukkit.getOfflinePlayer(exclusivePlayerName);
      if (!exclusivePlayer.hasPlayedBefore()) {
        sender.sendMessage(RED + "That exclusive player has not played before!");
        return 0;
      }
    }
    Voucher voucher = plugin.vouchersManager.getVouchers().get(voucherId);
    if (voucher == null) {
      sender.sendMessage(RED + "Voucher not found: " + voucherId);
      return 0;
    }
    OfflinePlayer owner = exclusivePlayer;
    boolean scheduled =
        recipient
            .getScheduler()
            .execute(
                plugin,
                () -> deliver(sender, recipient, voucherId, voucher, amount, owner),
                () -> plugin.reply(sender, RED + "Recipient disconnected"),
                1);
    if (!scheduled) sender.sendMessage(RED + "Recipient disconnected");
    return scheduled ? 1 : 0;
  }

  private static void addToInventory(Player recipient, ItemStack item) {
    for (ItemStack leftover : recipient.getInventory().addItem(item).values()) {
      if (!leftover.isEmpty()) {
        recipient.getWorld().dropItem(recipient.getLocation(), leftover);
      }
    }
  }

  private void deliver(
      CommandSender sender,
      Player recipient,
      String voucherId,
      Voucher voucher,
      int amount,
      OfflinePlayer exclusivePlayer) {
    if (voucher.hasPhysicalId()) {
      for (int i = 0; i < amount; i++) {
        ItemStack itemStack = plugin.vouchersManager.buildVoucher(voucherId, voucher);
        if (exclusivePlayer != null) {
          itemStack =
              plugin.vouchersManager.changeExclusivity(itemStack, exclusivePlayer.getUniqueId());
        }
        itemStack.setAmount(1);
        addToInventory(recipient, itemStack);
      }
    } else {
      ItemStack itemStack = plugin.vouchersManager.buildVoucher(voucherId, voucher);
      if (exclusivePlayer != null) {
        itemStack =
            plugin.vouchersManager.changeExclusivity(itemStack, exclusivePlayer.getUniqueId());
      }
      itemStack.setAmount(amount);
      addToInventory(recipient, itemStack);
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

  private int setExclusivity(Player sender, String exclusivePlayerName) {
    OfflinePlayer ep = null;
    if (exclusivePlayerName != null) {
      ep = Bukkit.getOfflinePlayer(exclusivePlayerName);
      if (!ep.hasPlayedBefore()) {
        sender.sendMessage(RED + "That exclusive player has not played before!");
        return 0;
      }
    }
    ItemStack item = sender.getInventory().getItemInMainHand();
    if (item.isEmpty()) {
      sender.sendMessage(RED + "You must have an item in your main hand");
      return 0;
    }
    if (plugin.vouchersManager.scanVoucher(item) == null) {
      sender.sendMessage(RED + "This item is not a voucher!");
      return 0;
    }
    item = plugin.vouchersManager.changeExclusivity(item, ep == null ? null : ep.getUniqueId());
    sender.getInventory().setItemInMainHand(item);
    if (ep != null) sender.sendMessage(YELLOW + "The item is now exclusive to " + ep.getName());
    else sender.sendMessage(GREEN + "The item is now publicly usable");
    return 1;
  }

  private int resetPlayer(CommandContext<CommandSourceStack> ctx, boolean limit) {
    CommandSender sender = ctx.getSource().getSender();
    String voucherId = getString(ctx, "voucher");
    OfflinePlayer reference = Bukkit.getOfflinePlayer(getString(ctx, "player"));
    if (!reference.hasPlayedBefore()) {
      sender.sendMessage(RED + "This player has not played before!");
      return 0;
    }
    if (!reference.isOnline()) sender.sendMessage(YELLOW + "Fetching offline player data...");

    Vouchers.getApi()
        .requirePlayerData(reference.getUniqueId())
        .whenComplete((playerData, throwable) -> {
          if (throwable != null) {
            plugin.reply(sender, RED + throwable.getMessage());
            return;
          }
          if (limit) playerData.setUsageLimitCount(voucherId, 0);
          else playerData.setLastUsed(voucherId, 0);
          plugin.reply(sender, GREEN + (limit ? "Usage limit reset" : "Cooldown reset"));
        });
    return 1;
  }
}
