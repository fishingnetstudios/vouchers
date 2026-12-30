package io.github.fishingnetstudios.vouchers.manager;

import io.github.fishingnetstudios.vouchers.Vouchers;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

final class RewardAudit {
  // Index is zero-based in the redemption's selectedRewards array, including bulk repeats.
  record Reward(UUID redemptionId, int index, String voucher, UUID recipient) {
    Reward forRecipient(UUID target) {
      return new Reward(redemptionId, index, voucher, target);
    }
  }

  @FunctionalInterface
  interface Scheduler {
    boolean submit(Runnable run, Runnable retired);
  }

  private final Vouchers plugin;
  private final Set<Reward> pending = ConcurrentHashMap.newKeySet();
  private volatile boolean closed;

  RewardAudit(Vouchers plugin) {
    this.plugin = plugin;
  }

  void log(Reward reward, String status, String reason) {
    try {
      var entry =
          plugin
              .pluginLogger
              .scope("reward")
              .add("redemptionId", reward.redemptionId())
              .add("rewardIndex", reward.index())
              .add("voucher", reward.voucher())
              .add("status", status);
      if (reward.recipient() != null) entry.add("recipient", reward.recipient());
      if (reason != null) entry.add("reason", reason);
      entry.flush();
    } catch (RuntimeException failure) {
      plugin.getLogger().log(Level.WARNING, "Could not log reward " + reward, failure);
    }
  }

  void dispatch(Reward reward, BooleanSupplier action) {
    if (closed) {
      log(reward, "skipped", "shutdown");
      return;
    }
    if (action.getAsBoolean()) log(reward, "dispatched", null);
    else log(reward, "failed", "command_not_found");
  }

  void run(Reward reward, Runnable action) {
    if (closed) {
      log(reward, "skipped", "shutdown");
      return;
    }
    try {
      action.run();
    } catch (RuntimeException failure) {
      failed(reward, failure);
    }
  }

  void schedule(Reward reward, Scheduler scheduler, Runnable action) {
    pending.add(reward);
    if (closed) {
      skip(reward, "shutdown");
      return;
    }
    try {
      boolean accepted =
          scheduler.submit(
              () -> {
                if (take(reward)) run(reward, action);
              },
              () -> skip(reward, "retired"));
      if (!accepted) skip(reward, "schedule_rejected");
      else {
        // A different region can start or retire this task before submit returns.
        synchronized (reward) {
          if (pending.contains(reward)) log(reward, "scheduled", null);
        }
      }
    } catch (RuntimeException failure) {
      if (take(reward)) failed(reward, failure);
    }
  }

  private boolean take(Reward reward) {
    synchronized (reward) {
      return pending.remove(reward);
    }
  }

  private void failed(Reward reward, RuntimeException failure) {
    log(reward, "failed", failure.getClass().getSimpleName());
    plugin.getLogger().log(Level.SEVERE, "Reward failed for " + reward, failure);
  }

  private void skip(Reward reward, String reason) {
    if (take(reward)) log(reward, "skipped", reason);
  }

  void shutdown() {
    closed = true;
    for (Reward reward : pending) skip(reward, "shutdown");
  }
}
