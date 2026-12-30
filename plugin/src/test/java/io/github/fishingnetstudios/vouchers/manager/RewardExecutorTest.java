package io.github.fishingnetstudios.vouchers.manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RewardExecutorTest {
  @Test
  void zeroChanceRejectsEvenTheLowestRoll() {
    assertFalse(RewardExecutor.passesChance(0.0, 0.0));
  }

  @Test
  void omittedAndFullChanceAcceptTheHighestPossibleRoll() {
    double highestRoll = Math.nextDown(1.0);
    assertTrue(RewardExecutor.passesChance(RewardExecutor.DEFAULT_CHANCE, highestRoll));
    assertTrue(RewardExecutor.passesChance(1.0, highestRoll));
  }

  @Test
  void fractionalChanceExcludesTheUpperBound() {
    assertTrue(RewardExecutor.passesChance(0.25, Math.nextDown(0.25)));
    assertFalse(RewardExecutor.passesChance(0.25, 0.25));
  }
}
