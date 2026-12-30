package io.github.fishingnetstudios.vouchers.listener;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.data.PlayerData;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.api.event.VoucherRedeemEvent;
import io.github.fishingnetstudios.vouchers.api.util.GroupSettings;
import io.github.fishingnetstudios.vouchers.config.MainConfig;
import io.github.fishingnetstudios.vouchers.config.MessageConfig;
import io.github.fishingnetstudios.vouchers.manager.VouchersManager;
import io.github.fishingnetstudios.vouchers.storage.player.PlayerDataManager;
import io.github.fishingnetstudios.vouchers.storage.server.ServerDataImpl;
import io.github.fishingnetstudios.vouchers.storage.server.ServerDataManager;
import io.github.fishingnetstudios.vouchers.util.PluginLogger;
import io.github.fishingnetstudios.vouchers.util.ScopedLog;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.*;

class PlayerListenerTest {
  private final Vouchers plugin = mock(Vouchers.class);
  private final PlayerListener listener = new PlayerListener(plugin);
  private final Player player = mock(Player.class);
  private final PlayerInventory inventory = mock(PlayerInventory.class);
  private final PlayerInteractEvent click = mock(PlayerInteractEvent.class);
  private final PluginManager events = mock(PluginManager.class);
  private final ServerDataImpl server = mock(ServerDataImpl.class);
  private final PlayerData data = mock(PlayerData.class);
  private final Voucher voucher = mock(Voucher.class);
  private final Stack hand = new Stack(4);
  private final Runnable reward = mock(Runnable.class);

