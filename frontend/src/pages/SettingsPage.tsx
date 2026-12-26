import React, { useEffect, useState } from 'react';
import { Shield, Server, Radio, UserCheck } from 'lucide-react';
import { api } from '../lib/api';
import { formatINR } from '../lib/format';
import { useAuth } from '../context/AuthContext';
import type { SystemSettings } from '../types/api';
import { ErrorBanner, LoadingState, PageHeader } from '../components/UiPrimitives';

export const SettingsPage: React.FC = () => {
  const { user } = useAuth();
  const [settings, setSettings] = useState<SystemSettings | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    const load = async () => {
      try {
        const res = await api.get<SystemSettings>('/settings');
        setSettings(res);
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Failed to load settings');
      } finally {
        setLoading(false);
      }
    };
    load();
  }, []);

  if (loading) return <LoadingState label="Loading platform settings..." />;

  return (
    <div>
      <PageHeader
        title="Platform Settings & Runtime Profile"
        subtitle="Inspect active security, database, Kafka messaging, and payment risk threshold configuration."
      />

      {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        {/* User Profile */}
        <div className="cl-card p-6">
          <div className="mb-4 flex items-center gap-2.5">
            <UserCheck className="h-5 w-5 text-teal-600" />
            <h2 className="text-sm font-semibold text-slate-900">Authenticated Identity</h2>
          </div>
          <dl className="space-y-3 text-sm">
            <div className="flex justify-between border-b border-slate-100 pb-2">
              <dt className="text-slate-500">Full Name</dt>
              <dd className="font-medium text-slate-900">{user?.fullName}</dd>
            </div>
            <div className="flex justify-between border-b border-slate-100 pb-2">
              <dt className="text-slate-500">Email</dt>
              <dd className="font-mono text-xs text-slate-800">{user?.email}</dd>
            </div>
            <div className="flex justify-between border-b border-slate-100 pb-2">
              <dt className="text-slate-500">RBAC Role</dt>
              <dd className="rounded bg-slate-100 px-2 py-0.5 font-mono text-xs font-semibold text-slate-800">{user?.role}</dd>
            </div>
            <div className="flex justify-between border-b border-slate-100 pb-2">
              <dt className="text-slate-500">Customer Code</dt>
              <dd className="font-mono text-xs text-slate-800">{user?.customerCode || '—'}</dd>
            </div>
            <div className="flex justify-between">
              <dt className="text-slate-500">KYC Status</dt>
              <dd className="font-semibold text-teal-700">{user?.kycStatus}</dd>
            </div>
          </dl>
        </div>

        {/* Runtime Config */}
        {settings && (
          <div className="cl-card p-6">
            <div className="mb-4 flex items-center gap-2.5">
              <Server className="h-5 w-5 text-blue-700" />
              <h2 className="text-sm font-semibold text-slate-900">Core Engine Configuration</h2>
            </div>
            <dl className="space-y-3 text-sm">
              <div className="flex justify-between border-b border-slate-100 pb-2">
                <dt className="text-slate-500">Platform Name</dt>
                <dd className="font-medium text-slate-900">{settings.platformName}</dd>
              </div>
              <div className="flex justify-between border-b border-slate-100 pb-2">
                <dt className="text-slate-500">Active Spring Profile</dt>
                <dd className="font-mono text-xs font-semibold text-slate-800">{settings.databaseMode}</dd>
              </div>
              <div className="flex justify-between border-b border-slate-100 pb-2">
                <dt className="text-slate-500">Settlement Currency</dt>
                <dd className="font-mono text-xs font-semibold text-slate-800">{settings.currency}</dd>
              </div>
              <div className="flex justify-between border-b border-slate-100 pb-2">
                <dt className="text-slate-500">Manual Review Threshold</dt>
                <dd className="font-mono text-xs font-semibold text-amber-700">{formatINR(settings.reviewThresholdAmount)}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-slate-500">Authentication Scheme</dt>
                <dd className="text-xs font-medium text-slate-800">{settings.securityAuthScheme}</dd>
              </div>
            </dl>
          </div>
        )}

        {/* Kafka & Outbox */}
        {settings && (
          <div className="cl-card p-6 lg:col-span-2">
            <div className="mb-4 flex items-center gap-2.5">
              <Radio className="h-5 w-5 text-teal-600" />
              <h2 className="text-sm font-semibold text-slate-900">Event-Driven Messaging Topology</h2>
            </div>
            <div className="grid grid-cols-1 gap-4 text-xs sm:grid-cols-2 lg:grid-cols-4">
              <div className="rounded-lg bg-slate-50 p-3.5">
                <div className="text-slate-500">Kafka Broker Mode</div>
                <div className="mt-1 font-semibold text-slate-900">
                  {settings.kafkaEnabled ? 'ENABLED (Spring Kafka)' : 'IN-PROCESS OUTBOX (Local)'}
                </div>
              </div>
              <div className="rounded-lg bg-slate-50 p-3.5">
                <div className="text-slate-500">Payment Events Topic</div>
                <div className="mt-1 font-mono font-semibold text-teal-700">{settings.kafkaPaymentTopic}</div>
              </div>
              <div className="rounded-lg bg-slate-50 p-3.5">
                <div className="text-slate-500">Reconciliation Topic</div>
                <div className="mt-1 font-mono font-semibold text-teal-700">{settings.kafkaReconciliationTopic}</div>
              </div>
              <div className="rounded-lg bg-slate-50 p-3.5">
                <div className="text-slate-500">Dead-Letter Topic (DLT)</div>
                <div className="mt-1 font-mono font-semibold text-rose-700">{settings.kafkaDltTopic}</div>
              </div>
            </div>
            <div className="mt-4 flex items-start gap-2 rounded-lg border border-blue-100 bg-blue-50/70 p-3 text-xs text-blue-900">
              <Shield className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" />
              <span>
                <strong>Educational Simulation Notice:</strong> ClearLedger demonstrates banking reliability patterns (ACID transfers,
                double-entry bookkeeping, idempotency, transactional outbox, and reconciliation). It does not connect to real banking networks.
              </span>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
