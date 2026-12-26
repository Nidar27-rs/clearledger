package com.clearledger.repository;

import com.clearledger.entity.Transaction;
import com.clearledger.entity.enums.TransactionStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    Optional<Transaction> findByTransactionReference(String transactionReference);
    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);
    boolean existsByReversalOfTransactionId(Long reversalOfTransactionId);
    List<Transaction> findAllByOrderByCreatedAtDesc();

    @Query("SELECT t FROM Transaction t WHERE t.sourceAccount.id = :accountId OR t.destinationAccount.id = :accountId ORDER BY t.createdAt DESC")
    List<Transaction> findByAccountId(@Param("accountId") Long accountId);

    @Query("SELECT t FROM Transaction t WHERE t.sourceAccount.customer.id = :customerId OR t.destinationAccount.customer.id = :customerId ORDER BY t.createdAt DESC")
    List<Transaction> findByCustomerId(@Param("customerId") Long customerId);

    long countByStatus(TransactionStatus status);

    @Query("SELECT t.transactionReference FROM Transaction t GROUP BY t.transactionReference HAVING COUNT(t) > 1")
    List<String> findDuplicateReferences();

    List<Transaction> findByStatusIn(List<TransactionStatus> statuses);

    @Query("SELECT t FROM Transaction t WHERE t.createdAt >= :from AND t.createdAt <= :to ORDER BY t.createdAt DESC")
    List<Transaction> findBetween(@Param("from") Instant from, @Param("to") Instant to);
}
