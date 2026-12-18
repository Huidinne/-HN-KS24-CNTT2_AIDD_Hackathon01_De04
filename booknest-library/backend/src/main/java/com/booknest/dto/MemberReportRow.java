package com.booknest.dto;

/** One line of the per-member return report. totalFine = renewalFine + lateFine (damage fees excluded). */
public record MemberReportRow(
    Long memberId,
    String fullName,
    int returnedCount,
    int lateCount,
    long totalFine) {
}
