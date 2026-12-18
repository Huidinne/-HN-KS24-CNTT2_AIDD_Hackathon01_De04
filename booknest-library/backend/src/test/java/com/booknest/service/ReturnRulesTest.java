package com.booknest.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.booknest.model.ReturnCondition;
import org.junit.jupiter.api.Test;

/** Points and damage fee rules for returns (docs/spec.md §4.1, §4.2). */
class ReturnRulesTest {
  @Test
  void goodReturnPoints() {
    assertEquals(10, LoanService.pointsDelta(ReturnCondition.GOOD, 0));
    assertEquals(0, LoanService.pointsDelta(ReturnCondition.GOOD, 1));
    assertEquals(0, LoanService.pointsDelta(ReturnCondition.GOOD, 3));
    assertEquals(-10, LoanService.pointsDelta(ReturnCondition.GOOD, 4));
  }

  @Test
  void minorDamageLosesBonusButKeepsLatePenalty() {
    assertEquals(0, LoanService.pointsDelta(ReturnCondition.MINOR_DAMAGE, 0));
    assertEquals(0, LoanService.pointsDelta(ReturnCondition.MINOR_DAMAGE, 2));
    assertEquals(-10, LoanService.pointsDelta(ReturnCondition.MINOR_DAMAGE, 7));
  }

  @Test
  void damageFeeIsTenPercentOfPriceRoundedDown() {
    assertEquals(24000, LoanService.damageFee(ReturnCondition.MINOR_DAMAGE, 240000));
    assertEquals(4599, LoanService.damageFee(ReturnCondition.MINOR_DAMAGE, 45999));
    assertEquals(0, LoanService.damageFee(ReturnCondition.GOOD, 240000));
  }
}
