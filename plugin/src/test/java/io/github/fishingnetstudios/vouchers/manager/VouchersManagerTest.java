package io.github.fishingnetstudios.vouchers.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class VouchersManagerTest {
  @Test
  void oneSecondCooldownExpiresAtExactlyOneSecond() {
    assertEquals(1, VouchersManager.remainingCooldownSeconds(1000, 1, 1001));
    assertEquals(1, VouchersManager.remainingCooldownSeconds(1000, 1, 1999));
    assertEquals(0, VouchersManager.remainingCooldownSeconds(1000, 1, 2000));
    assertEquals(0, VouchersManager.remainingCooldownSeconds(1000, 1, 2001));
  }

  @Test
  void remainingTimeRoundsUpOnlyForPartialSeconds() {
    assertEquals(5, VouchersManager.remainingCooldownSeconds(1000, 5, 1999));
    assertEquals(4, VouchersManager.remainingCooldownSeconds(1000, 5, 2000));
    assertEquals(1, VouchersManager.remainingCooldownSeconds(1000, 5, 5999));
  }
}
