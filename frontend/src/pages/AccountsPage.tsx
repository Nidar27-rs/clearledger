import React, { useEffect, useState } from 'react';
import { Plus, Wallet, Lock, Unlock, History } from 'lucide-react';
import { api } from '../lib/api';
import { formatDateTime, formatINR } from '../lib/format';
import { useAuth } from '../context/AuthContext';
import type { Account, AccountStatus, AccountType, Payment } from '../types/api';
import {
  EmptyState,
  ErrorBanner,
  LoadingState,
  Modal,
  PageHeader,
  StatusBadge,
  SuccessBanner,
} from '../components/UiPrimitives';

export const AccountsPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const [showCreate, setShowCreate] = useState(false);
  const [createForm, setCreateForm] = useState({
    accountName: '',
    accountType: 'SAVINGS' as AccountType,
    initialDeposit: '25000',
  });
  const [submitting, setSubmitting] = useState(false);

  const [selectedAccount, setSelectedAccount] = useState<Account | null>(null);
  const [accountTxs, setAccountTxs] = useState<Payment[]>([]);
  const [txLoading, setTxLoading] = useState(false);

  const loadAccounts = async () => {
    setLoading(true);
    setError('');
    try {
      const list = await api.get<Account[]>('/accounts');
      setAccounts(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load accounts');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAccounts();
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    try {
      const created = await api.post<Account>('/accounts', {
        accountName: createForm.accountName,
        accountType: createForm.accountType,
        initialDeposit: Number(createForm.initialDeposit || 0),
      });
      setShowCreate(false);
      setCreateForm({ accountName: '', accountType: 'SAVINGS', initialDeposit: '25000' });
      setSuccess(`Account ${created.accountNumber} created and funded via balanced double-entry journal.`);
      loadAccounts();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Account creation failed');
    } finally {
      setSubmitting(false);
    }
  };

  const openHistory = async (account: Account) => {
    setSelectedAccount(account);
    setTxLoading(true);
    try {
      const txs = await api.get<Payment[]>(`/accounts/${account.id}/transactions`);
      setAccountTxs(txs);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load account transactions');
    } finally {
      setTxLoading(false);
    }
  };

  const toggleStatus = async (account: Account, status: AccountStatus) => {
    setError('');
    try {
      await api.patch<Account>(`/accounts/${account.id}/status`, { status });
      setSuccess(`Account ${account.accountNumber} status changed to ${status}.`);
      loadAccounts();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to update status');
    }
  };

  return (
    <div>
      <PageHeader
        title="Simulated Bank Accounts"
        subtitle="Manage INR customer deposit accounts linked to chart-of-accounts liability ledgers."
        actions={
          <button onClick={() => setShowCreate(true)} className="cl-btn-primary">
            <Plus className="h-4 w-4" />
            Create Account
          </button>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}
      {success && <SuccessBanner message={success} onDismiss={() => setSuccess('')} />}

      {loading ? (
        <LoadingState />
      ) : accounts.length === 0 ? (
        <EmptyState
          title="No bank accounts found"
          description="Create your first simulated INR account to start testing internal transfers and double-entry accounting."
          action={
            <button onClick={() => setShowCreate(true)} className="cl-btn-primary">
              <Plus className="h-4 w-4" /> Create Account
            </button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          {accounts.map((acc) => (
            <div key={acc.id} className="cl-card flex flex-col justify-between p-5 transition hover:border-slate-300">
              <div>
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-center gap-2.5">
                    <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#0B192C] text-teal-300">
                      <Wallet className="h-4 w-4" />
                    </div>
                    <div>
                      <h3 className="text-sm font-semibold text-slate-900">{acc.accountName}</h3>
                      <p className="font-mono text-xs text-slate-500">{acc.accountNumber}</p>
                    </div>
                  </div>
                  <StatusBadge status={acc.status} />
                </div>

                <div className="mt-5 rounded-lg bg-slate-50 p-3.5">
                  <div className="text-[11px] font-medium uppercase tracking-wider text-slate-500">
                    Available Balance ({acc.currency})
                  </div>
                  <div className="mt-1 text-2xl font-bold tracking-tight text-slate-900 tabular-nums">
                    {formatINR(acc.balance)}
                  </div>
                </div>

                <dl className="mt-4 space-y-1.5 text-xs">
                  <div className="flex justify-between">
                    <dt className="text-slate-500">Holder</dt>
                    <dd className="font-medium text-slate-800">{acc.customerName}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-500">Account Type</dt>
                    <dd className="font-medium text-slate-800">{acc.accountType}</dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-500">Ledger Code</dt>
                    <dd className="font-mono text-[11px] text-teal-700">{acc.ledgerCode}</dd>
                  </div>
                </dl>
              </div>

              <div className="mt-5 flex items-center gap-2 border-t border-slate-100 pt-3.5">
                <button onClick={() => openHistory(acc)} className="cl-btn-secondary flex-1 py-1.5 text-xs">
                  <History className="h-3.5 w-3.5" />
                  History
                </button>
                {isAdmin && acc.status === 'ACTIVE' && (
                  <button onClick={() => toggleStatus(acc, 'FROZEN')} className="cl-btn-secondary py-1.5 text-xs text-amber-700 hover:bg-amber-50">
                    <Lock className="h-3.5 w-3.5" />
                    Freeze
                  </button>
                )}
                {isAdmin && acc.status === 'FROZEN' && (
                  <button onClick={() => toggleStatus(acc, 'ACTIVE')} className="cl-btn-secondary py-1.5 text-xs text-emerald-700 hover:bg-emerald-50">
                    <Unlock className="h-3.5 w-3.5" />
                    Activate
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Create Modal */}
      <Modal open={showCreate} onClose={() => setShowCreate(false)} title="Create Simulated INR Account">
        <form onSubmit={handleCreate} className="space-y-4">
          <div>
            <label className="mb-1.5 block text-xs font-medium text-slate-700">Account Name</label>
            <input
              type="text"
              required
              value={createForm.accountName}
              onChange={(e) => setCreateForm({ ...createForm, accountName: e.target.value })}
              placeholder="e.g. Operating Reserve Account"
              className="cl-input"
            />
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-medium text-slate-700">Account Type</label>
            <select
              value={createForm.accountType}
              onChange={(e) => setCreateForm({ ...createForm, accountType: e.target.value as AccountType })}
              className="cl-input"
            >
              <option value="SAVINGS">Savings Account</option>
              <option value="CURRENT">Current Account</option>
              <option value="CORPORATE">Corporate Account</option>
            </select>
          </div>
          <div>
            <label className="mb-1.5 block text-xs font-medium text-slate-700">
              Opening Simulated Deposit (INR)
            </label>
            <input
              type="number"
              min="0"
              step="0.01"
              value={createForm.initialDeposit}
              onChange={(e) => setCreateForm({ ...createForm, initialDeposit: e.target.value })}
              className="cl-input font-mono tabular-nums"
            />
            <p className="mt-1 text-[11px] text-slate-500">
              Opening deposits post Debit <code>1010-CASH-VAULT</code> / Credit Customer Liability automatically.
            </p>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setShowCreate(false)} className="cl-btn-secondary">Cancel</button>
            <button type="submit" disabled={submitting} className="cl-btn-primary">
              {submitting ? 'Creating...' : 'Create Account'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Account History Modal */}
      <Modal
        open={!!selectedAccount}
        onClose={() => setSelectedAccount(null)}
        title={selectedAccount ? `Transaction History — ${selectedAccount.accountNumber}` : ''}
        maxWidth="max-w-3xl"
      >
        {txLoading ? (
          <LoadingState label="Loading account transactions..." />
        ) : accountTxs.length === 0 ? (
          <EmptyState title="No transactions yet" description="This account has not sent or received any internal transfers." />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead>
                <tr>
                  <th className="cl-th">Reference</th>
                  <th className="cl-th">Direction</th>
                  <th className="cl-th">Counterparty</th>
                  <th className="cl-th text-right">Amount</th>
                  <th className="cl-th">Status</th>
                  <th className="cl-th">Date</th>
                </tr>
              </thead>
              <tbody>
                {accountTxs.map((tx) => {
                  const isDebit = tx.sourceAccountId === selectedAccount?.id;
                  return (
                    <tr key={tx.id}>
                      <td className="cl-td font-mono text-xs">{tx.transactionReference}</td>
                      <td className="cl-td">
                        <span className={`text-xs font-semibold ${isDebit ? 'text-rose-600' : 'text-emerald-600'}`}>
                          {isDebit ? 'DEBIT' : 'CREDIT'}
                        </span>
                      </td>
                      <td className="cl-td text-xs">{isDebit ? tx.destinationAccountName : tx.sourceAccountName}</td>
                      <td className="cl-td text-right font-mono text-xs font-semibold tabular-nums">
                        {isDebit ? '-' : '+'}{formatINR(tx.amount)}
                      </td>
                      <td className="cl-td"><StatusBadge status={tx.status} /></td>
                      <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(tx.createdAt)}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Modal>
    </div>
  );
};
