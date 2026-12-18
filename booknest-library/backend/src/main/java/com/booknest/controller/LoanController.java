package com.booknest.controller;

import com.booknest.dto.CreateLoanRequest;
import com.booknest.model.Loan;
import com.booknest.model.RenewalHistory;
import com.booknest.service.LoanService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/loans")
public class LoanController {
  private final LoanService loanService;

  public LoanController(LoanService loanService) {
    this.loanService = loanService;
  }

  @GetMapping
  public Map<String, List<Loan>> listLoans(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String memberId) {
    return Map.of("loans", loanService.listLoans(status, keyword, memberId));
  }

  @PostMapping("/{id}/pickup")
  public Map<String, Loan> pickUpLoan(@PathVariable Long id) {
    return Map.of("loan", loanService.pickUpLoan(id));
  }

  @PostMapping("/{id}/renew")
  public Map<String, Object> renewLoan(@PathVariable Long id, @RequestBody(required = false) JsonNode body) {
    // Only a JSON whole number is accepted: 2.5, 3.0, "3", "abc", null or a missing field become null -> 400.
    JsonNode value = body == null ? null : body.get("extraDays");
    Integer extraDays = value != null && value.isIntegralNumber() && value.canConvertToInt() ? value.intValue() : null;
    return loanService.renewLoan(id, extraDays);
  }

  @PostMapping("/{id}/return")
  public Map<String, Loan> returnLoan(@PathVariable Long id, @RequestBody(required = false) JsonNode body) {
    // No body, no field or null -> GOOD (default). A non-text value (e.g. 5) is passed on as invalid -> 400.
    JsonNode value = body == null ? null : body.get("condition");
    String condition = value == null || value.isNull() ? null : (value.isTextual() ? value.asText() : value.toString());
    return Map.of("loan", loanService.returnLoan(id, condition));
  }

  @GetMapping("/{id}/renewals")
  public Map<String, List<RenewalHistory>> listRenewals(@PathVariable Long id) {
    return Map.of("history", loanService.listRenewalHistory(id));
  }

  @PostMapping
  public ResponseEntity<Map<String, Loan>> createLoan(@RequestBody CreateLoanRequest request) {
    Loan created = loanService.createLoan(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("loan", created));
  }
}
