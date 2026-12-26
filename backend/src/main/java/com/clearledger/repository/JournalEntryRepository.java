package com.clearledger.repository;

import com.clearledger.entity.JournalEntry;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {
    List<JournalEntry> findByLedgerAccountIdOrderByPostedAtAscIdAsc(Long ledgerAccountId);
    List<JournalEntry> findByLedgerAccountIdOrderByPostedAtDescIdDesc(Long ledgerAccountId);
    List<JournalEntry> findByTransactionIdOrderByIdAsc(Long transactionId);
    List<JournalEntry> findByTransactionReferenceOrderByIdAsc(String transactionReference);
    List<JournalEntry> findAllByOrderByPostedAtDescIdDesc();
    boolean existsByTransactionId(Long transactionId);

    @Query("SELECT COALESCE(SUM(j.debitAmount), 0) FROM JournalEntry j")
    BigDecimal sumAllDebits();

    @Query("SELECT COALESCE(SUM(j.creditAmount), 0) FROM JournalEntry j")
    BigDecimal sumAllCredits();

    @Query("SELECT COALESCE(SUM(j.debitAmount), 0) FROM JournalEntry j WHERE j.ledgerAccount.id = :ledgerAccountId")
    BigDecimal sumDebitsByLedgerAccount(@Param("ledgerAccountId") Long ledgerAccountId);

    @Query("SELECT COALESCE(SUM(j.creditAmount), 0) FROM JournalEntry j WHERE j.ledgerAccount.id = :ledgerAccountId")
    BigDecimal sumCreditsByLedgerAccount(@Param("ledgerAccountId") Long ledgerAccountId);
}
