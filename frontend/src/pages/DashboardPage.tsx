import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
  PieChart,
  Pie,
  Cell,
} from 'recharts';
import {
  IndianRupee,
  ArrowLeftRight,
  CheckCircle2,
  XCircle,
  Clock,
  RotateCcw,
  Scale,
  RefreshCw,
  SendHorizontal,
  BookOpenCheck,
} from 'lucide-react';
import { api } from '../lib/api';
import { formatDateTime, formatINR } from '../lib/format';
import type { AnalyticsOverview } from '../types/api';
import { ErrorBanner, LoadingState, PageHeader, StatCard, StatusBadge } from '../components/UiPrimitives';

const STATUS_COLORS: Record<string, string> = {
  POSTED: '#059669',
  FAILED: '#DC2626',
  REVERSED: '#7C3AED',
  REVIEW_REQUIRED: '#D97706',
  INITIATED: '#2563EB',
  PROCESSING: '#0D9488',
};

export const DashboardPage: React.FC = () => {
  const [data, setData] = useState<AnalyticsOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const overview = await api.get<AnalyticsOverview>('/analytics/overview');
      setData(overview);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load dashboard overview');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, []);

  if (loading && !data) return <LoadingState label="Loading banking telemetry..." />;

  const pieData = data
    ? Object.entries(data.statusDistribution)
        .filter(([, count]) => count > 0)
        .map(([name, value]) => ({ name, value }))
    : [];

  return (
    <div>
      <PageHeader
        title="Executive Banking Dashboard"
        subtitle="Real-time payment volume, double-entry ledger balance, and reconciliation health."
        actions={
          <>
            <button onClick={load} className="cl-btn-secondary">
              <RefreshCw className="h-4 w-4" />
              Refresh
            </button>
            <Link to="/payments" className="cl-btn-accent">
              <SendHorizontal className="h-4 w-4" />
              Initiate Payment
            </Link>
          </>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

      {data && (
        <>
          {/* Integrity Banner */}
          <div className="mb-6 flex flex-col gap-3 rounded-xl bg-gradient-to-r from-[#0B192C] to-[#143055] p-5 text-white shadow-card sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-teal-400/20 text-teal-300">
                <BookOpenCheck className="h-5 w-5" />
              </div>
              <div>
                <div className="flex items-center gap-2">
                  <span className="text-sm font-semibold">Double-Entry Ledger Invariant</span>
                  <span className={`rounded px-2 py-0.5 text-[10px] font-bold uppercase ${data.ledgerBalanced ? 'bg-emerald-500/25 text-emerald-200' : 'bg-rose-500/25 text-rose-200'}`}>
                    {data.ledgerBalanced ? 'BALANCED' : 'IMBALANCE DETECTED'}
                  </span>
                </div>
                <p className="mt-1 text-xs text-slate-300 tabular-nums">
                  Total Debits: <span className="font-mono font-semibold text-white">{formatINR(data.totalDebits)}</span>
                  <span className="mx-2 text-slate-500">=</span>
                  Total Credits: <span className="font-mono font-semibold text-white">{formatINR(data.totalCredits)}</span>
                </p>
              </div>
            </div>
            <div className="flex items-center gap-3 text-xs">
              <div className="rounded-lg bg-white/10 px-3 py-2">
                <div className="text-slate-300">Reconciliation</div>
                <div className="mt-0.5 font-semibold text-teal-300">{data.reconciliationStatus}</div>
              </div>
              <div className="rounded-lg bg-white/10 px-3 py-2">
                <div className="text-slate-300">Event Pipeline</div>
                <div className="mt-0.5 font-semibold text-white">
                  {data.eventSummary.processedEvents}/{data.eventSummary.totalEvents} Processed
                </div>
              </div>
            </div>
          </div>

          {/* Primary KPIs */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <StatCard
              label="Total Payment Volume"
              value={formatINR(data.totalPaymentVolume)}
              hint={`${data.totalAccounts} active account(s) • ${formatINR(data.totalBalanceAcrossAccounts)} held`}
              icon={<IndianRupee className="h-5 w-5" />}
              tone="navy"
            />
            <StatCard
              label="Total Transactions"
              value={data.totalTransactions}
              hint={`${data.successfulTransactions} posted • ${data.reversedTransactions} reversed`}
              icon={<ArrowLeftRight className="h-5 w-5" />}
              tone="blue"
            />
            <StatCard
              label="Successful Payments"
              value={data.successfulTransactions}
              hint={data.totalTransactions > 0 ? `${Math.round((data.successfulTransactions / data.totalTransactions) * 100)}% posting rate` : 'No transactions yet'}
              icon={<CheckCircle2 className="h-5 w-5" />}
              tone="emerald"
            />
            <StatCard
              label="Reconciliation Status"
              value={data.reconciliationStatus}
              hint={data.lastReconciliationAt ? `Checked ${formatDateTime(data.lastReconciliationAt)}` : 'Not run yet'}
              icon={<Scale className="h-5 w-5" />}
              tone={data.reconciliationStatus === 'FAILED' ? 'rose' : data.reconciliationStatus === 'WARNING' ? 'amber' : 'teal'}
            />
          </div>

          {/* Secondary Status Strip */}
          <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-3">
            <StatCard
              label="Failed Transactions"
              value={data.failedTransactions}
              hint="Rejected before ledger posting"
              icon={<XCircle className="h-5 w-5" />}
              tone="rose"
            />
            <StatCard
              label="Pending / Review Required"
              value={data.pendingTransactions}
              hint={`${data.reviewRequiredTransactions} flagged above threshold`}
              icon={<Clock className="h-5 w-5" />}
              tone="amber"
            />
            <StatCard
              label="Reversed Transactions"
              value={data.reversedTransactions}
              hint="Compensating entries preserved"
              icon={<RotateCcw className="h-5 w-5" />}
              tone="navy"
            />
          </div>

          {/* Charts Row */}
          <div className="mt-6 grid grid-cols-1 gap-6 xl:grid-cols-3">
            <div className="cl-card p-5 xl:col-span-2">
              <div className="mb-4 flex items-center justify-between">
                <div>
                  <h2 className="text-sm font-semibold text-slate-900">Daily Transaction Volume (INR)</h2>
                  <p className="text-xs text-slate-500">Last 7 days of posted & reversed internal settlement value</p>
                </div>
                <Link to="/reports" className="text-xs font-semibold text-blue-700 hover:underline">
                  Full analytics →
                </Link>
              </div>
              <div className="h-72 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={data.dailyVolume} margin={{ top: 10, right: 12, left: 4, bottom: 0 }}>
                    <defs>
                      <linearGradient id="clVolGrad" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="5%" stopColor="#0D9488" stopOpacity={0.28} />
                        <stop offset="95%" stopColor="#0D9488" stopOpacity={0.02} />
                      </linearGradient>
                    </defs>
                    <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
                    <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#64748B' }} />
                    <YAxis
                      tick={{ fontSize: 11, fill: '#64748B' }}
                      tickFormatter={(v) => `₹${v >= 1000 ? `${(v / 1000).toFixed(0)}k` : v}`}
                    />
                    <Tooltip
                      formatter={(val: number) => [formatINR(val), 'Volume']}
                      contentStyle={{ borderRadius: 10, borderColor: '#E2E8F0', fontSize: 12 }}
                    />
                    <Area
                      type="monotone"
                      dataKey="volume"
                      stroke="#0D9488"
                      strokeWidth={2.5}
                      fillOpacity={1}
                      fill="url(#clVolGrad)"
                    />
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="cl-card p-5">
              <h2 className="text-sm font-semibold text-slate-900">Payment Status Distribution</h2>
              <p className="text-xs text-slate-500">Breakdown across transaction lifecycle states</p>
              <div className="mt-2 h-56 w-full">
                {pieData.length === 0 ? (
                  <div className="flex h-full items-center justify-center text-xs text-slate-400">No transaction data</div>
                ) : (
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={pieData}
                        dataKey="value"
                        nameKey="name"
                        innerRadius={52}
                        outerRadius={80}
                        paddingAngle={3}
                      >
                        {pieData.map((entry) => (
                          <Cell key={entry.name} fill={STATUS_COLORS[entry.name] || '#64748B'} />
                        ))}
                      </Pie>
                      <Tooltip contentStyle={{ borderRadius: 10, borderColor: '#E2E8F0', fontSize: 12 }} />
                    </PieChart>
                  </ResponsiveContainer>
                )}
              </div>
              <div className="mt-2 grid grid-cols-2 gap-2">
                {pieData.map((entry) => (
                  <div key={entry.name} className="flex items-center justify-between rounded-md bg-slate-50 px-2.5 py-1.5 text-xs">
                    <span className="flex items-center gap-1.5 truncate text-slate-600">
                      <span className="h-2 w-2 shrink-0 rounded-full" style={{ background: STATUS_COLORS[entry.name] || '#64748B' }} />
                      {entry.name.replace(/_/g, ' ')}
                    </span>
                    <span className="font-semibold text-slate-900 tabular-nums">{entry.value}</span>
                  </div>
                ))}
              </div>
            </div>
          </div>

          {/* Account Balance Overview + Recent Activity */}
          <div className="mt-6 grid grid-cols-1 gap-6 xl:grid-cols-3">
            <div className="cl-card overflow-hidden">
              <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
                <h2 className="text-sm font-semibold text-slate-900">Account Balance Overview</h2>
                <Link to="/accounts" className="text-xs font-semibold text-blue-700 hover:underline">Manage →</Link>
              </div>
              <div className="divide-y divide-slate-100">
                {data.accountSummaries.slice(0, 6).map((a) => (
                  <div key={a.accountId} className="flex items-center justify-between px-5 py-3.5 hover:bg-slate-50/70">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-slate-900">{a.accountName}</p>
                      <p className="font-mono text-[11px] text-slate-500">{a.accountNumber}</p>
                    </div>
                    <div className="text-right">
                      <p className="text-sm font-semibold text-slate-900 tabular-nums">{formatINR(a.balance)}</p>
                      <p className="text-[11px] text-slate-500">{a.transactionCount} txns</p>
                    </div>
                  </div>
                ))}
                {data.accountSummaries.length === 0 && (
                  <p className="px-5 py-8 text-center text-xs text-slate-400">No accounts created yet.</p>
                )}
              </div>
            </div>

            <div className="cl-card overflow-hidden xl:col-span-2">
              <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
                <h2 className="text-sm font-semibold text-slate-900">Recent Payment Activity</h2>
                <Link to="/transactions" className="text-xs font-semibold text-blue-700 hover:underline">View all →</Link>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full">
                  <thead>
                    <tr>
                      <th className="cl-th">Reference</th>
                      <th className="cl-th">Route</th>
                      <th className="cl-th text-right">Amount</th>
                      <th className="cl-th">Status</th>
                      <th className="cl-th">Timestamp</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.recentPayments.map((p) => (
                      <tr key={p.id} className="hover:bg-slate-50/70">
                        <td className="cl-td font-mono text-xs font-medium text-slate-900">{p.transactionReference}</td>
                        <td className="cl-td text-xs">
                          <span className="font-medium text-slate-800">{p.sourceAccountName}</span>
                          <span className="mx-1.5 text-slate-400">→</span>
                          <span className="font-medium text-slate-800">{p.destinationAccountName}</span>
                        </td>
                        <td className="cl-td text-right font-mono text-xs font-semibold text-slate-900 tabular-nums">
                          {formatINR(p.amount)}
                        </td>
                        <td className="cl-td"><StatusBadge status={p.status} /></td>
                        <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(p.createdAt)}</td>
                      </tr>
                    ))}
                    {data.recentPayments.length === 0 && (
                      <tr>
                        <td colSpan={5} className="px-4 py-10 text-center text-xs text-slate-400">
                          No payment activity recorded yet.
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </>
      )}
    </div>
  );
};
