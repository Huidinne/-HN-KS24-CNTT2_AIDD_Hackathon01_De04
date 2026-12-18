package com.booknest.service;

import com.booknest.dto.CreateLoanRequest;
import com.booknest.exception.ApiException;
import com.booknest.model.Book;
import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import com.booknest.model.Member;
import com.booknest.dto.MemberReportRow;
import com.booknest.model.RenewalHistory;
import com.booknest.model.ReturnCondition;
import com.booknest.repository.BookRepository;
import com.booknest.repository.LoanRepository;
import com.booknest.repository.MemberRepository;
import com.booknest.repository.RenewalHistoryRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanService {
  public static final int LOAN_DAYS = 14;
  public static final int MAX_ACTIVE_LOANS = 3;
  /** The library holds a reserved book on borrowDate and the 2 following days. */
  public static final int HOLD_EXTRA_DAYS = 2;
  public static final int MIN_EXTRA_DAYS = 1;
  public static final int MAX_EXTRA_DAYS = 7;
  public static final int MAX_RENEWALS_PER_LOAN = 2;
  public static final int MAX_OVERDUE_DAYS_TO_RENEW = 5;
  public static final int MEMBER_RENEWAL_DAY_QUOTA = 10;
  /** Late days 1..3 cost 1x the daily fine, every later day costs 2x. */
  public static final int SINGLE_RATE_LATE_DAYS = 3;
  public static final int DOUBLE_RATE_MULTIPLIER = 2;
  public static final int ON_TIME_RETURN_BONUS_POINTS = 10;
  public static final int LATE_RETURN_PENALTY_POINTS = 10;
  public static final int LATE_PENALTY_FROM_DAYS = 4;
  /** Own rule for MINOR_DAMAGE returns, see docs/spec.md §4.2. */
  public static final int MINOR_DAMAGE_FEE_PERCENT = 10;
  private static final List<LoanStatus> ACTIVE_STATUSES = List.of(LoanStatus.RESERVED, LoanStatus.BORROWED);

  private final LoanRepository loanRepository;
  private final BookRepository bookRepository;
  private final MemberRepository memberRepository;
  private final RenewalHistoryRepository renewalHistoryRepository;
  private final String configuredToday;

  public LoanService(
      LoanRepository loanRepository,
      BookRepository bookRepository,
      MemberRepository memberRepository,
      RenewalHistoryRepository renewalHistoryRepository,
      @Value("${booknest.today:2026-12-22}") String configuredToday) {
    this.loanRepository = loanRepository;
    this.bookRepository = bookRepository;
    this.memberRepository = memberRepository;
    this.renewalHistoryRepository = renewalHistoryRepository;
    this.configuredToday = configuredToday;
  }

  /** Days past the due date as of TODAY; never negative (returning on the due date is 0). */
  public long lateDays(LocalDate dueDate) {
    return Math.max(ChronoUnit.DAYS.between(dueDate, getToday()), 0);
  }

  /** Shared late fine rule (renewal and return): tiered daily fine, capped at the book price per calculation. */
  public static int calculateLateFine(int dailyFine, int bookPrice, long lateDays) {
    if (lateDays <= 0) {
      return 0;
    }
    long singleRateDays = Math.min(lateDays, SINGLE_RATE_LATE_DAYS);
    long doubleRateDays = lateDays - singleRateDays;
    long fine = singleRateDays * dailyFine + doubleRateDays * DOUBLE_RATE_MULTIPLIER * (long) dailyFine;
    return (int) Math.min(fine, bookPrice);
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<Book> listBooks() {
    return bookRepository.findAllByOrderByIdAsc();
  }

  public List<Member> listMembers() {
    return memberRepository.findAllByOrderByIdAsc();
  }

  public List<Loan> listLoans(String statusFilter, String keywordFilter, String memberIdFilter) {
    LoanStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = LoanStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    Long memberId = parseMemberIdFilter(memberIdFilter);
    String keyword = keywordFilter == null ? "" : keywordFilter.trim().toLowerCase(Locale.ROOT);

    List<Loan> loans = loanRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final LoanStatus targetStatus = status;
      loans = loans.stream().filter(l -> l.getStatus() == targetStatus).toList();
    }
    if (!keyword.isEmpty()) {
      loans = loans.stream()
          .filter(l -> l.getBook().getTitle().toLowerCase(Locale.ROOT).contains(keyword))
          .toList();
    }
    if (memberId != null) {
      final Long targetMemberId = memberId;
      loans = loans.stream().filter(l -> l.getMember().getId().equals(targetMemberId)).toList();
    }
    return loans;
  }

  /** Empty or missing means "no member filter"; anything that is not a positive whole number is a 400. */
  private Long parseMemberIdFilter(String memberIdFilter) {
    if (memberIdFilter == null || memberIdFilter.isEmpty()) {
      return null;
    }
    if (!memberIdFilter.matches("^[1-9][0-9]{0,17}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "memberId must be a positive whole number");
    }
    Long memberId = Long.parseLong(memberIdFilter);
    if (!memberRepository.existsById(memberId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Member not found");
    }
    return memberId;
  }

  private Loan findLoan(Long loanId) {
    return loanRepository.findById(loanId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Loan not found"));
  }

  /** RESERVED -> BORROWED, only while the library holds the book: borrowDate <= TODAY <= borrowDate + 2. */
  @Transactional
  public Loan pickUpLoan(Long loanId) {
    Loan loan = findLoan(loanId);
    if (loan.getStatus() != LoanStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED loans can be picked up (current status: " + loan.getStatus() + ")");
    }
    LocalDate today = getToday();
    LocalDate lastHoldDay = loan.getBorrowDate().plusDays(HOLD_EXTRA_DAYS);
    if (today.isBefore(loan.getBorrowDate())) {
      throw new ApiException(HttpStatus.CONFLICT, "Pick-up date has not come yet (from " + loan.getBorrowDate() + ")");
    }
    if (today.isAfter(lastHoldDay)) {
      throw new ApiException(HttpStatus.CONFLICT, "Hold period expired on " + lastHoldDay);
    }
    loan.setStatus(LoanStatus.BORROWED);
    return loanRepository.save(loan);
  }

  public List<RenewalHistory> listRenewalHistory(Long loanId) {
    findLoan(loanId);
    return renewalHistoryRepository.findByLoan_IdOrderByIdAsc(loanId);
  }

  /**
   * Renews a BORROWED loan. extraDays is null when the request did not carry a JSON whole number.
   * Order of checks: 400 (input) -> 404 (loan) -> 409 (rules).
   */
  @Transactional
  public Map<String, Object> renewLoan(Long loanId, Integer extraDays) {
    if (extraDays == null || extraDays < MIN_EXTRA_DAYS || extraDays > MAX_EXTRA_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "extraDays must be a whole number from 1 to 7");
    }
    Loan loan = findLoan(loanId);
    if (loan.getStatus() != LoanStatus.BORROWED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be renewed (current status: " + loan.getStatus() + ")");
    }
    LocalDate today = getToday();
    LocalDate oldDueDate = loan.getDueDate();
    long overdueDays = lateDays(oldDueDate);
    if (overdueDays > MAX_OVERDUE_DAYS_TO_RENEW) {
      throw new ApiException(HttpStatus.CONFLICT, "Loan is " + overdueDays + " days overdue (more than 5); it cannot be renewed");
    }
    if (loan.getRenewalCount() >= MAX_RENEWALS_PER_LOAN) {
      throw new ApiException(HttpStatus.CONFLICT, "A loan can be renewed at most 2 times");
    }
    int usedRenewalDays = loanRepository.findByMemberIdAndStatus(loan.getMember().getId(), LoanStatus.BORROWED)
        .stream()
        .mapToInt(Loan::getRenewedDays)
        .sum();
    if (usedRenewalDays + extraDays > MEMBER_RENEWAL_DAY_QUOTA) {
      throw new ApiException(HttpStatus.CONFLICT, "Member renewal quota exceeded: already " + usedRenewalDays
          + " renewed days on BORROWED loans, at most " + (MEMBER_RENEWAL_DAY_QUOTA - usedRenewalDays) + " more allowed");
    }

    int fine = calculateLateFine(loan.getBook().getDailyFine(), loan.getBook().getPrice(), overdueDays);
    LocalDate baseDate = overdueDays > 0 ? today : oldDueDate;
    LocalDate newDueDate = baseDate.plusDays(extraDays);

    loan.setDueDate(newDueDate);
    loan.setRenewalCount(loan.getRenewalCount() + 1);
    loan.setRenewedDays(loan.getRenewedDays() + extraDays);
    loan.setRenewalFine(loan.getRenewalFine() + fine);
    Loan saved = loanRepository.save(loan);

    RenewalHistory entry = new RenewalHistory();
    entry.setLoan(saved);
    entry.setOldDueDate(oldDueDate);
    entry.setNewDueDate(newDueDate);
    entry.setExtraDays(extraDays);
    entry.setFine(fine);
    entry.setRenewedOn(today);
    renewalHistoryRepository.save(entry);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("loan", saved);
    result.put("fine", fine);
    result.put("history", renewalHistoryRepository.findByLoan_IdOrderByIdAsc(loanId));
    return result;
  }

  private ReturnCondition parseReturnCondition(String rawCondition) {
    if (rawCondition == null) {
      return ReturnCondition.GOOD;
    }
    for (ReturnCondition condition : ReturnCondition.values()) {
      if (condition.name().equals(rawCondition)) {
        return condition;
      }
    }
    throw new ApiException(HttpStatus.BAD_REQUEST, "condition must be GOOD or MINOR_DAMAGE");
  }

  /** Points delta for a GOOD return: on time +10, 1-3 days late 0, from 4 days late -10. */
  static int goodConditionPointsDelta(long lateDays) {
    if (lateDays == 0) {
      return ON_TIME_RETURN_BONUS_POINTS;
    }
    if (lateDays < LATE_PENALTY_FROM_DAYS) {
      return 0;
    }
    return -LATE_RETURN_PENALTY_POINTS;
  }

  /**
   * Own rule (docs/spec.md §4.2): MINOR_DAMAGE pays 10% of the book price as damage fee and never earns
   * the on-time bonus, but the late penalty still applies: delta = min(0, GOOD delta).
   */
  static int pointsDelta(ReturnCondition condition, long lateDays) {
    int goodDelta = goodConditionPointsDelta(lateDays);
    return condition == ReturnCondition.MINOR_DAMAGE ? Math.min(0, goodDelta) : goodDelta;
  }

  static int damageFee(ReturnCondition condition, int bookPrice) {
    return condition == ReturnCondition.MINOR_DAMAGE ? bookPrice * MINOR_DAMAGE_FEE_PERCENT / 100 : 0;
  }

  @Transactional
  public Loan returnLoan(Long loanId, String rawCondition) {
    ReturnCondition condition = parseReturnCondition(rawCondition);
    Loan loan = findLoan(loanId);
    if (loan.getStatus() != LoanStatus.BORROWED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be returned (current status: " + loan.getStatus() + ")");
    }
    Book book = loan.getBook();
    Member member = loan.getMember();
    long late = lateDays(loan.getDueDate());

    int currentPoints = member.getPoints();
    int newPoints = Math.max(0, currentPoints + pointsDelta(condition, late));
    member.setPoints(newPoints);
    memberRepository.save(member);

    loan.setLateFine(calculateLateFine(book.getDailyFine(), book.getPrice(), late));
    loan.setDamageFee(damageFee(condition, book.getPrice()));
    loan.setPointsChange(newPoints - currentPoints);
    loan.setReturnCondition(condition.name());
    loan.setReturnedDate(getToday());
    loan.setStatus(LoanStatus.RETURNED);
    return loanRepository.save(loan);
  }

  /** RETURNED loans with from <= returnedDate <= to, one row per member, ordered by member id. */
  public Map<String, Object> buildMemberReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }
    Map<Long, List<Loan>> loansByMember = new TreeMap<>();
    for (Loan loan : loanRepository.findByStatusAndReturnedDateBetween(LoanStatus.RETURNED, from, to)) {
      loansByMember.computeIfAbsent(loan.getMember().getId(), id -> new ArrayList<>()).add(loan);
    }
    List<MemberReportRow> rows = new ArrayList<>();
    for (List<Loan> memberLoans : loansByMember.values()) {
      Member member = memberLoans.get(0).getMember();
      int lateCount = (int) memberLoans.stream().filter(l -> l.getReturnedDate().isAfter(l.getDueDate())).count();
      long totalFine = memberLoans.stream().mapToLong(l -> (long) l.getRenewalFine() + l.getLateFine()).sum();
      rows.add(new MemberReportRow(member.getId(), member.getFullName(), memberLoans.size(), lateCount, totalFine));
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("from", from.toString());
    result.put("to", to.toString());
    result.put("rows", rows);
    return result;
  }

  public Loan createLoan(CreateLoanRequest request) {
    if (request == null || request.getMemberId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "memberId is required");
    }
    if (request.getBookId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "bookId is required");
    }
    LocalDate borrowDate = parseStrictDate(request.getBorrowDate(), "borrowDate");
    if (borrowDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "borrowDate cannot be in the past");
    }
    Member member = memberRepository.findById(request.getMemberId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Member not found"));
    Book book = bookRepository.findById(request.getBookId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Book not found"));
    if (loanRepository.countByMemberIdAndStatusIn(member.getId(), ACTIVE_STATUSES) >= MAX_ACTIVE_LOANS) {
      throw new ApiException(HttpStatus.CONFLICT, "A member holds at most 3 loans (RESERVED or BORROWED)");
    }

    Loan loan = new Loan();
    loan.setBook(book);
    loan.setMember(member);
    loan.setBorrowDate(borrowDate);
    loan.setDueDate(borrowDate.plusDays(LOAN_DAYS));
    loan.setStatus(LoanStatus.RESERVED);
    return loanRepository.save(loan);
  }
}
