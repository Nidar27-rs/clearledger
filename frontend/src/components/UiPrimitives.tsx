import React from 'react';
import { AlertCircle, CheckCircle2, Clock, Loader2, X, ShieldAlert } from 'lucide-react';

export const PageHeader: React.FC<{
  title: string;
  subtitle: string;
  actions?: React.ReactNode;
}> = ({ title, subtitle, actions }) => (
  <div className="mb-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
    <div>
      <h1 className="text-xl font-semibold tracking-tight text-slate-900 sm:text-2xl">{title}</h1>
      <p className="mt-1 text-sm text-slate-500">{subtitle}</p>
    </div>
    {actions && <div className="flex flex-wrap items-center gap-2.5">{actions}</div>}
  </div>
);

export const StatCard: React.FC<{
  label: string;
  value: string | number;
  hint?: string;
  icon: React.ReactNode;
  tone?: 'navy' | 'teal' | 'emerald' | 'rose' | 'amber' | 'blue';
}> = ({ label, value, hint, icon, tone = 'navy' }) => {
  const iconTone: Record<string, string> = {
    navy: 'bg-slate-900/5 text-slate-800',
    blue: 'bg-blue-50 text-blue-700',
    teal: 'bg-teal-50 text-teal-700',
    emerald: 'bg-emerald-50 text-emerald-700',
    rose: 'bg-rose-50 text-rose-700',
    amber: 'bg-amber-50 text-amber-700',
  };
  return (
    <div className="cl-card p-5 transition hover:border-slate-300">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-xs font-medium uppercase tracking-wider text-slate-500">{label}</p>
          <p className="mt-2 truncate text-2xl font-semibold tracking-tight text-slate-900 tabular-nums">{value}</p>
          {hint && <p className="mt-1 text-xs text-slate-500">{hint}</p>}
        </div>
        <div className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${iconTone[tone]}`}>
          {icon}
        </div>
      </div>
    </div>
  );
};

export const StatusBadge: React.FC<{ status: string }> = ({ status }) => {
  const norm = status.toUpperCase();
  const styles: Record<string, string> = {
    POSTED: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
    PROCESSED: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
    PUBLISHED: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
    PASS: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
    MATCHED: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
    ACTIVE: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
    VERIFIED: 'bg-teal-50 text-teal-700 ring-teal-200',
    INITIATED: 'bg-blue-50 text-blue-700 ring-blue-200',
    PROCESSING: 'bg-blue-50 text-blue-700 ring-blue-200',
    PENDING: 'bg-amber-50 text-amber-700 ring-amber-200',
    RETRYING: 'bg-amber-50 text-amber-700 ring-amber-200',
    RETRY_SCHEDULED: 'bg-amber-50 text-amber-700 ring-amber-200',
    REVIEW_REQUIRED: 'bg-amber-50 text-amber-800 ring-amber-300',
    WARNING: 'bg-amber-50 text-amber-800 ring-amber-300',
    FROZEN: 'bg-amber-50 text-amber-800 ring-amber-200',
    REVERSED: 'bg-purple-50 text-purple-700 ring-purple-200',
    REVERSAL: 'bg-purple-50 text-purple-700 ring-purple-200',
    FAILED: 'bg-rose-50 text-rose-700 ring-rose-200',
    MISMATCH: 'bg-rose-50 text-rose-700 ring-rose-200',
    DEAD_LETTERED: 'bg-rose-50 text-rose-800 ring-rose-300',
    CLOSED: 'bg-slate-100 text-slate-600 ring-slate-200',
  };
  return (
    <span className={`inline-flex items-center rounded-md px-2 py-0.5 text-[11px] font-semibold ring-1 ring-inset ${styles[norm] || 'bg-slate-100 text-slate-700 ring-slate-200'}`}>
      {norm.replace(/_/g, ' ')}
    </span>
  );
};

export const LoadingState: React.FC<{ label?: string }> = ({ label = 'Loading live data...' }) => (
  <div className="flex flex-col items-center justify-center gap-3 py-16 text-slate-500">
    <Loader2 className="h-6 w-6 animate-spin text-teal-600" />
    <span className="text-sm">{label}</span>
  </div>
);

export const ErrorBanner: React.FC<{ message: string; onDismiss?: () => void }> = ({ message, onDismiss }) => (
  <div className="mb-4 flex items-start gap-2.5 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
    <span className="flex-1">{message}</span>
    {onDismiss && (
      <button onClick={onDismiss} className="text-rose-500 hover:text-rose-700">
        <X className="h-4 w-4" />
      </button>
    )}
  </div>
);

export const SuccessBanner: React.FC<{ message: string; onDismiss?: () => void }> = ({ message, onDismiss }) => (
  <div className="mb-4 flex items-start gap-2.5 rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
    <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
    <span className="flex-1">{message}</span>
    {onDismiss && (
      <button onClick={onDismiss} className="text-emerald-600 hover:text-emerald-800">
        <X className="h-4 w-4" />
      </button>
    )}
  </div>
);

export const EmptyState: React.FC<{ title: string; description: string; action?: React.ReactNode }> = ({
  title,
  description,
  action,
}) => (
  <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-300 bg-slate-50/50 px-6 py-12 text-center">
    <Clock className="h-8 w-8 text-slate-400" />
    <h3 className="mt-3 text-sm font-semibold text-slate-800">{title}</h3>
    <p className="mt-1 max-w-sm text-xs text-slate-500">{description}</p>
    {action && <div className="mt-4">{action}</div>}
  </div>
);

export const AdminRequiredCard: React.FC<{ title: string }> = ({ title }) => (
  <div className="cl-card mx-auto max-w-lg p-8 text-center">
    <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-amber-50 text-amber-600">
      <ShieldAlert className="h-6 w-6" />
    </div>
    <h2 className="mt-4 text-base font-semibold text-slate-900">Administrator Access Required</h2>
    <p className="mt-2 text-sm text-slate-500">
      {title} is restricted to <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs font-mono">ROLE_ADMIN</code> accounts to protect financial audit integrity.
      Sign in with the seeded administrator account to explore this module.
    </p>
  </div>
);

export const Modal: React.FC<{
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  maxWidth?: string;
}> = ({ open, onClose, title, children, maxWidth = 'max-w-lg' }) => {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4 backdrop-blur-[1px]">
      <div className={`w-full ${maxWidth} max-h-[90vh] overflow-y-auto rounded-xl bg-white shadow-elevated`}>
        <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
          <h3 className="text-base font-semibold text-slate-900">{title}</h3>
          <button onClick={onClose} className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600">
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="p-5">{children}</div>
      </div>
    </div>
  );
};
