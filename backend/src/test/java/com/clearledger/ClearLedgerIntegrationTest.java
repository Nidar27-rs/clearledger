package com.clearledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.clearledger.dto.AccountDtos.CreateAccountRequest;
import com.clearledger.dto.AuthDtos.LoginRequest;
import com.clearledger.dto.AuthDtos.RegisterRequest;
import com.clearledger.dto.PaymentDtos.CreatePaymentRequest;
import com.clearledger.dto.PaymentDtos.ReversePaymentRequest;
import com.clearledger.entity.Account;
import com.clearledger.entity.Customer;
import com.clearledger.entity.User;
import com.clearledger.entity.enums.AccountType;
import com.clearledger.entity.enums.ReconciliationStatus;
import com.clearledger.entity.enums.Role;
import com.clearledger.entity.enums.TransactionStatus;
import com.clearledger.repository.AccountRepository;
import com.clearledger.repository.CustomerRepository;
import com.clearledger.repository.JournalEntryRepository;
import com.clearledger.repository.PaymentEventRepository;
import com.clearledger.repository.TransactionRepository;
import com.clearledger.repository.UserRepository;
import com.clearledger.service.OutboxPublisherService;
import com.clearledger.service.PaymentEventConsumerService;
import com.clearledger.service.ReconciliationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClearLedgerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private JournalEntryRepository journalEntryRepository;
    @Autowired private PaymentEventRepository paymentEventRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OutboxPublisherService outboxPublisherService;
    @Autowired private PaymentEventConsumerService consumerService;
    @Autowired private ReconciliationService reconciliationService;

    private String adminToken;
    private String customerToken;
    private Long customerAccountA;
    private Long customerAccountB;

    @BeforeEach
    void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        // Create Admin user
        User admin = new User();
        admin.setEmail("admin-" + suffix + "@clearledger.bank");
        admin.setFullName("Test Admin");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(Role.ROLE_ADMIN);
        admin.setEnabled(true);
        admin = userRepository.save(admin);
        Customer adminCustomer = new Customer();
        adminCustomer.setUser(admin);
        adminCustomer.setCustomerCode("ADM-" + suffix);
        customerRepository.save(adminCustomer);

        adminToken = login(admin.getEmail(), "AdminPass@123");

        // Register customer via REST endpoint
        RegisterRequest reg = new RegisterRequest(
                "Riya Sharma", "riya-" + suffix + "@example.com", "RiyaPass@123", "+91-9000011111", "Pune");
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        customerToken = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("token").asText();

        customerAccountA = createAccount(customerToken, "Riya Primary", AccountType.SAVINGS, new BigDecimal("10000.00"));
        customerAccountB = createAccount(adminToken, "Merchant Reserve", AccountType.CURRENT, new BigDecimal("5000.00"));
    }

    @Test
    void authenticationAndRoleBasedAccessControl() throws Exception {
        // Unauthenticated blocked
        mockMvc.perform(get("/api/accounts")).andExpect(status().isUnauthorized());

        // Bad credentials rejected
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("nobody@example.com", "wrong"))))
                .andExpect(status().isUnauthorized());

        // Customer forbidden from admin endpoints
        mockMvc.perform(post("/api/reconciliation/run")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // Admin allowed
        mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void successfulPaymentAndDoubleEntryBalanceAndReversal() throws Exception {
        String idempKey = "KEY-" + UUID.randomUUID();
        CreatePaymentRequest req = new CreatePaymentRequest(
                customerAccountA, customerAccountB, new BigDecimal("2500.00"), "Test invoice payment", null);

        MvcResult res = mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", idempKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("POSTED"))
                .andExpect(jsonPath("$.idempotentReplay").value(false))
                .andReturn();

        JsonNode created = objectMapper.readTree(res.getResponse().getContentAsString());
        Long txId = created.get("id").asLong();

        // Check balances
        assertThat(getBalance(customerAccountA)).isEqualByComparingTo("7500.00");
        assertThat(getBalance(customerAccountB)).isEqualByComparingTo("7500.00");

        // Verify double-entry entries exist and balance
        mockMvc.perform(get("/api/ledger/transactions/" + txId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        assertGlobalLedgerBalanced();

        // Duplicate idempotency key returns original without double-charging
        mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", idempKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Idempotent-Replay", "true"))
                .andExpect(jsonPath("$.id").value(txId))
                .andExpect(jsonPath("$.idempotentReplay").value(true));

        assertThat(getBalance(customerAccountA)).isEqualByComparingTo("7500.00");
        assertThat(getBalance(customerAccountB)).isEqualByComparingTo("7500.00");

        // Same key with DIFFERENT payload returns 409 Conflict
        CreatePaymentRequest mutated = new CreatePaymentRequest(
                customerAccountA, customerAccountB, new BigDecimal("3000.00"), "Different amount", null);
        mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", idempKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mutated)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_MISMATCH"));

        // Reverse payment via compensating journal entry
        mockMvc.perform(post("/api/payments/" + txId + "/reverse")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReversePaymentRequest("Duplicate billing"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionType").value("REVERSAL"))
                .andExpect(jsonPath("$.status").value("POSTED"));

        // Original transaction marked REVERSED, never deleted; original journal entries still present
        assertThat(transactionRepository.findById(txId).orElseThrow().getStatus()).isEqualTo(TransactionStatus.REVERSED);
        assertThat(journalEntryRepository.findByTransactionIdOrderByIdAsc(txId)).hasSize(2);
        assertThat(getBalance(customerAccountA)).isEqualByComparingTo("10000.00");
        assertThat(getBalance(customerAccountB)).isEqualByComparingTo("5000.00");
        assertGlobalLedgerBalanced();
    }

    @Test
    void validationInsufficientBalanceSelfTransferInvalidReceiverAndHighValueReview() throws Exception {
        // Insufficient balance
        CreatePaymentRequest overdraw = new CreatePaymentRequest(
                customerAccountA, customerAccountB, new BigDecimal("50000.00"), "Overdraw test", null);
        mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overdraw)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"));
        assertThat(getBalance(customerAccountA)).isEqualByComparingTo("10000.00");

        // Self-transfer rejected
        CreatePaymentRequest self = new CreatePaymentRequest(
                customerAccountA, customerAccountA, new BigDecimal("100.00"), "Self test", null);
        mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(self)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SELF_TRANSFER_NOT_ALLOWED"));

        // Invalid receiver rejected
        CreatePaymentRequest badDest = new CreatePaymentRequest(
                customerAccountA, 999999L, new BigDecimal("100.00"), "Invalid receiver", null);
        mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badDest)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DESTINATION_ACCOUNT_NOT_FOUND"));

        // High-value transfer triggers REVIEW_REQUIRED without moving funds
        Long richAcct = createAccount(adminToken, "Rich Corp", AccountType.CORPORATE, new BigDecimal("1000000.00"));
        CreatePaymentRequest highValue = new CreatePaymentRequest(
                richAcct, customerAccountB, new BigDecimal("600000.00"), "Large capital transfer", null);
        mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(highValue)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("REVIEW_REQUIRED"));
        assertThat(getBalance(richAcct)).isEqualByComparingTo("1000000.00");
    }

    @Test
    void concurrentTransfersNeverOverdrawBalance() throws Exception {
        Long sharedSource = createAccount(adminToken, "Concurrent Source", AccountType.CURRENT, new BigDecimal("1000.00"));
        Long target = createAccount(adminToken, "Concurrent Target", AccountType.SAVINGS, BigDecimal.ZERO);

        int threads = 6;
        BigDecimal eachTransfer = new BigDecimal("400.00");
        // Only 2 of 6 transfers (800 <= 1000) should succeed!
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Callable<Void>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            int idx = i;
            tasks.add(() -> {
                CreatePaymentRequest req = new CreatePaymentRequest(
                        sharedSource, target, eachTransfer, "Concurrent #" + idx, "CONC-" + UUID.randomUUID());
                MvcResult res = mockMvc.perform(post("/api/payments")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                        .andReturn();
                int status = res.getResponse().getStatus();
                if (status == 201) succeeded.incrementAndGet();
                else if (status == 422 || status == 409) rejected.incrementAndGet();
                return null;
            });
        }
        List<Future<Void>> futures = pool.invokeAll(tasks);
        for (Future<Void> f : futures) f.get();
        pool.shutdown();

        assertThat(succeeded.get()).isEqualTo(2);
        assertThat(rejected.get()).isEqualTo(4);
        assertThat(getBalance(sharedSource)).isEqualByComparingTo("200.00");
        assertThat(getBalance(target)).isEqualByComparingTo("800.00");
        assertGlobalLedgerBalanced();
    }

    @Test
    void idempotentEventConsumptionAndReconciliationMismatchDetection() {
        String eventId = "EVT-DEDUP-" + UUID.randomUUID().toString().substring(0, 8);
        String payload = "{\"eventId\":\"" + eventId + "\",\"eventType\":\"PaymentPosted\",\"transactionReference\":\"TXN-DEDUP1\"}";

        consumerService.processIncomingEvent("clearledger.payment.events", payload, "KAFKA");
        consumerService.processIncomingEvent("clearledger.payment.events", payload, "KAFKA");

        long matches = paymentEventRepository.findByEventId(eventId).isPresent() ? 1 : 0;
        assertThat(matches).isEqualTo(1);
        assertThat(paymentEventRepository.findByEventId(eventId).orElseThrow().getRetryCount()).isEqualTo(0);

        // Reconciliation detects manually corrupted balance without silently modifying it
        Account a = accountRepository.findById(customerAccountA).orElseThrow();
        BigDecimal trueBalance = a.getBalance();
        a.setBalance(trueBalance.add(new BigDecimal("123.45")));
        accountRepository.save(a);

        var failedReport = reconciliationService.runReconciliation("test-runner");
        assertThat(failedReport.status()).isEqualTo(ReconciliationStatus.FAILED);
        assertThat(failedReport.discrepancyCount()).isGreaterThanOrEqualTo(1);
        // Verify reconciliation did NOT silently alter stored balance
        assertThat(getBalance(customerAccountA)).isEqualByComparingTo(trueBalance.add(new BigDecimal("123.45")));

        // Restore balance so other tests remain clean
        a = accountRepository.findById(customerAccountA).orElseThrow();
        a.setBalance(trueBalance);
        accountRepository.save(a);

        outboxPublisherService.publishPendingEvents();
    }

    private String login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private Long createAccount(String token, String name, AccountType type, BigDecimal deposit) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateAccountRequest(name, type, deposit))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private BigDecimal getBalance(Long accountId) {
        return accountRepository.findById(accountId).orElseThrow().getBalance();
    }

    private void assertGlobalLedgerBalanced() {
        BigDecimal debits = journalEntryRepository.sumAllDebits();
        BigDecimal credits = journalEntryRepository.sumAllCredits();
        assertThat(debits).isEqualByComparingTo(credits);
    }
}
