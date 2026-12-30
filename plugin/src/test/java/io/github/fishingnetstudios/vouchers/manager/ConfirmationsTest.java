package io.github.fishingnetstudios.vouchers.manager;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ConfirmationsTest {
  private long now;
  private final Confirmations prompts = new Confirmations(() -> now);
  private final UUID player = UUID.randomUUID();

  @Test
  void onlyOneAttemptPerConfirmation() {
    assertFalse(prompts.confirm(player, "a", 3));
    assertTrue(prompts.confirm(player, "a", 3));
    assertFalse(prompts.confirm(player, "a", 3));
    assertTrue(prompts.confirm(player, "a", 3));
  }

  @Test
  void expiryDoesNotDependOnCleanup() {
    assertFalse(prompts.confirm(player, "a", 3));
    now = TimeUnit.SECONDS.toNanos(3);
    assertFalse(prompts.confirm(player, "a", 3));
    now += TimeUnit.SECONDS.toNanos(3) - 1;
    assertTrue(prompts.confirm(player, "a", 3));
  }

  @Test
  void cleanupAndQuitKeepUnrelatedPrompts() {
    UUID other = UUID.randomUUID();
    assertFalse(prompts.confirm(player, "a", 1));
    assertFalse(prompts.confirm(player, "b", 3));
    assertFalse(prompts.confirm(other, "a", 3));
    now = TimeUnit.SECONDS.toNanos(2);
    prompts.removeExpired();
    assertFalse(prompts.confirm(player, "a", 1));
    assertTrue(prompts.confirm(player, "b", 3));
    prompts.clear(player);
    assertFalse(prompts.confirm(player, "a", 1));
    assertTrue(prompts.confirm(other, "a", 3));
  }
}
