package com.booknest.repository;

import com.booknest.model.RenewalHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RenewalHistoryRepository extends JpaRepository<RenewalHistory, Long> {
  List<RenewalHistory> findByLoan_IdOrderByIdAsc(Long loanId);
}
