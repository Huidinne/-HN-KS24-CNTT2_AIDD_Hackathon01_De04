package com.booknest.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDate;

/** One row per successful renewal of a loan (table created by Hibernate: ddl-auto=update). */
@Entity
@Table(name = "renewal_history", indexes = @Index(name = "idx_renewal_history_loan", columnList = "loan_id"))
public class RenewalHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "loan_id", nullable = false)
  private Loan loan;

  @Column(name = "old_due_date", nullable = false)
  private LocalDate oldDueDate;

  @Column(name = "new_due_date", nullable = false)
  private LocalDate newDueDate;

  @Column(name = "extra_days", nullable = false)
  private int extraDays;

  @Column(nullable = false)
  private int fine;

  @Column(name = "renewed_on", nullable = false)
  private LocalDate renewedOn;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Loan getLoan() { return loan; }
  public void setLoan(Loan loan) { this.loan = loan; }

  @JsonProperty("loanId")
  public Long getLoanId() { return loan == null ? null : loan.getId(); }

  public LocalDate getOldDueDate() { return oldDueDate; }
  public void setOldDueDate(LocalDate oldDueDate) { this.oldDueDate = oldDueDate; }

  public LocalDate getNewDueDate() { return newDueDate; }
  public void setNewDueDate(LocalDate newDueDate) { this.newDueDate = newDueDate; }

  public int getExtraDays() { return extraDays; }
  public void setExtraDays(int extraDays) { this.extraDays = extraDays; }

  public int getFine() { return fine; }
  public void setFine(int fine) { this.fine = fine; }

  public LocalDate getRenewedOn() { return renewedOn; }
  public void setRenewedOn(LocalDate renewedOn) { this.renewedOn = renewedOn; }
}
