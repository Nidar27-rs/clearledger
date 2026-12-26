package com.clearledger.repository;

import com.clearledger.entity.LedgerAccount;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerAccountRepository extends JpaRepository<LedgerAccount, Long> {
    Optional<LedgerAccount> findByAccountId(Long accountId);
    Optional<LedgerAccount> findByLedgerCode(String ledgerCode);
    List<LedgerAccount> findBySystemAccountTrue();
}
