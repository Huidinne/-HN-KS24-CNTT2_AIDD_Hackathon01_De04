package com.booknest.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Pure unit tests of the shared late fine rule (no Spring context, no database). */
class LateFineCalculatorTest {
  @Test
  void noFineWhenNotLate() {
    assertEquals(0, LoanService.calculateLateFine(5000, 150000, 0));
    assertEquals(0, LoanService.calculateLateFine(5000, 150000, -4));
  }

  @Test
  void firstThreeDaysAreSingleRate() {
    assertEquals(5000, LoanService.calculateLateFine(5000, 160000, 1));
    assertEquals(15000, LoanService.calculateLateFine(5000, 160000, 3));
  }

  @Test
  void fromDayFourIsDoubleRate() {
    assertEquals(28000, LoanService.calculateLateFine(4000, 999000, 5));
    assertEquals(40000, LoanService.calculateLateFine(8000, 240000, 4));
    assertEquals(56000, LoanService.calculateLateFine(8000, 240000, 5));
  }

  @Test
  void fineIsCappedAtBookPrice() {
    // 3 x 3,000 + 19 x 6,000 = 123,000 > 79,000
    assertEquals(79000, LoanService.calculateLateFine(3000, 79000, 22));
  }
}
