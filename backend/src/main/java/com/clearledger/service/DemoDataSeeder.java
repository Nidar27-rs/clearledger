package com.clearledger.service;

import com.clearledger.entity.Account;
import com.clearledger.entity.Customer;
import com.clearledger.entity.JournalEntry;
import com.clearledger.entity.Transaction;
import com.clearledger.entity.User;
import com.clearledger.entity.enums.AccountStatus;
import com.clearledger.entity.enums.AccountType;
import com.clearledger.entity.enums.Role;
import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.entity.enums.TransactionType;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.CustomerRepository;
import com.clearledger.repository.JournalEntryRepository;
import com.clearledger.repository.TransactionRepository;
import com.clearledger.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds realistic banking demo data strictly through proper double-entry ledger postings
 * so TOTAL DEBITS == TOTAL CREDITS and Reconciliation immediately passes on first launch.
 */
@Component
@ConditionalOnProperty(name = "clearledger.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final LedgerService ledgerService;
    private final OutboxService outboxService;
    private final OutboxPublisherService outboxPublisherService;
    private final ReconciliationService reconciliationService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(
            UserRepository userRepository,
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            JournalEntryRepository journalEntryRepository,
            LedgerService ledgerService,
            OutboxService outboxService,
            OutboxPublisherService outboxPublisherService,
            ReconciliationService reconciliationService,
            AuditService auditService,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.ledgerService = ledgerService;
        this.outboxService = outboxService;
        this.outboxPublisherService = outboxPublisherService;
        this.reconciliationService = reconciliationService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }
        log.info("Seeding ClearLedger educational simulation dataset...");
        ledgerService.ensureTreasuryLedgerAccount();

        User admin = createUser("admin@clearledger.bank", "ClearLedger Admin", "Admin@2026!", Role.ROLE_ADMIN);
        createCustomer(admin, "CUST-ADM001", "+91-98765-00001", "Mumbai HQ, Financial District");

        User aarav = createUser("aarav.mehta@example.com", "Aarav Mehta", "Customer@2026!", Role.ROLE_CUSTOMER);
        Customer cAarav = createCustomer(aarav, "CUST-100201", "+91-98201-11223", "Bandra West, Mumbai");

        User priya = createUser("priya.nair@example.com", "Priya Nair", "Customer@2026!", Role.ROLE_CUSTOMER);
        Customer cPriya = createCustomer(priya, "CUST-100202", "+91-98450-44556", "Indiranagar, Bengaluru");

        User vikram = createUser("vikram.rao@example.com", "Vikram Rao", "Customer@2026!", Role.ROLE_CUSTOMER);
        Customer cVikram = createCustomer(vikram, "CUST-100203", "+91-99001-77889", "Jubilee Hills, Hyderabad");

        Instant baseTime = Instant.now().minus(6, ChronoUnit.DAYS);

        Account aaravSavings = createFundedAccount(cAarav, "CL001000000101", "Aarav Primary Savings", AccountType.SAVINGS, "450000.00", baseTime);
        Account aaravCurrent = createFundedAccount(cAarav, "CL001000000102", "Mehta Consulting Current", AccountType.CURRENT, "320000.00", baseTime);
        Account priyaSavings = createFundedAccount(cPriya, "CL001000000201", "Priya Personal Savings", AccountType.SAVINGS, "285000.00", baseTime);
        Account vikramCorp = createFundedAccount(cVikram, "CL001000000301", "Rao Logistics Corporate", AccountType.CORPORATE, "980000.00", baseTime);
        Account treasuryOps = createFundedAccount(cVikram, "CL001000000302", "Rao Payroll Reserve", AccountType.CURRENT, "195000.00", baseTime);

        // Historical posted transfers spread across 6 days
        seedPostedTransfer(aaravSavings, priyaSavings, "42500.00", "Q4 Design Retainer Settlement", "TXN-SEED100001", baseTime.plus(4, ChronoUnit.HOURS));
        seedPostedTransfer(vikramCorp, aaravCurrent, "125000.00", "Supply Chain Advisory Invoice #408", "TXN-SEED100002", baseTime.plus(1, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS));
        seedPostedTransfer(priyaSavings, vikramCorp, "18750.00", "Freight Logistics Prepayment", "TXN-SEED100003", baseTime.plus(2, ChronoUnit.DAYS).plus(5, ChronoUnit.HOURS));
        seedPostedTransfer(vikramCorp, treasuryOps, "65000.00", "Monthly Payroll Allocation", "TXN-SEED100004", baseTime.plus(3, ChronoUnit.DAYS).plus(1, ChronoUnit.HOURS));
        seedPostedTransfer(aaravCurrent, priyaSavings, "38200.00", "Product UX Audit Milestone 2", "TXN-SEED100005", baseTime.plus(3, ChronoUnit.DAYS).plus(7, ChronoUnit.HOURS));
        seedPostedTransfer(treasuryOps, aaravSavings, "29000.00", "Reimbursement Settlement Batch", "TXN-SEED100006", baseTime.plus(4, ChronoUnit.DAYS).plus(3, ChronoUnit.HOURS));
        seedPostedTransfer(priyaSavings, aaravSavings, "14900.00", "Shared Conference Travel Split", "TXN-SEED100007", baseTime.plus(5, ChronoUnit.DAYS).plus(4, ChronoUnit.HOURS));
        seedPostedTransfer(vikramCorp, priyaSavings, "54000.00", "Cloud Architecture Consultation", "TXN-SEED100008", baseTime.plus(5, ChronoUnit.DAYS).plus(9, ChronoUnit.HOURS));
        seedPostedTransfer(aaravCurrent, vikramCorp, "71250.00", "Annual Warehouse Software License", "TXN-SEED100009", Instant.now().minus(6, ChronoUnit.HOURS));

        // Seed a posted transfer + compensating reversal (immutable double-entry demonstration!)
        Transaction originalForRev = seedPostedTransfer(aaravSavings, vikramCorp, "22000.00", "Duplicate Vendor Invoice #912", "TXN-SEED100010", baseTime.plus(4, ChronoUnit.DAYS).plus(6, ChronoUnit.HOURS));
        seedReversal(originalForRev, "REV-SEED100010", "Reversal of duplicate vendor invoice #912", baseTime.plus(4, ChronoUnit.DAYS).plus(8, ChronoUnit.HOURS));

        // Seed a failed transfer (no ledger entries posted!)
        seedFailedTransfer(priyaSavings, vikramCorp, "850000.00", "Bulk Equipment Purchase Attempt", "TXN-SEED100011",
                "Insufficient available balance.", baseTime.plus(2, ChronoUnit.DAYS).plus(9, ChronoUnit.HOURS));
        seedFailedTransfer(aaravSavings, priyaSavings, "640000.00", "High Value Outbound Test", "TXN-SEED100012",
                "Insufficient available balance.", Instant.now().minus(3, ChronoUnit.HOURS));

        // Seed a REVIEW_REQUIRED transfer (exceeds INR 5,00,000 automated threshold)
        seedReviewTransfer(vikramCorp, aaravCurrent, "575000.00", "Strategic Capital Equipment Transfer", "TXN-SEED100013",
                Instant.now().minus(2, ChronoUnit.HOURS));

        auditService.logAs("system@clearledger.internal", "SYSTEM", "DEMO_SEED_COMPLETED", "SYSTEM",
                "SEED-V1", Map.of("accounts", 5, "customers", 4, "transactions", 14), null);

        // Run initial reconciliation and dispatch outbox events so Event Monitoring is populated immediately
        reconciliationService.runReconciliation("system@clearledger.internal");
        outboxPublisherService.publishPendingEvents();

        log.info("ClearLedger seed complete. Demo admin: admin@clearledger.bank | Customer: aarav.mehta@example.com");
    }

    private User createUser(String email, String fullName, String rawPassword, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setEnabled(true);
        return userRepository.save(u);
    }

    private Customer createCustomer(User user, String code, String phone, String address) {
        Customer c = new Customer();
        c.setUser(user);
        c.setCustomerCode(code);
        c.setPhone(phone);
        c.setAddress(address);
        c.setKycStatus("VERIFIED");
        return customerRepository.save(c);
    }

    private Account createFundedAccount(Customer customer, String acctNum, String name, AccountType type,
                                        String openingAmount, Instant createdAt) {
        BigDecimal balance = new BigDecimal(openingAmount).setScale(4, RoundingMode.HALF_UP);
        Account a = new Account();
        a.setCustomer(customer);
        a.setAccountNumber(acctNum);
        a.setAccountName(name);
        a.setAccountType(type);
        a.setCurrency("INR");
        a.setBalance(balance);
        a.setStatus(AccountStatus.ACTIVE);
        a.setCreatedAt(createdAt);
        a.setUpdatedAt(createdAt);
        a = accountRepository.save(a);

        ledgerService.createCustomerLedgerAccount(a);
        ledgerService.postOpeningFunding(a, balance, "FND-" + acctNum, createdAt);
        return a;
    }

    private Transaction seedPostedTransfer(Account source, Account dest, String amtStr, String desc, String ref, Instant at) {
        BigDecimal amount = new BigDecimal(amtStr).setScale(4, RoundingMode.HALF_UP);
        source.setBalance(source.getBalance().subtract(amount));
        dest.setBalance(dest.getBalance().add(amount));
        accountRepository.save(source);
        accountRepository.save(dest);

        Transaction tx = new Transaction();
        tx.setTransactionReference(ref);
        tx.setSourceAccount(source);
        tx.setDestinationAccount(dest);
        tx.setAmount(amount);
        tx.setCurrency("INR");
        tx.setStatus(TransactionStatus.POSTED);
        tx.setTransactionType(TransactionType.TRANSFER);
        tx.setDescription(desc);
        tx.setIdempotencyKey("IDEMP-" + ref);
        tx.setCreatedAt(at);
        tx.setUpdatedAt(at);
        tx.setPostedAt(at);
        tx = transactionRepository.save(tx);

        ledgerService.postInternalTransfer(tx, source, dest, amount, "TRANSFER", null, null);
        outboxService.enqueuePaymentEvent("PaymentPosted", ref, Map.of(
                "transactionId", tx.getId(),
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString(),
                "currency", "INR"
        ));
        return tx;
    }

    private void seedReversal(Transaction original, String revRef, String reason, Instant at) {
        Account origSender = original.getSourceAccount();
        Account origReceiver = original.getDestinationAccount();
        BigDecimal amount = original.getAmount();

        origReceiver.setBalance(origReceiver.getBalance().subtract(amount));
        origSender.setBalance(origSender.getBalance().add(amount));
        accountRepository.save(origReceiver);
        accountRepository.save(origSender);

        original.setStatus(TransactionStatus.REVERSED);
        transactionRepository.save(original);

        Transaction rev = new Transaction();
        rev.setTransactionReference(revRef);
        rev.setSourceAccount(origReceiver);
        rev.setDestinationAccount(origSender);
        rev.setAmount(amount);
        rev.setCurrency("INR");
        rev.setStatus(TransactionStatus.POSTED);
        rev.setTransactionType(TransactionType.REVERSAL);
        rev.setDescription(reason);
        rev.setReversalOfTransactionId(original.getId());
        rev.setCreatedAt(at);
        rev.setUpdatedAt(at);
        rev.setPostedAt(at);
        rev = transactionRepository.save(rev);

        List<JournalEntry> origEntries = journalEntryRepository.findByTransactionIdOrderByIdAsc(original.getId());
        Long origDebitId = origEntries.stream().filter(e -> e.getDebitAmount().compareTo(BigDecimal.ZERO) > 0)
                .map(JournalEntry::getId).findFirst().orElse(null);
        Long origCreditId = origEntries.stream().filter(e -> e.getCreditAmount().compareTo(BigDecimal.ZERO) > 0)
                .map(JournalEntry::getId).findFirst().orElse(null);

        ledgerService.postInternalTransfer(rev, origReceiver, origSender, amount, "REVERSAL", origCreditId, origDebitId);
        outboxService.enqueuePaymentEvent("PaymentReversed", revRef, Map.of(
                "originalTransactionReference", original.getTransactionReference(),
                "reversalTransactionReference", revRef,
                "amount", amount.toPlainString(),
                "reason", reason
        ));
    }

    private void seedFailedTransfer(Account source, Account dest, String amtStr, String desc, String ref, String reason, Instant at) {
        BigDecimal amount = new BigDecimal(amtStr).setScale(4, RoundingMode.HALF_UP);
        Transaction tx = new Transaction();
        tx.setTransactionReference(ref);
        tx.setSourceAccount(source);
        tx.setDestinationAccount(dest);
        tx.setAmount(amount);
        tx.setCurrency("INR");
        tx.setStatus(TransactionStatus.FAILED);
        tx.setTransactionType(TransactionType.TRANSFER);
        tx.setDescription(desc);
        tx.setFailureReason(reason);
        tx.setCreatedAt(at);
        tx.setUpdatedAt(at);
        tx = transactionRepository.save(tx);

        outboxService.enqueuePaymentEvent("PaymentFailed", ref, Map.of(
                "transactionId", tx.getId(),
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString(),
                "reason", reason
        ));
    }

    private void seedReviewTransfer(Account source, Account dest, String amtStr, String desc, String ref, Instant at) {
        BigDecimal amount = new BigDecimal(amtStr).setScale(4, RoundingMode.HALF_UP);
        Transaction tx = new Transaction();
        tx.setTransactionReference(ref);
        tx.setSourceAccount(source);
        tx.setDestinationAccount(dest);
        tx.setAmount(amount);
        tx.setCurrency("INR");
        tx.setStatus(TransactionStatus.REVIEW_REQUIRED);
        tx.setTransactionType(TransactionType.TRANSFER);
        tx.setDescription(desc);
        tx.setCreatedAt(at);
        tx.setUpdatedAt(at);
        tx = transactionRepository.save(tx);

        outboxService.enqueuePaymentEvent("PaymentInitiated", ref, Map.of(
                "transactionId", tx.getId(),
                "sourceAccount", source.getAccountNumber(),
                "destinationAccount", dest.getAccountNumber(),
                "amount", amount.toPlainString(),
                "status", "REVIEW_REQUIRED"
        ));
        outboxService.enqueuePaymentEvent("PaymentValidated", ref, Map.of(
                "transactionId", tx.getId(),
                "status", "REVIEW_REQUIRED",
                "reason", "Exceeds automated posting threshold INR 500000.00"
        ));
    }
}
