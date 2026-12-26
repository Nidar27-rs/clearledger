import React, { useEffect, useState } from 'react';
import { SendHorizontal, KeyRound, Copy, RefreshCw, ShieldCheck, Repeat } from 'lucide-react';
import { api, ApiError } from '../lib/api';
import { formatDateTime, formatINR, generateIdempotencyKey } from '../lib/format';
import type { Account, Payment } from '../types/api';
import { ErrorBanner, LoadingState, PageHeader, StatusBadge, SuccessBanner } from '../components/UiPrimitives';

export const PaymentsPage: React.FC = () => {
  const [myAccounts, setMyAccounts] = useState<Account[]>([]);
  const [directory, setDirectory] = useState<Account[]>([]);
  const [loading, setLoading] = useState(true);

  const [sourceId, setSourceId] = useState('');
  const [destId, setDestId] = useState('');
  const [amount, setAmount] = useState('1500.00');
  const [description, setDescription] = useState('Vendor settlement payment');
  const [idempotencyKey, setIdempotencyKey] = useState(generateIdempotencyKey());
  const [submitting, setSubmitting] = useState(false);

  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [receipt, setReceipt] = useState<Payment | null>(null);

  const loadData = async () => {
    setLoading(true);
    try {
      const [mine, dir] = await Promise.all([
        api.get<Account[]>('/accounts'),
        api.get<Account[]>('/accounts/directory'),
      ]);
      setMyAccounts(mine);
      setDirectory(dir);
      if (mine.length > 0 && !sourceId) setSourceId(String(mine[0].id));
      if (dir.length > 1 && !destId) {
        const other = dir.find((a) => a.id !== mine[0]?.id);
        if (other) setDestId(String(other.id));
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load accounts');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleTransfer = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    setSuccess('');
    try {
      const payment = await api.post<Payment>(
        '/payments',
        {
          sourceAccountId: Number(sourceId),
          destinationAccountId: Number(destId),
          amount: Number(amount),
          description,
        },
        { 'Idempotency-Key': idempotencyKey }
      );
      setReceipt(payment);
      if (payment.idempotentReplay) {
        setSuccess(
          `Idempotent replay detected! Original transaction ${payment.transactionReference} was returned without double-charging.`
        );
      } else if (payment.status === 'REVIEW_REQUIRED') {
        setSuccess(`Transfer ${payment.transactionReference} exceeds the automated threshold and was queued for REVIEW_REQUIRED.`);
      } else {
        setSuccess(`Payment ${payment.transactionReference} posted atomically with balanced double-entry journal lines.`);
      }
      // Refresh balances immediately
      const refreshed = await api.get<Account[]>('/accounts');
      setMyAccounts(refreshed);
    } catch (err) {
      if (err instanceof ApiError) {
        setError(`[${err.code}] ${err.message}`);
      } else {
        setError(err instanceof Error ? err.message : 'Payment failed');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const selectedSource = myAccounts.find((a) => String(a.id) === sourceId);

  if (loading) return <LoadingState label="Preparing payment engine..." />;

  return (
    <div>
      <PageHeader
        title="Payment Processing Engine"
        subtitle="Initiate ACID internal INR transfers with DB-enforced idempotency, pessimistic locking, and double-entry posting."
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}
      {success && <SuccessBanner message={success} onDismiss={() => setSuccess('')} />}

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-5">
        {/* Form */}
        <form onSubmit={handleTransfer} className="cl-card space-y-5 p-6 xl:col-span-3">
          <div className="flex items-center justify-between border-b border-slate-100 pb-4">
            <div>
              <h2 className="text-sm font-semibold text-slate-900">Internal Account-to-Account Transfer</h2>
              <p className="text-xs text-slate-500">Transfers above ₹5,00,000.00 automatically enter REVIEW_REQUIRED.</p>
            </div>
            <span className="rounded-md bg-teal-50 px-2.5 py-1 text-[11px] font-semibold text-teal-700">INR</span>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-700">Source Account (Debit Liability)</label>
              <select required value={sourceId} onChange={(e) => setSourceId(e.target.value)} className="cl-input">
                <option value="">Select source...</option>
                {myAccounts.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.accountName} ({a.accountNumber}) — {formatINR(a.balance)}
                  </option>
                ))}
              </select>
              {selectedSource && (
                <p className="mt-1 text-[11px] text-slate-500 tabular-nums">
                  Available: <strong className="text-slate-800">{formatINR(selectedSource.balance)}</strong> • Status: {selectedSource.status}
                </p>
              )}
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-700">Destination Account (Credit Liability)</label>
              <select required value={destId} onChange={(e) => setDestId(e.target.value)} className="cl-input">
                <option value="">Select recipient...</option>
                {directory.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.accountName} — {a.customerName} ({a.accountNumber})
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-700">Amount (INR)</label>
              <input
                type="number"
                required
                min="0.01"
                step="0.01"
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
                className="cl-input font-mono text-base font-semibold tabular-nums"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-700">Payment Description</label>
              <input
                type="text"
                maxLength={255}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Invoice reference or note"
                className="cl-input"
              />
            </div>
          </div>

          {/* Idempotency Key Section */}
          <div className="rounded-lg border border-slate-200 bg-slate-50 p-4">
            <div className="mb-2 flex items-center justify-between">
              <label className="flex items-center gap-1.5 text-xs font-semibold text-slate-800">
                <KeyRound className="h-3.5 w-3.5 text-teal-600" />
                Idempotency-Key Header
              </label>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => navigator.clipboard?.writeText(idempotencyKey)}
                  className="text-[11px] font-medium text-slate-600 hover:text-slate-900"
                >
                  <Copy className="mr-1 inline h-3 w-3" />Copy
                </button>
                <button
                  type="button"
                  onClick={() => setIdempotencyKey(generateIdempotencyKey())}
                  className="text-[11px] font-semibold text-blue-700 hover:text-blue-800"
                >
                  <RefreshCw className="mr-1 inline h-3 w-3" />New Key
                </button>
              </div>
            </div>
            <input
              type="text"
              value={idempotencyKey}
              onChange={(e) => setIdempotencyKey(e.target.value)}
              className="cl-input font-mono text-xs"
            />
            <p className="mt-1.5 text-[11px] text-slate-500">
              Tip: Submit a payment once, then click <strong>Submit Payment</strong> again with the <em>same</em> key to verify idempotent duplicate prevention.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3 pt-1">
            <button type="submit" disabled={submitting} className="cl-btn-accent px-6 py-2.5">
              <SendHorizontal className="h-4 w-4" />
              {submitting ? 'Processing ACID Transfer...' : 'Submit Payment'}
            </button>
            {receipt && (
              <button
                type="button"
                onClick={handleTransfer}
                disabled={submitting}
                className="cl-btn-secondary py-2.5 text-xs"
              >
                <Repeat className="h-3.5 w-3.5" />
                Test Replay Same Key
              </button>
            )}
          </div>
        </form>

        {/* Live Receipt & Guarantees */}
        <div className="space-y-4 xl:col-span-2">
          <div className="cl-card p-5">
            <h3 className="flex items-center gap-2 text-sm font-semibold text-slate-900">
              <ShieldCheck className="h-4 w-4 text-teal-600" />
              Transaction Receipt
            </h3>
            {!receipt ? (
              <p className="mt-4 rounded-lg bg-slate-50 p-6 text-center text-xs text-slate-500">
                Submit a transfer to inspect the immutable transaction reference, double-entry posting summary, and idempotency replay flag.
              </p>
            ) : (
              <div className="mt-4 space-y-3 text-xs">
                <div className="flex items-center justify-between rounded-lg bg-slate-50 p-3">
                  <div>
                    <div className="text-[11px] text-slate-500">Transaction Reference</div>
                    <div className="font-mono text-sm font-bold text-slate-900">{receipt.transactionReference}</div>
                  </div>
                  <StatusBadge status={receipt.status} />
                </div>

                {receipt.idempotentReplay && (
                  <div className="rounded-lg border border-blue-200 bg-blue-50 px-3 py-2 text-xs font-medium text-blue-800">
                    X-Idempotent-Replay: true — No second debit was applied.
                  </div>
                )}

                <dl className="space-y-2 border-t border-slate-100 pt-3">
                  <div className="flex justify-between">
                    <dt className="text-slate-500">Amount</dt>
                    <dd className="font-mono font-bold text-slate-900 tabular-nums">{formatINR(receipt.amount)}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-500">From (DEBIT)</dt>
                    <dd className="font-mono text-slate-800">{receipt.sourceAccountNumber}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-500">To (CREDIT)</dt>
                    <dd className="font-mono text-slate-800">{receipt.destinationAccountNumber}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-500">Idempotency Key</dt>
                    <dd className="max-w-[190px] truncate font-mono text-[11px] text-slate-600">{receipt.idempotencyKey || '—'}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-500">Posted At</dt>
                    <dd className="text-slate-700">{formatDateTime(receipt.postedAt || receipt.createdAt)}</dd>
                  </div>
                </dl>

                {receipt.status === 'POSTED' && (
                  <div className="rounded-lg border border-teal-200 bg-teal-50/70 p-3 text-[11px] text-teal-900">
                    <div className="font-semibold">Balanced Double-Entry Posted:</div>
                    <div className="mt-1 font-mono">DR 2000-{receipt.sourceAccountNumber} : {formatINR(receipt.amount)}</div>
                    <div className="font-mono">CR 2000-{receipt.destinationAccountNumber} : {formatINR(receipt.amount)}</div>
                  </div>
                )}
              </div>
            )}
          </div>

          <div className="cl-card bg-[#0B192C] p-5 text-white">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-teal-300">Engine Safeguards</h3>
            <ul className="mt-3 space-y-2 text-xs text-slate-300">
              <li>• BigDecimal scale-4 arithmetic (zero floating-point drift)</li>
              <li>• Ordered pessimistic write locks (no AB-BA deadlocks)</li>
              <li>• DB-unique idempotency key + SHA-256 payload check</li>
              <li>• Atomic transactional outbox event creation</li>
            </ul>
          </div>
        </div>
      </div>
    </div>
  );
};
