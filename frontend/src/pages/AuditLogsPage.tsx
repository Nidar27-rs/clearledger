import React, { useEffect, useState } from 'react';
import { RefreshCw, Search } from 'lucide-react';
import { api } from '../lib/api';
import { formatDateTime, prettyJson } from '../lib/format';
import { useAuth } from '../context/AuthContext';
import type { AuditLog } from '../types/api';
import {
  AdminRequiredCard,
  EmptyState,
  ErrorBanner,
  LoadingState,
  Modal,
  PageHeader,
} from '../components/UiPrimitives';

export const AuditLogsPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const [logs, setLogs] = useState<AuditLog[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actorFilter, setActorFilter] = useState('');
  const [actionFilter, setActionFilter] = useState('');
  const [selected, setSelected] = useState<AuditLog | null>(null);

  const load = async () => {
    if (!isAdmin) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const qs = new URLSearchParams();
      if (actorFilter.trim()) qs.set('actor', actorFilter.trim());
      if (actionFilter.trim()) qs.set('action', actionFilter.trim());
      const query = qs.toString() ? `?${qs.toString()}` : '';
      const list = await api.get<AuditLog[]>(`/audit-logs${query}`);
      setLogs(list);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load audit logs');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [isAdmin, actionFilter]);

  if (!isAdmin) {
    return (
      <div>
        <PageHeader title="Audit Logs" subtitle="Immutable compliance and security trail of financial operations." />
        <AdminRequiredCard title="Audit Logs" />
      </div>
    );
  }

  return (
    <div>
      <PageHeader
        title="Audit Logs"
        subtitle="Sanitized, tamper-evident trail of authentication, account, payment, reversal, and reconciliation actions."
        actions={
          <button onClick={load} className="cl-btn-secondary">
            <RefreshCw className="h-4 w-4" /> Refresh
          </button>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

      <div className="cl-card mb-4 flex flex-col gap-3 p-4 sm:flex-row">
        <div className="relative flex-1">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            type="text"
            value={actorFilter}
            onChange={(e) => setActorFilter(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && load()}
            placeholder="Filter by actor email..."
            className="cl-input pl-9"
          />
        </div>
        <select value={actionFilter} onChange={(e) => setActionFilter(e.target.value)} className="cl-input sm:w-64">
          <option value="">All Actions</option>
          <option value="USER_LOGIN">USER_LOGIN</option>
          <option value="USER_REGISTERED">USER_REGISTERED</option>
          <option value="ACCOUNT_CREATED">ACCOUNT_CREATED</option>
          <option value="PAYMENT_INITIATED">PAYMENT_INITIATED</option>
          <option value="PAYMENT_POSTED">PAYMENT_POSTED</option>
          <option value="PAYMENT_FAILED">PAYMENT_FAILED</option>
          <option value="PAYMENT_REVERSED">PAYMENT_REVERSED</option>
          <option value="RECONCILIATION_RUN">RECONCILIATION_RUN</option>
        </select>
        <button onClick={load} className="cl-btn-primary">Filter</button>
      </div>

      <div className="cl-card overflow-hidden">
        {loading ? (
          <LoadingState />
        ) : logs.length === 0 ? (
          <div className="p-6"><EmptyState title="No audit logs found" description="Try clearing the current filters." /></div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead>
                <tr>
                  <th className="cl-th">Timestamp</th>
                  <th className="cl-th">Actor</th>
                  <th className="cl-th">Action</th>
                  <th className="cl-th">Entity</th>
                  <th className="cl-th">Reference ID</th>
                  <th className="cl-th">Metadata</th>
                </tr>
              </thead>
              <tbody>
                {logs.map((l) => (
                  <tr key={l.id} onClick={() => setSelected(l)} className="cursor-pointer hover:bg-slate-50/80">
                    <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(l.createdAt)}</td>
                    <td className="cl-td">
                      <div className="text-xs font-medium text-slate-900">{l.actorEmail}</div>
                      <div className="text-[10px] text-slate-400">{l.actorRole}</div>
                    </td>
                    <td className="cl-td">
                      <span className="rounded bg-slate-100 px-2 py-0.5 font-mono text-[11px] font-semibold text-slate-800">{l.action}</span>
                    </td>
                    <td className="cl-td text-xs text-slate-600">{l.entityType}</td>
                    <td className="cl-td font-mono text-xs text-slate-700">{l.referenceId || '—'}</td>
                    <td className="cl-td max-w-[260px] truncate font-mono text-[11px] text-slate-500">{l.metadata}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <Modal open={!!selected} onClose={() => setSelected(null)} title={selected ? `Audit Record — ${selected.action}` : ''}>
        {selected && (
          <div className="space-y-3 text-xs">
            <div className="grid grid-cols-2 gap-2 rounded-lg bg-slate-50 p-3">
              <div><span className="text-slate-500">Actor:</span> <strong className="text-slate-900">{selected.actorEmail}</strong></div>
              <div><span className="text-slate-500">Role:</span> <strong>{selected.actorRole}</strong></div>
              <div><span className="text-slate-500">Reference:</span> <strong className="font-mono">{selected.referenceId || '—'}</strong></div>
              <div><span className="text-slate-500">Time:</span> <strong>{formatDateTime(selected.createdAt)}</strong></div>
            </div>
            <pre className="overflow-auto rounded-lg bg-[#0B192C] p-4 font-mono text-[11px] text-teal-200">
              {prettyJson(selected.metadata)}
            </pre>
          </div>
        )}
      </Modal>
    </div>
  );
};
