import React, { useEffect, useState } from 'react';
import { RotateCcw, Search, Eye, RefreshCw } from 'lucide-react';
import { api } from '../lib/api';
import { formatDateTime, formatINR } from '../lib/format';
import type { JournalEntry, Payment } from '../types/api';
import {
  EmptyState,
  ErrorBanner,
  LoadingState,
  Modal,
  PageHeader,
  StatusBadge,
  SuccessBanner,
} from '../components/UiPrimitives';

export const TransactionsPage: React.FC = () => {
  const [payments, setPayments] = useState<Payment[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const [statusFilter, setStatusFilter] = useState('');
  const [refFilter, setRefFilter] = useState('');

  const [detailTx, setDetailTx] = useState<Payment | null>(null);
  const [journalLines, setJournalLines] = useState<JournalEntry[]>([]);
  const [detailLoading, setDetailLoading] = useState(false);

  const [reverseTarget, setReverseTarget] = useState<Payment | null>(null);
  const [reverseReason, setReverseReason] = useState('Customer requested reversal');
  const [reversing, setReversing] = useState(false);

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const qs = new URLSearchParams();
      if (statusFilter) qs.set('status', statusFilter);
      if (refFilter.trim()) qs.set('reference', refFilter.trim());
      const query = qs.toString() ? `?${qs.toString()}` : '';
      const data = await api.get<Payment[]>(`/payments${query}`);
      setPayments(data);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load transactions');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [statusFilter]);

  const openDetail = async (tx: Payment) => {
    setDetailTx(tx);
    setDetailLoading(true);
    try {
      const entries = await api.get<JournalEntry[]>(`/ledger/transactions/${tx.id}`);
      setJournalLines(entries);
    } catch {
      setJournalLines([]);
    } finally {
      setDetailLoading(false);
    }
  };

  const confirmReverse = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reverseTarget) return;
    setReversing(true);
    setError('');
    try {
      const rev = await api.post<Payment>(`/payments/${reverseTarget.id}/reverse`, { reason: reverseReason });
      setSuccess(
        `Transaction ${reverseTarget.transactionReference} reversed via compensating entry ${rev.transactionReference}. Original ledger lines remain immutable.`
      );
      setReverseTarget(null);
      load();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Reversal failed');
    } finally {
      setReversing(false);
    }
  };

  return (
    <div>
      <PageHeader
        title="Transactions"
        subtitle="Inspect full payment lifecycle history, view linked journal entries, or issue compensating reversals."
        actions={
          <button onClick={load} className="cl-btn-secondary">
            <RefreshCw className="h-4 w-4" />
            Refresh
          </button>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}
      {success && <SuccessBanner message={success} onDismiss={() => setSuccess('')} />}

      {/* Filters */}
      <div className="cl-card mb-4 flex flex-col gap-3 p-4 sm:flex-row sm:items-center">
        <div className="relative flex-1">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="text"
            placeholder="Search by transaction reference (e.g. TXN-...)"
            value={refFilter}
            onChange={(e) => setRefFilter(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && load()}
            className="cl-input pl-9"
          />
        </div>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="cl-input sm:w-52">
          <option value="">All Statuses</option>
          <option value="POSTED">POSTED</option>
          <option value="FAILED">FAILED</option>
          <option value="REVERSED">REVERSED</option>
          <option value="REVIEW_REQUIRED">REVIEW REQUIRED</option>
          <option value="INITIATED">INITIATED</option>
          <option value="PROCESSING">PROCESSING</option>
        </select>
        <button onClick={load} className="cl-btn-primary">Search</button>
      </div>

      <div className="cl-card overflow-hidden">
        {loading ? (
          <LoadingState />
        ) : payments.length === 0 ? (
          <div className="p-6">
            <EmptyState title="No matching transactions" description="Adjust your filters or initiate a new payment." />
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead>
                <tr>
                  <th className="cl-th">Reference</th>
                  <th className="cl-th">Type</th>
                  <th className="cl-th">Source → Destination</th>
                  <th className="cl-th text-right">Amount</th>
                  <th className="cl-th">Status</th>
                  <th className="cl-th">Timestamp</th>
                  <th className="cl-th text-right">Actions</th>
                </tr>
              </thead>
              <tbody>
                {payments.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-50/70">
                    <td className="cl-td">
                      <div className="font-mono text-xs font-semibold text-slate-900">{p.transactionReference}</div>
                      {p.description && <div className="max-w-[210px] truncate text-[11px] text-slate-500">{p.description}</div>}
                    </td>
                    <td className="cl-td">
                      <span className="rounded bg-slate-100 px-2 py-0.5 text-[10px] font-semibold text-slate-700">
                        {p.transactionType}
                      </span>
                    </td>
                    <td className="cl-td text-xs">
                      <div>
                        <span className="font-medium text-slate-800">{p.sourceAccountName}</span>{' '}
                        <span className="font-mono text-[10px] text-slate-400">({p.sourceAccountNumber})</span>
                      </div>
                      <div className="text-slate-500">
                        → <span className="font-medium text-slate-800">{p.destinationAccountName}</span>{' '}
                        <span className="font-mono text-[10px] text-slate-400">({p.destinationAccountNumber})</span>
                      </div>
                    </td>
                    <td className="cl-td text-right font-mono text-xs font-semibold text-slate-900 tabular-nums">
                      {formatINR(p.amount)}
                    </td>
                    <td className="cl-td">
                      <StatusBadge status={p.status} />
                      {p.failureReason && <div className="mt-1 max-w-[160px] truncate text-[10px] text-rose-600">{p.failureReason}</div>}
                    </td>
                    <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(p.createdAt)}</td>
                    <td className="cl-td text-right">
                      <div className="flex justify-end gap-1.5">
                        <button onClick={() => openDetail(p)} className="cl-btn-secondary px-2.5 py-1 text-xs">
                          <Eye className="h-3.5 w-3.5" />
                        </button>
                        {p.status === 'POSTED' && p.transactionType === 'TRANSFER' && (
                          <button
                            onClick={() => {
                              setReverseTarget(p);
                              setReverseReason('Operational reversal request');
                            }}
                            className="cl-btn-secondary px-2.5 py-1 text-xs text-purple-700 hover:bg-purple-50"
                            title="Reverse via compensating ledger entry"
                          >
                            <RotateCcw className="h-3.5 w-3.5" />
                            Reverse
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Detail Modal */}
      <Modal
        open={!!detailTx}
        onClose={() => setDetailTx(null)}
        title={detailTx ? `Transaction Details — ${detailTx.transactionReference}` : ''}
        maxWidth="max-w-3xl"
      >
        {detailTx && (
          <div className="space-y-5">
            <div className="grid grid-cols-2 gap-3 rounded-lg bg-slate-50 p-4 text-xs sm:grid-cols-4">
              <div>
                <div className="text-slate-500">Status</div>
                <div className="mt-1"><StatusBadge status={detailTx.status} /></div>
              </div>
              <div>
                <div className="text-slate-500">Amount</div>
                <div className="mt-1 font-mono font-bold text-slate-900 tabular-nums">{formatINR(detailTx.amount)}</div>
              </div>
              <div>
                <div className="text-slate-500">Type</div>
                <div className="mt-1 font-semibold text-slate-800">{detailTx.transactionType}</div>
              </div>
              <div>
                <div className="text-slate-500">Idempotency Key</div>
                <div className="mt-1 truncate font-mono text-[11px] text-slate-700">{detailTx.idempotencyKey || '—'}</div>
              </div>
            </div>

            {detailTx.failureReason && (
              <ErrorBanner message={`Failure reason: ${detailTx.failureReason}`} />
            )}

            <div>
              <h4 className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-500">
                Linked Double-Entry Journal Lines
              </h4>
              {detailLoading ? (
                <LoadingState label="Loading journal lines..." />
              ) : journalLines.length === 0 ? (
                <p className="rounded-lg border border-dashed border-slate-300 p-4 text-center text-xs text-slate-500">
                  No ledger entries posted (expected for FAILED or REVIEW_REQUIRED transactions).
                </p>
              ) : (
                <div className="overflow-x-auto rounded-lg border border-slate-200">
                  <table className="w-full">
                    <thead>
                      <tr>
                        <th className="cl-th">Ledger Code</th>
                        <th className="cl-th">Account</th>
                        <th className="cl-th text-right">Debit</th>
                        <th className="cl-th text-right">Credit</th>
                        <th className="cl-th text-right">Running Balance</th>
                      </tr>
                    </thead>
                    <tbody>
                      {journalLines.map((e) => (
                        <tr key={e.id}>
                          <td className="cl-td font-mono text-[11px]">{e.ledgerCode}</td>
                          <td className="cl-td font-mono text-xs">{e.accountNumber}</td>
                          <td className="cl-td text-right font-mono text-xs text-rose-700 tabular-nums">
                            {e.debitAmount > 0 ? formatINR(e.debitAmount) : '—'}
                          </td>
                          <td className="cl-td text-right font-mono text-xs text-emerald-700 tabular-nums">
                            {e.creditAmount > 0 ? formatINR(e.creditAmount) : '—'}
                          </td>
                          <td className="cl-td text-right font-mono text-xs font-semibold tabular-nums">
                            {formatINR(e.runningBalance)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </div>
        )}
      </Modal>

      {/* Reverse Modal */}
      <Modal
        open={!!reverseTarget}
        onClose={() => setReverseTarget(null)}
        title="Confirm Compensating Reversal"
      >
        {reverseTarget && (
          <form onSubmit={confirmReverse} className="space-y-4">
            <p className="text-xs leading-relaxed text-slate-600">
              Reversing <strong className="font-mono">{reverseTarget.transactionReference}</strong> ({formatINR(reverseTarget.amount)})
              will <strong>NOT</strong> delete any posted record. Instead, ClearLedger creates a new compensating reversal transaction
              and opposing double-entry journal lines.
            </p>
            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-700">Reversal Reason</label>
              <input
                type="text"
                required
                value={reverseReason}
                onChange={(e) => setReverseReason(e.target.value)}
                className="cl-input"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setReverseTarget(null)} className="cl-btn-secondary">Cancel</button>
              <button type="submit" disabled={reversing} className="cl-btn-primary bg-purple-700 hover:bg-purple-800">
                {reversing ? 'Posting Reversal...' : 'Post Reversal Entries'}
              </button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
};
