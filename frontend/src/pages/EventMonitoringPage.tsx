import React, { useEffect, useState } from 'react';
import { Activity, RefreshCw, RotateCw, Eye, CheckCircle2, AlertOctagon, Layers } from 'lucide-react';
import { api } from '../lib/api';
import { formatDateTime, prettyJson } from '../lib/format';
import { useAuth } from '../context/AuthContext';
import type { EventSummary, OutboxEvent, PaymentEvent } from '../types/api';
import {
  EmptyState,
  ErrorBanner,
  LoadingState,
  Modal,
  PageHeader,
  StatCard,
  StatusBadge,
  SuccessBanner,
} from '../components/UiPrimitives';

export const EventMonitoringPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const [tab, setTab] = useState<'events' | 'outbox'>('events');
  const [events, setEvents] = useState<PaymentEvent[]>([]);
  const [outbox, setOutbox] = useState<OutboxEvent[]>([]);
  const [summary, setSummary] = useState<EventSummary | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [typeFilter, setTypeFilter] = useState('');
  const [inspectEvent, setInspectEvent] = useState<PaymentEvent | null>(null);

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const [sum, evts, obx] = await Promise.all([
        api.get<EventSummary>('/events/summary'),
        api.get<PaymentEvent[]>(typeFilter ? `/events?eventType=${encodeURIComponent(typeFilter)}` : '/events'),
        api.get<OutboxEvent[]>('/events/outbox'),
      ]);
      setSummary(sum);
      setEvents(evts);
      setOutbox(obx);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load event monitoring data');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [typeFilter]);

  const handleRetry = async (evt: PaymentEvent) => {
    try {
      await api.post(`/events/${evt.id}/retry`);
      setSuccess(`Retry triggered for ${evt.eventId}.`);
      load();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Retry failed');
    }
  };

  return (
    <div>
      <PageHeader
        title="Event Monitoring (Kafka & Transactional Outbox)"
        subtitle="Track domain event publishing, idempotent consumer status, retry attempts, and dead-letter topics."
        actions={
          <button onClick={load} className="cl-btn-secondary">
            <RefreshCw className="h-4 w-4" /> Refresh
          </button>
        }
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}
      {success && <SuccessBanner message={success} onDismiss={() => setSuccess('')} />}

      {summary && (
        <div className="mb-6 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          <StatCard
            label="Transport Mode"
            value={summary.transportMode === 'APACHE_KAFKA' ? 'Apache Kafka' : 'In-Process Outbox'}
            hint={summary.transportMode === 'APACHE_KAFKA' ? 'Live broker connected' : 'Local standalone fallback'}
            icon={<Layers className="h-5 w-5" />}
            tone={summary.transportMode === 'APACHE_KAFKA' ? 'teal' : 'blue'}
          />
          <StatCard
            label="Processed Events"
            value={summary.processedEvents}
            hint={`${summary.totalEvents} total tracked events`}
            icon={<CheckCircle2 className="h-5 w-5" />}
            tone="emerald"
          />
          <StatCard
            label="Outbox Published"
            value={summary.outboxPublished}
            hint={`${summary.outboxPending} pending dispatch`}
            icon={<Activity className="h-5 w-5" />}
            tone="navy"
          />
          <StatCard
            label="Dead-Lettered / Failed"
            value={summary.deadLetteredEvents + summary.failedEvents}
            hint={`${summary.retryingEvents} retrying`}
            icon={<AlertOctagon className="h-5 w-5" />}
            tone={summary.deadLetteredEvents + summary.failedEvents > 0 ? 'rose' : 'teal'}
          />
        </div>
      )}

      {/* Tabs & Filter */}
      <div className="cl-card mb-4 flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="inline-flex rounded-lg bg-slate-100 p-1">
          <button
            onClick={() => setTab('events')}
            className={`rounded-md px-3.5 py-1.5 text-xs font-semibold transition ${tab === 'events' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'}`}
          >
            Consumed Payment Events ({events.length})
          </button>
          <button
            onClick={() => setTab('outbox')}
            className={`rounded-md px-3.5 py-1.5 text-xs font-semibold transition ${tab === 'outbox' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'}`}
          >
            Transactional Outbox ({outbox.length})
          </button>
        </div>

        {tab === 'events' && (
          <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} className="cl-input sm:w-60">
            <option value="">All Event Types</option>
            <option value="PaymentInitiated">PaymentInitiated</option>
            <option value="PaymentValidated">PaymentValidated</option>
            <option value="PaymentPosted">PaymentPosted</option>
            <option value="PaymentFailed">PaymentFailed</option>
            <option value="PaymentReversed">PaymentReversed</option>
            <option value="ReconciliationCompleted">ReconciliationCompleted</option>
          </select>
        )}
      </div>

      <div className="cl-card overflow-hidden">
        {loading ? (
          <LoadingState />
        ) : tab === 'events' ? (
          events.length === 0 ? (
            <div className="p-6"><EmptyState title="No domain events" description="Execute a payment or reconciliation to emit events." /></div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full">
                <thead>
                  <tr>
                    <th className="cl-th">Event ID</th>
                    <th className="cl-th">Event Type</th>
                    <th className="cl-th">Transaction Ref</th>
                    <th className="cl-th">Channel</th>
                    <th className="cl-th">Status</th>
                    <th className="cl-th">Retries</th>
                    <th className="cl-th">Processed At</th>
                    <th className="cl-th text-right">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {events.map((evt) => (
                    <tr key={evt.id} className="hover:bg-slate-50/70">
                      <td className="cl-td font-mono text-xs font-semibold text-slate-900">{evt.eventId}</td>
                      <td className="cl-td">
                        <span className="rounded bg-blue-50 px-2 py-0.5 text-[11px] font-semibold text-blue-800">{evt.eventType}</span>
                      </td>
                      <td className="cl-td font-mono text-xs text-slate-700">{evt.transactionReference || '—'}</td>
                      <td className="cl-td text-[11px] text-slate-500">{evt.deliveryChannel}</td>
                      <td className="cl-td">
                        <StatusBadge status={evt.processingStatus} />
                        {evt.errorMessage && <div className="mt-1 max-w-[160px] truncate text-[10px] text-rose-600">{evt.errorMessage}</div>}
                      </td>
                      <td className="cl-td text-xs tabular-nums">{evt.retryCount}</td>
                      <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(evt.processedAt || evt.createdAt)}</td>
                      <td className="cl-td text-right">
                        <div className="flex justify-end gap-1.5">
                          <button onClick={() => setInspectEvent(evt)} className="cl-btn-secondary px-2 py-1 text-xs">
                            <Eye className="h-3.5 w-3.5" />
                          </button>
                          {isAdmin && evt.processingStatus !== 'PROCESSED' && (
                            <button onClick={() => handleRetry(evt)} className="cl-btn-secondary px-2 py-1 text-xs text-teal-700">
                              <RotateCw className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead>
                <tr>
                  <th className="cl-th">Event ID</th>
                  <th className="cl-th">Event Type</th>
                  <th className="cl-th">Topic</th>
                  <th className="cl-th">Aggregate</th>
                  <th className="cl-th">Status</th>
                  <th className="cl-th">Retries</th>
                  <th className="cl-th">Published At</th>
                </tr>
              </thead>
              <tbody>
                {outbox.map((o) => (
                  <tr key={o.id} className="hover:bg-slate-50/70">
                    <td className="cl-td font-mono text-xs font-semibold">{o.eventId}</td>
                    <td className="cl-td text-xs font-medium text-slate-800">{o.eventType}</td>
                    <td className="cl-td font-mono text-[11px] text-teal-700">{o.topic}</td>
                    <td className="cl-td font-mono text-xs">{o.aggregateId}</td>
                    <td className="cl-td"><StatusBadge status={o.status} /></td>
                    <td className="cl-td text-xs tabular-nums">{o.retryCount}</td>
                    <td className="cl-td whitespace-nowrap text-xs text-slate-500">{formatDateTime(o.publishedAt || o.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <Modal open={!!inspectEvent} onClose={() => setInspectEvent(null)} title={inspectEvent ? `Event Payload — ${inspectEvent.eventId}` : ''} maxWidth="max-w-2xl">
        {inspectEvent && (
          <div className="space-y-3 text-xs">
            <div className="flex flex-wrap gap-2">
              <StatusBadge status={inspectEvent.processingStatus} />
              <span className="rounded bg-slate-100 px-2 py-0.5 font-mono text-[11px]">{inspectEvent.topic}</span>
            </div>
            <pre className="max-h-96 overflow-auto rounded-lg bg-[#0B192C] p-4 font-mono text-[11px] text-teal-200">
              {prettyJson(inspectEvent.payload)}
            </pre>
          </div>
        )}
      </Modal>
    </div>
  );
};
