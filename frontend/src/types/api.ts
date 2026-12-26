export type Role = 'ROLE_ADMIN' | 'ROLE_CUSTOMER';
export type AccountStatus = 'ACTIVE' | 'FROZEN' | 'CLOSED';
export type AccountType = 'SAVINGS' | 'CURRENT' | 'CORPORATE';
export type TransactionStatus = 'INITIATED' | 'PROCESSING' | 'POSTED' | 'FAILED' | 'REVERSED' | 'REVIEW_REQUIRED';
export type TransactionType = 'TRANSFER' | 'REVERSAL' | 'OPENING_FUNDING';
export type ReconciliationStatus = 'PASS' | 'WARNING' | 'FAILED';
export type EventProcessingStatus = 'RECEIVED' | 'PROCESSED' | 'RETRYING' | 'FAILED' | 'DEAD_LETTERED';
export type OutboxStatus = 'PENDING' | 'PUBLISHED' | 'RETRY_SCHEDULED' | 'DEAD_LETTERED';

export interface UserProfile {
  id: number;
  email: string;
  fullName: string;
  role: Role;
  customerCode: string | null;
  kycStatus: string;
  phone: string | null;
}

export interface AuthResponse {
  token: string;
  tokenType: string;
  expiresInMs: number;
  user: UserProfile;
}

export interface Account {
  id: number;
  customerId: number;
  customerName: string;
  customerCode: string;
  customerEmail: string | null;
  accountNumber: string;
  accountName: string;
  accountType: AccountType;
  currency: string;
  balance: number | null;
  status: AccountStatus;
  ledgerCode: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Payment {
  id: number;
  transactionReference: string;
  sourceAccountId: number;
  sourceAccountNumber: string;
  sourceAccountName: string;
  destinationAccountId: number;
  destinationAccountNumber: string;
  destinationAccountName: string;
  amount: number;
  currency: string;
  status: TransactionStatus;
  transactionType: TransactionType;
  description: string | null;
  failureReason: string | null;
  idempotencyKey: string | null;
  reversalOfTransactionId: number | null;
  idempotentReplay: boolean;
  createdAt: string;
  updatedAt: string;
  postedAt: string | null;
}

export interface JournalEntry {
  id: number;
  journalBatchId: string;
  transactionId: number | null;
  transactionReference: string;
  ledgerAccountId: number;
  ledgerCode: string;
  ledgerAccountName: string;
  ledgerType: string;
  accountNumber: string;
  debitAmount: number;
  creditAmount: number;
  currency: string;
  entryType: string;
  postingStatus: string;
  runningBalance: number;
  description: string | null;
  reversalOfEntryId: number | null;
  auditReference: string;
  postedAt: string;
}

export interface LedgerSummary {
  totalDebits: number;
  totalCredits: number;
  netImbalance: number;
  balanced: boolean;
  totalEntries: number;
}

export interface PaymentEvent {
  id: number;
  eventId: string;
  eventType: string;
  topic: string;
  transactionReference: string | null;
  payload: string;
  deliveryChannel: string;
  processingStatus: EventProcessingStatus;
  retryCount: number;
  errorMessage: string | null;
  createdAt: string;
  processedAt: string | null;
}

export interface OutboxEvent {
  id: number;
  eventId: string;
  eventType: string;
  topic: string;
  aggregateId: string;
  status: OutboxStatus;
  retryCount: number;
  lastError: string | null;
  createdAt: string;
  publishedAt: string | null;
}

export interface EventSummary {
  totalEvents: number;
  processedEvents: number;
  retryingEvents: number;
  failedEvents: number;
  deadLetteredEvents: number;
  outboxPending: number;
  outboxPublished: number;
  outboxDeadLettered: number;
  transportMode: string;
}

export interface ReconciliationAccountDetail {
  accountId: number;
  accountNumber: string;
  accountName: string;
  storedBalance: number;
  ledgerCalculatedBalance: number;
  difference: number;
  status: string;
}

export interface ReconciliationReport {
  id: number;
  reportReference: string;
  status: ReconciliationStatus;
  accountsChecked: number;
  discrepancyCount: number;
  missingEntryCount: number;
  duplicateReferenceCount: number;
  totalDebits: number;
  totalCredits: number;
  netLedgerImbalance: number;
  summary: string;
  accountDetails: ReconciliationAccountDetail[];
  triggeredBy: string;
  runAt: string;
}

export interface AuditLog {
  id: number;
  actorEmail: string;
  actorRole: string;
  action: string;
  entityType: string;
  referenceId: string | null;
  metadata: string;
  ipAddress: string | null;
  createdAt: string;
}

export interface VolumePoint {
  date: string;
  volume: number;
  count: number;
  successfulCount: number;
  failedCount: number;
}

export interface AccountSummaryPoint {
  accountId: number;
  accountNumber: string;
  accountName: string;
  balance: number;
  totalInflow: number;
  totalOutflow: number;
  transactionCount: number;
}

export interface AnalyticsOverview {
  totalPaymentVolume: number;
  totalTransactions: number;
  successfulTransactions: number;
  failedTransactions: number;
  pendingTransactions: number;
  reversedTransactions: number;
  reviewRequiredTransactions: number;
  reconciliationStatus: string;
  lastReconciliationAt: string | null;
  totalDebits: number;
  totalCredits: number;
  ledgerBalanced: boolean;
  totalAccounts: number;
  totalBalanceAcrossAccounts: number;
  dailyVolume: VolumePoint[];
  weeklyVolume: VolumePoint[];
  monthlyVolume: VolumePoint[];
  statusDistribution: Record<string, number>;
  recentPayments: Payment[];
  accountSummaries: AccountSummaryPoint[];
  eventSummary: EventSummary;
}

export interface SystemSettings {
  platformName: string;
  currency: string;
  databaseMode: string;
  kafkaEnabled: boolean;
  kafkaPaymentTopic: string;
  kafkaReconciliationTopic: string;
  kafkaDltTopic: string;
  reviewThresholdAmount: number;
  outboxPollIntervalMs: number;
  securityAuthScheme: string;
}

export interface ApiErrorPayload {
  status: number;
  code?: string;
  message: string;
  fieldErrors?: Record<string, string> | null;
}
