package io.github.fishingnetstudios.vouchers.cmd;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.manager.VouchersManager;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import java.util.*;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VoucherDeliveryTest {
  private final Vouchers plugin = mock(Vouchers.class);
  private final CommandSender sender = mock(CommandSender.class);
  private final Player recipient = mock(Player.class);
  private final EntityScheduler scheduler = mock(EntityScheduler.class);
  private final PlayerInventory inventory = mock(PlayerInventory.class);
  private final Voucher voucher = mock(Voucher.class);
  private final UUID owner = UUID.randomUUID();
  private final Queue<Runnable> ticks = new ArrayDeque<>();
  private final Queue<Runnable> retirements = new ArrayDeque<>();
  private final VoucherDelivery delivery =
      new VoucherDelivery(plugin, sender, recipient, "test", voucher, 35, owner);

  @BeforeEach
  void setup() {
    var server = mock(Server.class);
    var uuid = UUID.randomUUID();
    when(plugin.isEnabled()).thenReturn(true);
    when(plugin.getServer()).thenReturn(server);
    when(server.getPlayer(uuid)).thenReturn(recipient);
    when(recipient.getUniqueId()).thenReturn(uuid);
    when(recipient.isOnline()).thenReturn(true);
    when(recipient.getInventory()).thenReturn(inventory);
    when(recipient.getScheduler()).thenReturn(scheduler);
    when(scheduler.execute(eq(plugin), any(), any(), eq(1L)))
        .thenAnswer(call -> {
          ticks.add(call.getArgument(1));
          retirements.add(call.getArgument(2));
          return true;
        });
    plugin.vouchersManager = mock(VouchersManager.class);
    when(plugin.vouchersManager.getVouchers()).thenReturn(Map.of("test", voucher));
    when(plugin.vouchersManager.buildVoucher("test", voucher))
        .thenAnswer(call -> mock(ItemStack.class));
    when(plugin.vouchersManager.changeExclusivity(any(), eq(owner)))
        .thenAnswer(call -> call.getArgument(0));
    when(voucher.hasPhysicalId()).thenReturn(true);
    when(voucher.getName()).thenReturn("Test");
  }

  private void tick() {
    retirements.remove();
    ticks.remove().run();
  }

  @Test
  void physicalItemsAreBuiltIndividuallyAcrossTicks() {
    assertTrue(delivery.schedule());
    verifyNoInteractions(inventory);
    tick();
    verify(inventory, times(16)).addItem(any(ItemStack.class));
    tick();
    verify(inventory, times(32)).addItem(any(ItemStack.class));
    tick();
    verify(inventory, times(35)).addItem(any(ItemStack.class));
    verify(plugin.vouchersManager, times(35)).buildVoucher("test", voucher);
    verify(plugin.vouchersManager, times(35)).changeExclusivity(any(), eq(owner));
    assertTrue(ticks.isEmpty());
    verify(plugin).reply(eq(sender), contains("Given 35 of"));
  }

  @Test
  void stackableItemsRespectStackSizeAndFinalRemainder() {
    when(voucher.hasPhysicalId()).thenReturn(false);
    var item = mock(ItemStack.class);
    when(item.getMaxStackSize()).thenReturn(8);
    when(plugin.vouchersManager.buildVoucher("test", voucher)).thenReturn(item);
    delivery.schedule();
    tick();
    tick();
    tick();
    verify(item, times(4)).setAmount(8);
    verify(item).setAmount(3);
    verify(inventory, times(5)).addItem(item);
    assertTrue(ticks.isEmpty());
  }

  @Test
  void retirementReportsOnlyCompletedBatch() {
    delivery.schedule();
    tick();
    retirements.remove().run();
    verify(plugin).reply(eq(sender), contains("16 of 35"));
    verify(inventory, times(16)).addItem(any(ItemStack.class));
  }

  @Test
  void reloadStopsPendingBatches() {
    delivery.schedule();
    tick();
    when(plugin.vouchersManager.getVouchers()).thenReturn(Map.of());
    tick();
    assertTrue(ticks.isEmpty());
    verify(plugin).reply(eq(sender), contains("16 of 35"));
    verify(inventory, times(16)).addItem(any(ItemStack.class));
  }

  @Test
  void rejectedScheduleDoesNotIssueItems() {
    doReturn(false).when(scheduler).execute(eq(plugin), any(), any(), eq(1L));
    assertFalse(delivery.schedule());
    verify(plugin).reply(eq(sender), contains("0 of 35"));
    verifyNoInteractions(inventory);
  }
}
