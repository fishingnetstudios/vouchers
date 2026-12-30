package io.github.fishingnetstudios.vouchers.manager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

/** One set per published configuration. No player or inventory references cross threads. */
public final class Confirmations {
  private final ConcurrentHashMap<UUID, Map<String, Long>> pending = new ConcurrentHashMap<>();
  private final LongSupplier clock;

  public Confirmations() {
    this(System::nanoTime);
  }

  Confirmations(LongSupplier clock) {
    this.clock = clock;
  }

  // All access to a player's deadlines is serialized by the outer map's compute operations.
  boolean confirm(UUID player, String id, int timeoutSeconds) {
    long now = clock.getAsLong();
    var confirmed = new AtomicBoolean();
    pending.compute(
        player,
        (key, entries) -> {
          if (entries == null) entries = new HashMap<>();
          Long deadline = entries.remove(id);
          if (deadline != null && now - deadline < 0) {
            confirmed.set(true);
          } else {
            entries.put(id, now + TimeUnit.SECONDS.toNanos(timeoutSeconds));
          }
          return entries.isEmpty() ? null : entries;
        });
    return confirmed.get();
  }

  void clear(UUID player) {
    pending.remove(player);
  }

  public void removeExpired() {
    long now = clock.getAsLong();
    for (UUID player : pending.keySet()) {
      pending.computeIfPresent(
          player,
          (key, entries) -> {
            entries.values().removeIf(deadline -> now - deadline >= 0);
            return entries.isEmpty() ? null : entries;
          });
    }
  }
}
