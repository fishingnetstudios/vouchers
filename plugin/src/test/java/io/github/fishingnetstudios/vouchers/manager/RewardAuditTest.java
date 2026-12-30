package io.github.fishingnetstudios.vouchers.manager;

import static org.mockito.Mockito.*;

import io.github.fishingnetstudios.vouchers.Vouchers;
import io.github.fishingnetstudios.vouchers.api.entity.Voucher;
import io.github.fishingnetstudios.vouchers.util.PluginLogger;
import io.github.fishingnetstudios.vouchers.util.ScopedLog;
import java.util.ArrayList;
import java.util.UUID;
import java.util.logging.Logger;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RewardAuditTest {
  private final Vouchers plugin = mock(Vouchers.class);
  private final RewardAudit audit = new RewardAudit(plugin);
  private final RewardAudit.Reward reward =
      new RewardAudit.Reward(UUID.randomUUID(), 2, "test", null);
  private final ScopedLog entry = mock(ScopedLog.class, RETURNS_SELF);
  private final Runnable action = mock(Runnable.class);
  private Runnable run;
  private Runnable retired;

  @BeforeEach
  void setup() {
    plugin.pluginLogger = mock(PluginLogger.class);
    when(plugin.pluginLogger.scope("reward")).thenReturn(entry);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
  }

  private boolean enqueue(Runnable run, Runnable retired) {
    this.run = run;
    this.retired = retired;
    return true;
  }

  @Test
  void scheduledRewardIsNotDispatchedUntilRun() {
    audit.schedule(reward, this::enqueue, () -> audit.dispatch(reward, () -> true));
    verify(entry).add("status", "scheduled");
    verify(entry, never()).add("status", "dispatched");
    run.run();
    verify(entry).add("status", "dispatched");
    verify(entry, times(2)).add("redemptionId", reward.redemptionId());
    verify(entry, times(2)).add("rewardIndex", 2);
  }

  @Test
  void missingCommandIsReported() {
    audit.dispatch(reward, () -> false);
    verify(entry).add("status", "failed");
    verify(entry).add("reason", "command_not_found");
    verify(entry, never()).add("status", "dispatched");
  }

  @Test
  void rejectedAndRetiredSchedulesSkipWithoutDispatch() {
    audit.schedule(reward, (run, retired) -> false, action);
    verify(entry).add("reason", "schedule_rejected");
    audit.schedule(reward, this::enqueue, action);
    retired.run();
    run.run();
    verify(entry).add("reason", "retired");
    verify(entry, times(2)).add("status", "skipped");
    verifyNoInteractions(action);
  }

  @Test
  void delayedExceptionIsRecordedOnceWithoutRetry() {
    doThrow(new IllegalStateException()).when(action).run();
    audit.schedule(reward, this::enqueue, action);
    run.run();
    audit.shutdown();
    verify(action).run();
    verify(entry).add("status", "failed");
    verify(entry, never()).add("status", "skipped");
  }

  @Test
  void shutdownSkipsPendingBroadcastRecipientOnce() {
    var id = UUID.randomUUID();
    audit.schedule(reward.forRecipient(id), this::enqueue, action);
    audit.shutdown();
    retired.run();
    run.run();
    verify(entry, times(2)).add("recipient", id);
    verify(entry).add("status", "skipped");
    verify(entry).add("reason", "shutdown");
    verifyNoInteractions(action);
  }

  @Test
  void earlyCallbackCannotLeaveStaleScheduledStatus() {
    audit.schedule(
        reward,
        (run, retired) -> {
          run.run();
          return true;
        },
        () -> audit.dispatch(reward, () -> true));
    verify(entry).add("status", "dispatched");
    verify(entry, never()).add("status", "scheduled");
  }

  @Test
  void delayedPlayerRewardSkipsDisconnectedSession() {
    var player = mock(Player.class);
    var voucher = mock(Voucher.class);
    var scheduler = mock(io.papermc.paper.threadedregions.scheduler.EntityScheduler.class);
    String command = "[player][delay=1] example";
    when(voucher.getRewards()).thenReturn(new String[] {command});
    when(player.getScheduler()).thenReturn(scheduler);
    when(scheduler.execute(eq(plugin), any(), any(), eq(20L)))
        .thenAnswer(call -> enqueue(call.getArgument(1), call.getArgument(2)));
    try (var placeholders = mockStatic(PlaceholderAPI.class);
        var bukkit = mockStatic(Bukkit.class)) {
      placeholders.when(() -> PlaceholderAPI.setPlaceholders(player, command)).thenReturn(command);
      var actions = new ArrayList<Runnable>();
      new RewardExecutor(plugin).prepare(player, "test", voucher, actions, reward.redemptionId());
      actions.getFirst().run();
      verify(entry).add("status", "scheduled");
      when(player.isOnline()).thenReturn(false);
      run.run();
      verify(entry).add("status", "skipped");
      verify(entry).add("reason", "disconnected");
      bukkit.verifyNoInteractions();
    }
  }
}
