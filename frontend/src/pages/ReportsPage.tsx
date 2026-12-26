import React, { useEffect, useState } from 'react';
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
  Legend,
} from 'recharts';
import { Download, RefreshCw } from 'lucide-react';
import { api } from '../lib/api';
import { downloadCsv, formatINR } from '../lib/format';
import type { Account, AnalyticsOverview } from '../types/api';
import { ErrorBanner, LoadingState, PageHeader } from '../components/UiPrimitives';

export const ReportsPage: React.FC = () => {
  const [data, setData] = useState<AnalyticsOverview | null>(null);
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [granularity, setGranularity] = useState<'DAY' | 'WEEK' | 'MONTH'>('DAY');
  const [accountFilter, setAccountFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const qs = new URLSearchParams();
      if (accountFilter) qs.set('accountId', accountFilter);
      if (statusFilter) qs.set('status', statusFilter);
      if (fromDate) qs.set('from', `${fromDate}T00:00:00Z`);
      if (toDate) qs.set('to', `${toDate}T23:59:59Z`);
      const query = qs.toString() ? `?${qs.toString()}` : '';
      const [overview, accts] = await Promise.all([
        api.get<AnalyticsOverview>(`/analytics/overview${query}`),
        api.get<Account[]>('/accounts'),
      ]);
      setData(overview);
      setAccounts(accts);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load reports');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [accountFilter, statusFilter, fromDate, toDate]);

  const series = data
    ? granularity === 'WEEK'
      ? data.weeklyVolume
      : granularity === 'MONTH'
      ? data.monthlyVolume
      : data.dailyVolume
    : [];

  const handleExport = () => {
    if (!data) return;
    downloadCsv(
      'clearledger-account-summaries.csv',
      ['Account Number', 'Account Name', 'Balance (INR)', 'Total Inflow', 'Total Outflow', 'Transactions'],
      data.accountSummaries.map((a) => [a.accountNumber, a.accountName, a.balance, a.totalInflow, a.totalOutflow, a.transactionCount])
    );
  };

  return (
    <div>
      <PageHeader
        title="Reports & Analytics"
        subtitle="Filterable payment trends, success vs. failure ratios, account summaries, and event throughput."
        actions={
          <>
            <button onClick={handleExport} disabled={!data} className="cl-btn-secondary">
              <Download className="h-4 w-4" /> Export CSV
            </button>
            <button onClick={load} className="cl-btn-secondary">
              <RefreshCw className="h-4 w-4" /> Refresh
            </button>
          </>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

      {/* Filter Controls */}
      <div className="cl-card mb-6 grid grid-cols-1 gap-3 p-4 sm:grid-cols-2 xl:grid-cols-5">
        <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="cl-input" />
        <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="cl-input" />
        <select value={accountFilter} onChange={(e) => setAccountFilter(e.target.value)} className="cl-input">
          <option value="">All Accounts</option>
          {accounts.map((a) => (
            <option key={a.id} value={a.id}>{a.accountName}</option>
          ))}
        </select>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="cl-input">
          <option value="">All Statuses</option>
          <option value="POSTED">POSTED</option>
          <option value="FAILED">FAILED</option>
          <option value="REVERSED">REVERSED</option>
          <option value="REVIEW_REQUIRED">REVIEW_REQUIRED</option>
        </select>
        <div className="inline-flex rounded-lg bg-slate-100 p-1">
          {(['DAY', 'WEEK', 'MONTH'] as const).map((g) => (
            <button
              key={g}
              onClick={() => setGranularity(g)}
              className={`flex-1 rounded-md px-2 py-1 text-xs font-semibold ${granularity === g ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600'}`}
            >
              {g === 'DAY' ? 'Daily' : g === 'WEEK' ? 'Weekly' : 'Monthly'}
            </button>
          ))}
        </div>
      </div>

      {loading || !data ? (
        <LoadingState label="Generating analytics..." />
      ) : (
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-6 xl:grid-cols-2">
            {/* Volume Trend */}
            <div className="cl-card p-5">
              <h2 className="text-sm font-semibold text-slate-900">Settlement Volume ({granularity})</h2>
              <p className="mb-4 text-xs text-slate-500">Aggregated posted and reversed INR payment value</p>
              <div className="h-72 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={series}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                    <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#64748B' }} />
                    <YAxis tick={{ fontSize: 11, fill: '#64748B' }} tickFormatter={(v) => `₹${v >= 1000 ? `${(v / 1000).toFixed(0)}k` : v}`} />
                    <Tooltip formatter={(val: number) => [formatINR(val), 'Volume']} contentStyle={{ borderRadius: 10, fontSize: 12 }} />
                    <Bar dataKey="volume" fill="#0B192C" radius={[6, 6, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            {/* Success vs Failed */}
            <div className="cl-card p-5">
              <h2 className="text-sm font-semibold text-slate-900">Successful vs. Failed Transactions</h2>
              <p className="mb-4 text-xs text-slate-500">Outcome comparison across selected time window</p>
              <div className="h-72 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={series}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                    <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#64748B' }} />
                    <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748B' }} />
                    <Tooltip contentStyle={{ borderRadius: 10, fontSize: 12 }} />
                    <Legend wrapperStyle={{ fontSize: 12 }} />
                    <Bar dataKey="successfulCount" name="Successful" fill="#0D9488" radius={[4, 4, 0, 0]} />
                    <Bar dataKey="failedCount" name="Failed" fill="#DC2626" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          </div>

          {/* Account Summary Table */}
          <div className="cl-card overflow-hidden">
            <div className="border-b border-slate-200 px-5 py-4">
              <h2 className="text-sm font-semibold text-slate-900">Account-Level Transaction Summary</h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full">
                <thead>
                  <tr>
                    <th className="cl-th">Account</th>
                    <th className="cl-th text-right">Current Balance</th>
                    <th className="cl-th text-right">Total Inflow</th>
                    <th className="cl-th text-right">Total Outflow</th>
                    <th className="cl-th text-right">Transactions</th>
                  </tr>
                </thead>
                <tbody>
                  {data.accountSummaries.map((a) => (
                    <tr key={a.accountId}>
                      <td className="cl-td">
                        <div className="text-xs font-semibold text-slate-900">{a.accountName}</div>
                        <div className="font-mono text-[11px] text-slate-500">{a.accountNumber}</div>
                      </td>
                      <td className="cl-td text-right font-mono text-xs font-semibold tabular-nums">{formatINR(a.balance)}</td>
                      <td className="cl-td text-right font-mono text-xs text-emerald-700 tabular-nums">{formatINR(a.totalInflow)}</td>
                      <td className="cl-td text-right font-mono text-xs text-rose-700 tabular-nums">{formatINR(a.totalOutflow)}</td>
                      <td className="cl-td text-right text-xs font-semibold tabular-nums">{a.transactionCount}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
