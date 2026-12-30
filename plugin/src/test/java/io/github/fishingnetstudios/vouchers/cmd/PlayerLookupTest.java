package io.github.fishingnetstudios.vouchers.cmd;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.mojang.brigadier.CommandDispatcher;
import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.data.PlayerData;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.manager.VouchersManager;
import io.github.fishingnetstudios.vouchers.storage.player.PlayerDataManager;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.threadedregions.scheduler.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlayerLookupTest {
  private final Vouchers plugin = mock(Vouchers.class);
  private final Server server = mock(Server.class);
  private final Player sender = mock(Player.class);
  private final PlayerProfile profile = mock(PlayerProfile.class);
  private final OfflinePlayer offline = mock(OfflinePlayer.class);
  private final UUID target = UUID.randomUUID();
  private final Queue<Runnable> workers = new ArrayDeque<>();
  private final Queue<Runnable> ticks = new ArrayDeque<>();
  private final List<UUID> resolved = new ArrayList<>();
  private final CommandDispatcher<CommandSourceStack> commands = new CommandDispatcher<>();
  private final CommandSourceStack source = mock(CommandSourceStack.class);

  @BeforeEach
  void setup() {
    var async = mock(AsyncScheduler.class);
    var scheduler = mock(EntityScheduler.class);
    var senderId = UUID.randomUUID();
    when(plugin.isEnabled()).thenReturn(true);
    when(plugin.getServer()).thenReturn(server);
    when(server.getAsyncScheduler()).thenReturn(async);
    when(sender.getScheduler()).thenReturn(scheduler);
    when(sender.isOnline()).thenReturn(true);
    when(sender.getUniqueId()).thenReturn(senderId);
    when(sender.hasPermission(anyString())).thenReturn(true);
    when(server.getPlayer(senderId)).thenReturn(sender);
    when(server.createProfile("Alex")).thenReturn(profile);
    when(profile.complete(false)).thenReturn(true);
    when(profile.getId()).thenReturn(target);
    when(server.getOfflinePlayer(target)).thenReturn(offline);
    when(offline.getUniqueId()).thenReturn(target);
    when(offline.hasPlayedBefore()).thenReturn(true);
    when(async.runNow(eq(plugin), any()))
        .thenAnswer(call -> {
          Consumer<ScheduledTask> task = call.getArgument(1);
          workers.add(() -> task.accept(null));
          return null;
        });
    when(scheduler.execute(eq(plugin), any(), isNull(), eq(1L)))
        .thenAnswer(call -> {
          ticks.add(call.getArgument(1));
          return true;
        });
    plugin.vouchersManager = mock(VouchersManager.class);
    when(source.getSender()).thenReturn(sender);
    commands.getRoot().addChild(new MainCommand(plugin).build());
  }

  private int lookup(CommandSender who) {
    return new PlayerLookup(plugin, who, "vouchers.give")
        .resolve(
            "Alex",
            id -> {
              resolved.add(id);
              return 1;
            });
  }

  @Test
  void onlineAndCachedIdentitiesResolveImmediately() {
    var online = mock(Player.class);
    when(online.getUniqueId()).thenReturn(target);
    when(server.getPlayerExact("Alex")).thenReturn(online, null);
    when(server.getOfflinePlayerIfCached("Alex")).thenReturn(offline);
    assertEquals(1, lookup(sender));
    assertEquals(1, lookup(sender));
    assertEquals(List.of(target, target), resolved);
    verify(server, never()).getOfflinePlayer(anyString());
    verifyNoInteractions(profile);
    assertTrue(workers.isEmpty());
  }

  @Test
  void uncachedLookupCompletesOnlyOnSenderTick() {
    assertEquals(1, lookup(sender));
    verifyNoInteractions(profile);
    workers.remove().run();
    verify(profile).complete(false);
    assertTrue(resolved.isEmpty());
    ticks.remove().run();
    assertEquals(List.of(target), resolved);
    verify(server, never()).getOfflinePlayer(anyString());
  }

  @Test
  void consoleUsesGlobalScheduler() {
    var console = mock(CommandSender.class);
    var global = mock(GlobalRegionScheduler.class);
    when(server.getGlobalRegionScheduler()).thenReturn(global);
    when(console.hasPermission("vouchers.give")).thenReturn(true);
    doAnswer(
            call -> {
              ticks.add(call.getArgument(1));
              return null;
            })
        .when(global)
        .execute(eq(plugin), any());
    lookup(console);
    workers.remove().run();
    assertTrue(resolved.isEmpty());
    ticks.remove().run();
    assertEquals(List.of(target), resolved);
  }

  @Test
  void unresolvedOrUnplayedProfileDoesNotRunCommand() {
    when(profile.complete(false)).thenReturn(false, true);
    when(offline.hasPlayedBefore()).thenReturn(false);
    for (int i = 0; i < 2; i++) {
      lookup(sender);
      workers.remove().run();
      ticks.remove().run();
    }
    assertTrue(resolved.isEmpty());
    verify(server, times(1)).getOfflinePlayer(target);
  }

  @Test
  void senderDisconnectCancelsPendingLookup() {
    lookup(sender);
    workers.remove().run();
    when(sender.isOnline()).thenReturn(false);
    ticks.remove().run();
    assertTrue(resolved.isEmpty());
  }

  @Test
  void changedItemIsNotRebound() throws Exception {
    var inventory = mock(PlayerInventory.class);
    var stack = mock(ItemStack.class);
    var snapshot = mock(ItemStack.class);
    var replacement = mock(ItemStack.class);
    when(sender.getInventory()).thenReturn(inventory);
    when(inventory.getItemInMainHand()).thenReturn(stack, replacement);
    when(stack.clone()).thenReturn(snapshot);
    when(plugin.vouchersManager.scanVoucher(stack)).thenReturn("test");
    assertEquals(1, commands.execute("voucher set exclusivity Alex", source));
    workers.remove().run();
    ticks.remove().run();
    verify(inventory, never()).setItemInMainHand(any());
    verify(sender).sendMessage(contains("held voucher changed"));
  }

  @Test
  void giveDoesNotFollowRecipientIntoNewSession() throws Exception {
    var old = mock(Player.class);
    var id = UUID.randomUUID();
    when(server.getPlayerExact("Steve")).thenReturn(old);
    when(old.getUniqueId()).thenReturn(id);
    when(sender.canSee(old)).thenReturn(true);
    when(plugin.vouchersManager.getVouchers()).thenReturn(Map.of("test", mock(Voucher.class)));
    assertEquals(1, commands.execute("voucher give Steve test 1 Alex", source));
    workers.remove().run();
    when(server.getPlayer(id)).thenReturn(mock(Player.class));
    ticks.remove().run();
    verify(old, never()).getScheduler();
    verify(sender).sendMessage(contains("Player not found"));
  }

  @Test
  void resetRechecksPermissionAfterDataFetch() throws Exception {
    var pending = new CompletableFuture<PlayerData>();
    var data = mock(PlayerData.class);
    plugin.playerDataManager = mock(PlayerDataManager.class);
    when(plugin.playerDataManager.requireData(target)).thenReturn(pending);
    when(plugin.playerDataManager.getData(target)).thenReturn(Optional.of(data));
    assertEquals(1, commands.execute("voucher reset limit Alex test", source));
    workers.remove().run();
    ticks.remove().run();
    pending.complete(data);
    when(sender.hasPermission("vouchers.reset.limit")).thenReturn(false);
    ticks.remove().run();
    verifyNoInteractions(data);
    verify(sender).sendMessage(contains("permission"));
  }
}