  @BeforeEach
  void setup() {
    var bukkit = mock(Server.class);
    var uuid = UUID.randomUUID();
    when(plugin.getServer()).thenReturn(bukkit);
    when(plugin.isEnabled()).thenReturn(true);
    when(bukkit.getPlayer(uuid)).thenReturn(player);
    when(bukkit.getPluginManager()).thenReturn(events);
    when(player.getUniqueId()).thenReturn(uuid);
    when(player.isOnline()).thenReturn(true);
    when(player.isValid()).thenReturn(true);
    when(player.getInventory()).thenReturn(inventory);
    when(player.isSneaking()).thenReturn(true);
    when(player.hasPermission("vouchers.redeem.bulk")).thenReturn(true);
    when(inventory.getItemInMainHand()).thenReturn(hand);
    when(click.getPlayer()).thenReturn(player);
    when(click.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
    when(click.getHand()).thenReturn(EquipmentSlot.HAND);
    when(click.getItem()).thenReturn(hand);
    plugin.playerDataManager = mock(PlayerDataManager.class);
    when(plugin.playerDataManager.getData(uuid)).thenReturn(Optional.of(data));
    plugin.serverDataManager = mock(ServerDataManager.class);
    when(plugin.serverDataManager.getData()).thenReturn(server);
    when(server.claim(eq("test"), isNull(), anyInt(), eq(0))).thenReturn(true);
    plugin.pluginLogger = mock(PluginLogger.class);
    var log = mock(ScopedLog.class, RETURNS_SELF);
    when(plugin.pluginLogger.scope("redeem")).thenReturn(log);
    var messages = new MessageConfig();
    messages.inCooldown = "{time}";
    var vouchers = Map.of("test", voucher);
    when(plugin.settings()).thenReturn(new Vouchers.Settings(null, messages, vouchers));
    when(voucher.getUsageLimit())
        .thenReturn(GroupSettings.of(GroupSettings.USAGE_LIMIT_PERM, Map.of("default", 2), true));
    when(voucher.getCooldown()).thenReturn(GroupSettings.EMPTY_COOLDOWN);
    when(plugin.getName()).thenReturn("Vouchers");
    plugin.vouchersManager = spy(new VouchersManager(plugin));
    doReturn("test").when(plugin.vouchersManager).scanVoucher(any());
    doReturn(null).when(plugin.vouchersManager).identifyExclusivity(any());
    doReturn(null).when(plugin.vouchersManager).getPhysicalId(any());
    doNothing().when(plugin.vouchersManager).postUse(any(), any(), anyInt());
    doAnswer(
            call -> {
              call.<List<Runnable>>getArgument(3).add(reward);
              return List.of("reward");
            })
        .when(plugin.vouchersManager)
        .prepare(any(), anyString(), any(), anyList(), any());
  }

  private void publishSettings() {
    var main = mock(MainConfig.class);
    main.doubleCheckTimeout = 30;
    var messages = new MessageConfig();
    messages.doubleCheck = "Confirm";
    when(plugin.settings())
        .thenReturn(new Vouchers.Settings(main, messages, Map.of("test", voucher)));
  }

  @Test
  void cancelledAttemptConsumesConfirmation() {
    publishSettings();
    when(voucher.shouldDoubleCheck()).thenReturn(true);
    onRedeem(event -> event.setCancelled(true));
    assertRejected();
    assertRejected();
    assertRejected();
    verify(events).callEvent(any(VoucherRedeemEvent.class));
    verify(plugin, times(2)).msg(player, "Confirm");
  }

  @Test
  void publishedSettingsDiscardOldConfirmation() {
    publishSettings();
    when(voucher.shouldDoubleCheck()).thenReturn(true);
    assertRejected();
    publishSettings();
    assertRejected();
    verifyNoInteractions(events);
    listener.interact(click);
    verify(server).claim("test", null, 2, 0);
  }

  private void onRedeem(Consumer<VoucherRedeemEvent> callback) {
    doAnswer(
            call -> {
              callback.accept(call.getArgument(0));
              return null;
            })
        .when(events)
        .callEvent(any(VoucherRedeemEvent.class));
  }

  private void assertRejected() {
    listener.interact(click);
    verify(server, never()).claim(any(), any(), anyInt(), anyInt());
    verify(data, never()).increaseUsageLimitCount(anyString(), anyInt());
    verify(data, never()).setLastUsed(anyString(), anyLong());
    verify(inventory, never()).setItemInMainHand(any());
    verifyNoInteractions(reward);
  }

  @Test
  void cancelAndRetry() {
    onRedeem(event -> event.setCancelled(true));
    assertRejected();
    onRedeem(event -> {});
    listener.interact(click);
    verify(server).claim("test", null, 2, 0);
  }

  @Test
  void changesToLiveStackAbortRedemption() {
    onRedeem(event -> hand.setAmount(1));
    assertRejected();
  }

  @Test
  void switchingSlotsAbortsRedemption() {
    onRedeem(event -> when(inventory.getHeldItemSlot()).thenReturn(1));
    assertRejected();
  }

  @Test
  void disconnectedPlayerCannotClaim() {
    onRedeem(event -> when(player.isOnline()).thenReturn(false));
    assertRejected();
  }

  @Test
  void reducedAllowanceCannotConsumePreparedBulk() {
    onRedeem(event -> when(data.getUsageLimitCount("test")).thenReturn(1));
    assertRejected();
  }

  @Test
  void newlyActiveCooldownAbortsRedemption() {
    when(voucher.getCooldown())
        .thenReturn(GroupSettings.of(GroupSettings.COOLDOWN_PERM, Map.of("default", 60), false));
    onRedeem(event -> when(data.getLastUsed("test")).thenReturn(System.currentTimeMillis()));
    assertRejected();
  }

  @Test
  void nestedClickAndEventEditsCannotChangePartialRedemption() {
    onRedeem(event -> {
      assertEquals(4, event.getExpectedBulkSize());
      assertEquals(2, event.getActualBulkSize());
      event.getItemStack().setAmount(1);
      assertEquals(4, event.getItemStack().getAmount());
      listener.interact(click);
    });
    listener.interact(click);
    verify(events).callEvent(any(VoucherRedeemEvent.class));
    verify(server).claim("test", null, 2, 0);
    verify(data).increaseUsageLimitCount("test", 2);
    verify(inventory).setItemInMainHand(new Stack(2));
    verify(reward, times(2)).run();
  }

  private static final class Stack extends ItemStack {
    private int amount;

    Stack(int amount) {
      this.amount = amount;
    }

    @Override
    public int getAmount() {
      return amount;
    }

    @Override
    public void setAmount(int amount) {
      this.amount = amount;
    }

    @Override
    public boolean isEmpty() {
      return amount == 0;
    }

    @Override
    public Stack clone() {
      return new Stack(amount);
    }

    @Override
    public boolean equals(Object other) {
      return other instanceof Stack stack && amount == stack.amount;
    }

    @Override
    public int hashCode() {
      return amount;
    }
  }
}
