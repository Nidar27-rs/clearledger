import React, { useEffect, useState } from 'react';
import { BookOpenCheck, CheckCircle2, AlertTriangle, RefreshCw, Download } from 'lucide-react';
import { api } from '../lib/api';
import { downloadCsv, formatDateTime, formatINR } from '../lib/format';
import type { Account, JournalEntry, LedgerSummary } from '../types/api';
import { EmptyState, ErrorBanner, LoadingState, PageHeader, StatusBadge } from '../components/UiPrimitives';

export const LedgerPage: React.FC = () => {
  const [entries, setEntries] = useState<JournalEntry[]>([]);
  const [summary, setSummary] = useState<LedgerSummary | null>(null);
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [selectedAccountId, setSelectedAccountId] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = async (acctId = selectedAccountId) => {
    setLoading(true);
    setError('');
    try {
      const [sum, accts, list] = await Promise.all([
        api.get<LedgerSummary>('/ledger/summary'),
        api.get<Account[]>('/accounts'),
        acctId
          ? api.get<JournalEntry[]>(`/ledger/${acctId}`)
          : api.get<JournalEntry[]>('/ledger/entries'),
      ]);
      setSummary(sum);
      setAccounts(accts);
      setEntries(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load financial ledger');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load(selectedAccountId);
  }, [selectedAccountId]);

  const exportCsv = () => {
    downloadCsv(
      'clearledger-journal-entries.csv',
      ['Transaction Ref', 'Batch ID', 'Account Number', 'Ledger Code', 'Type', 'Debit (INR)', 'Credit (INR)', 'Running Balance', 'Currency', 'Status', 'Audit Ref', 'Posted At'],
      entries.map((e) => [
        e.transactionReference,
        e.journalBatchId,
        e.accountNumber,
        e.ledgerCode,
        e.entryType,
        e.debitAmount,
        e.creditAmount,
        e.runningBalance,
        e.currency,
        e.postingStatus,
        e.auditReference,
        e.postedAt,
      ])
    );
  };

  return (
    <div>
      <PageHeader
        title="Financial Ledger"
        subtitle="Immutable double-entry journal lines enforcing TOTAL DEBITS = TOTAL CREDITS across every posting."
        actions={
          <>
            <button onClick={exportCsv} disabled={entries.length === 0} className="cl-btn-secondary">
              <Download className="h-4 w-4" /> Export CSV
            </button>
            <button onClick={() => load()} className="cl-btn-secondary">
              <RefreshCw className="h-4 w-4" /> Refresh
            </button>
          </>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

      {/* Global Double-Entry Invariant Banner */}
      {summary && (
        <div
          className={`mb-5 grid grid-cols-1 gap-4 rounded-xl border p-5 md:grid-cols-4 ${
            summary.balanced ? 'border-teal-200 bg-teal-50/70' : 'border-rose-200 bg-rose-50'
          }`}
        >
          <div className="flex items-center gap-3 md:col-span-2">
            {summary.balanced ? (
              <CheckCircle2 className="h-8 w-8 shrink-0 text-teal-600" />
            ) : (
              <AlertTriangle className="h-8 w-8 shrink-0 text-rose-600" />
            )}
            <div>
              <div className="text-sm font-semibold text-slate-900">
                {summary.balanced ? 'Global Ledger Balanced (Invariant Holds)' : 'Global Ledger Imbalance Detected'}
              </div>
              <p className="mt-0.5 text-xs text-slate-600">
                {summary.totalEntries} immutable posted journal lines across customer deposit liabilities & bank treasury vault.
              </p>
            </div>
          </div>
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Total Debits</div>
            <div className="mt-1 font-mono text-lg font-bold text-rose-700 tabular-nums">{formatINR(summary.totalDebits)}</div>
          </div>
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">Total Credits</div>
            <div className="mt-1 font-mono text-lg font-bold text-emerald-700 tabular-nums">{formatINR(summary.totalCredits)}</div>
          </div>
        </div>
      )}

      {/* Filter Bar */}
      <div className="cl-card mb-4 flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2 text-xs text-slate-600">
          <BookOpenCheck className="h-4 w-4 text-teal-600" />
          <span>Posted entries are strictly immutable. Reversals create linked compensating lines.</span>
        </div>
        <select
          value={selectedAccountId}
          onChange={(e) => setSelectedAccountId(e.target.value)}
          className="cl-input sm:w-72"
        >
          <option value="">All Visible Ledger Accounts</option>
          {accounts.map((a) => (
            <option key={a.id} value={a.id}>
              {a.accountName} ({a.accountNumber})
            </option>
          ))}
        </select>
      </div>

      {/* Ledger Table */}
      <div className="cl-card overflow-hidden">
        {loading ? (
          <LoadingState label="Loading double-entry journal..." />
        ) : entries.length === 0 ? (
          <div className="p-6">
            <EmptyState title="No journal entries found" description="Posted transfers and opening deposits will appear here." />
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead>
                <tr>
                  <th className="cl-th">Transaction Ref</th>
                  <th className="cl-th">Account / Ledger</th>
                  <th className="cl-th">Type</th>
                  <th className="cl-th text-right">Debit (INR)</th>
                  <th className="cl-th text-right">Credit (INR)</th>
                  <th className="cl-th text-right">Running Balance</th>
                  <th className="cl-th">Status</th>
                  <th className="cl-th">Timestamp</th>
                </tr>
              </thead>
              <tbody>
                {entries.map((e) => (
                  <tr key={e.id} className="hover:bg-slate-50/70">
                    <td className="cl-td">
                      <div className="font-mono text-xs font-semibold text-slate-900">{e.transactionReference}</div>
                      <div className="font-mono text-[10px] text-slate-400">{e.auditReference}</div>
                    </td>
                    <td className="cl-td">
                      <div className="font-mono text-xs text-slate-800">{e.accountNumber}</div>
                      <div className="text-[11px] text-slate-500">
                        <span className="font-mono text-teal-700">{e.ledgerCode}</span> ({e.ledgerType})
                      </div>
                    </td>
                    <td className="cl-td">
                      <StatusBadge status={e.entryType} />
                    </td>
                    <td className="cl-td text-right font-mono text-xs font-semibold text-rose-700 tabular-nums">
                      {e.debitAmount > 0 ? formatINR(e.debitAmount) : '—'}
                    </td>
                    <td className="cl-td text-right font-mono text-xs font-semibold text-emerald-700 tabular-nums">
                      {e.creditAmount > 0 ? formatINR(e.creditAmount) : '—'}
                    </td>
                    <td className="cl-td text-right font-mono text-xs font-bold text-slate-900 tabular-nums">
                      {formatINR(e.runningBalance)}
                    </td>
                    <td className="cl-td">
                      <StatusBadge status={e.postingStatus} />
                    </td>
                    <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(e.postedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};
