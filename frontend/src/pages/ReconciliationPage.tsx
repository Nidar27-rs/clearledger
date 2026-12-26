import React, { useEffect, useState } from 'react';
import { Scale, Play, RefreshCw } from 'lucide-react';
import { api } from '../lib/api';
import { formatDateTime, formatINR } from '../lib/format';
import { useAuth } from '../context/AuthContext';
import type { ReconciliationReport } from '../types/api';
import {
  AdminRequiredCard,
  ErrorBanner,
  LoadingState,
  PageHeader,
  StatCard,
  StatusBadge,
  SuccessBanner,
} from '../components/UiPrimitives';

export const ReconciliationPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const [reports, setReports] = useState<ReconciliationReport[]>([]);
  const [selected, setSelected] = useState<ReconciliationReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [running, setRunning] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const load = async () => {
    if (!isAdmin) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const list = await api.get<ReconciliationReport[]>('/reconciliation/reports');
      setReports(list);
      if (list.length > 0) setSelected((prev) => prev ? list.find((r) => r.id === prev.id) || list[0] : list[0]);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load reconciliation reports');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [isAdmin]);

  const handleRun = async () => {
    setRunning(true);
    setError('');
    setSuccess('');
    try {
      const report = await api.post<ReconciliationReport>('/reconciliation/run');
      setReports((prev) => [report, ...prev]);
      setSelected(report);
      setSuccess(`Reconciliation ${report.reportReference} completed with status ${report.status}.`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to execute reconciliation');
    } finally {
      setRunning(false);
    }
  };

  if (!isAdmin) {
    return (
      <div>
        <PageHeader title="Automated Reconciliation" subtitle="Verify account balances against immutable double-entry journal postings." />
        <AdminRequiredCard title="Automated Reconciliation" />
      </div>
    );
  }

  return (
    <div>
      <PageHeader
        title="Automated Reconciliation"
        subtitle="Independently recalculates account balances from posted journal entries. Never silently mutates financial records."
        actions={
          <>
            <button onClick={load} className="cl-btn-secondary">
              <RefreshCw className="h-4 w-4" /> Refresh
            </button>
            <button onClick={handleRun} disabled={running} className="cl-btn-accent">
              <Play className="h-4 w-4" />
              {running ? 'Running Engine...' : 'Run Reconciliation'}
            </button>
          </>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}
      {success && <SuccessBanner message={success} onDismiss={() => setSuccess('')} />}

      {loading ? (
        <LoadingState />
      ) : (
        <>
          {selected && (
            <>
              <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
                <StatCard
                  label="Latest Status"
                  value={selected.status}
                  hint={selected.reportReference}
                  icon={<Scale className="h-5 w-5" />}
                  tone={selected.status === 'PASS' ? 'emerald' : selected.status === 'WARNING' ? 'amber' : 'rose'}
                />
                <StatCard
                  label="Accounts Verified"
                  value={selected.accountsChecked}
                  hint={`${selected.discrepancyCount} balance discrepancy(s)`}
                  icon={<Scale className="h-5 w-5" />}
                  tone="blue"
                />
                <StatCard
                  label="Missing / Duplicate"
                  value={`${selected.missingEntryCount} / ${selected.duplicateReferenceCount}`}
                  hint="Missing entries / duplicate refs"
                  icon={<Scale className="h-5 w-5" />}
                  tone={selected.missingEntryCount + selected.duplicateReferenceCount > 0 ? 'rose' : 'teal'}
                />
                <StatCard
                  label="Net Ledger Imbalance"
                  value={formatINR(selected.netLedgerImbalance)}
                  hint={`DR ${formatINR(selected.totalDebits)}`}
                  icon={<Scale className="h-5 w-5" />}
                  tone={selected.netLedgerImbalance === 0 ? 'emerald' : 'rose'}
                />
              </div>

              <div className="cl-card mb-6 overflow-hidden">
                <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 px-5 py-4">
                  <div>
                    <h2 className="text-sm font-semibold text-slate-900">
                      Account-by-Account Verification — <span className="font-mono">{selected.reportReference}</span>
                    </h2>
                    <p className="text-xs text-slate-500">{selected.summary}</p>
                  </div>
                  <StatusBadge status={selected.status} />
                </div>
                <div className="overflow-x-auto">
                  <table className="w-full">
                    <thead>
                      <tr>
                        <th className="cl-th">Account</th>
                        <th className="cl-th text-right">Stored Balance</th>
                        <th className="cl-th text-right">Ledger Calculated</th>
                        <th className="cl-th text-right">Difference</th>
                        <th className="cl-th">Match Status</th>
                      </tr>
                    </thead>
                    <tbody>
                      {selected.accountDetails.map((d) => (
                        <tr key={d.accountId}>
                          <td className="cl-td">
                            <div className="text-xs font-semibold text-slate-900">{d.accountName}</div>
                            <div className="font-mono text-[11px] text-slate-500">{d.accountNumber}</div>
                          </td>
                          <td className="cl-td text-right font-mono text-xs tabular-nums">{formatINR(d.storedBalance)}</td>
                          <td className="cl-td text-right font-mono text-xs tabular-nums">{formatINR(d.ledgerCalculatedBalance)}</td>
                          <td className={`cl-td text-right font-mono text-xs font-bold tabular-nums ${d.difference !== 0 ? 'text-rose-600' : 'text-emerald-700'}`}>
                            {formatINR(d.difference)}
                          </td>
                          <td className="cl-td"><StatusBadge status={d.status} /></td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}

          {/* Reconciliation History */}
          <div className="cl-card overflow-hidden">
            <div className="border-b border-slate-200 px-5 py-4">
              <h2 className="text-sm font-semibold text-slate-900">Reconciliation Run History</h2>
            </div>
            <div className="overflow-x-auto">
              <table className="w-full">
                <thead>
                  <tr>
                    <th className="cl-th">Report Ref</th>
                    <th className="cl-th">Status</th>
                    <th className="cl-th">Accounts</th>
                    <th className="cl-th">Discrepancies</th>
                    <th className="cl-th">Triggered By</th>
                    <th className="cl-th">Run At</th>
                  </tr>
                </thead>
                <tbody>
                  {reports.map((r) => (
                    <tr
                      key={r.id}
                      onClick={() => setSelected(r)}
                      className={`cursor-pointer hover:bg-slate-50 ${selected?.id === r.id ? 'bg-teal-50/40' : ''}`}
                    >
                      <td className="cl-td font-mono text-xs font-semibold text-slate-900">{r.reportReference}</td>
                      <td className="cl-td"><StatusBadge status={r.status} /></td>
                      <td className="cl-td text-xs tabular-nums">{r.accountsChecked}</td>
                      <td className="cl-td text-xs tabular-nums">{r.discrepancyCount}</td>
                      <td className="cl-td text-xs text-slate-600">{r.triggeredBy}</td>
                      <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(r.runAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}
    </div>
  );
};
