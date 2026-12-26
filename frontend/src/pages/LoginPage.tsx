import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Landmark, ShieldCheck, Scale, Zap, ArrowRight } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { ErrorBanner } from '../components/UiPrimitives';

export const LoginPage: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await login(email, password);
      navigate('/');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to sign in');
    } finally {
      setSubmitting(false);
    }
  };

  const fillDemo = (demoEmail: string, demoPassword: string) => {
    setEmail(demoEmail);
    setPassword(demoPassword);
    setError('');
  };

  return (
    <div className="flex min-h-screen bg-[#07111F]">
      {/* Left Brand Panel */}
      <div className="hidden flex-col justify-between bg-gradient-to-br from-[#0B192C] via-[#0F2744] to-[#081525] p-12 text-white lg:flex lg:w-1/2">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-gradient-to-br from-teal-400 to-blue-600 shadow-lg">
            <Landmark className="h-6 w-6 text-white" />
          </div>
          <div>
            <div className="text-lg font-bold tracking-wider">CLEARLEDGER</div>
            <div className="text-[11px] uppercase tracking-[0.2em] text-teal-300">Event-Driven Banking Core</div>
          </div>
        </div>

        <div className="max-w-lg">
          <h1 className="text-3xl font-bold leading-tight tracking-tight">
            Financial correctness engineered into every transaction.
          </h1>
          <p className="mt-4 text-sm leading-relaxed text-slate-300">
            Explore an enterprise-grade simulated payment and double-entry ledger platform built with
            Spring Boot 3, PostgreSQL, Flyway, Apache Kafka transactional outbox, and automated reconciliation.
          </p>

          <div className="mt-8 space-y-4">
            {[
              { icon: Scale, title: 'Double-Entry Bookkeeping', desc: 'Immutable balanced journal pairs enforce TOTAL DEBITS = TOTAL CREDITS.' },
              { icon: Zap, title: 'Idempotency & Concurrency', desc: 'Unique idempotency keys and ordered pessimistic write locks prevent double-spend.' },
              { icon: ShieldCheck, title: 'Outbox & Audit Trails', desc: 'Atomic event capture, idempotent consumption, and tamper-evident audit logging.' },
            ].map((item) => {
              const Icon = item.icon;
              return (
                <div key={item.title} className="flex items-start gap-3.5 rounded-xl bg-white/5 p-3.5 ring-1 ring-white/10">
                  <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-teal-400/15 text-teal-300">
                    <Icon className="h-4 w-4" />
                  </div>
                  <div>
                    <p className="text-sm font-semibold text-white">{item.title}</p>
                    <p className="mt-0.5 text-xs text-slate-400">{item.desc}</p>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <p className="text-xs text-slate-400">
          Educational simulation only. No real bank accounts or live funds are connected.
        </p>
      </div>

      {/* Right Auth Form */}
      <div className="flex w-full flex-col justify-center bg-[#F4F6FA] px-6 py-12 lg:w-1/2 lg:px-16">
        <div className="mx-auto w-full max-w-md">
          <div className="mb-8 lg:hidden flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#0B192C] text-teal-300">
              <Landmark className="h-5 w-5" />
            </div>
            <span className="text-base font-bold tracking-wide text-slate-900">CLEARLEDGER</span>
          </div>

          <div className="cl-card p-8">
            <h2 className="text-xl font-semibold text-slate-900">Sign in to ClearLedger</h2>
            <p className="mt-1 text-sm text-slate-500">Access your banking ledger dashboard and payment engine.</p>

            <div className="mt-6">
              {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}

              <form onSubmit={handleSubmit} className="space-y-4">
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-slate-700">Email address</label>
                  <input
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="admin@clearledger.bank"
                    className="cl-input"
                  />
                </div>
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-slate-700">Password</label>
                  <input
                    type="password"
                    required
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Enter your password"
                    className="cl-input"
                  />
                </div>
                <button type="submit" disabled={submitting} className="cl-btn-primary w-full py-2.5">
                  {submitting ? 'Authenticating...' : 'Sign in'}
                  <ArrowRight className="h-4 w-4" />
                </button>
              </form>
            </div>

            {/* Demo Sandbox Accounts */}
            <div className="mt-6 border-t border-slate-200 pt-5">
              <p className="mb-2.5 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                Seeded Demo Sandbox Accounts
              </p>
              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                <button
                  type="button"
                  onClick={() => fillDemo('admin@clearledger.bank', 'Admin@2026!')}
                  className="rounded-lg border border-slate-200 bg-slate-50 p-2.5 text-left transition hover:border-teal-400 hover:bg-teal-50/40"
                >
                  <div className="text-xs font-semibold text-slate-800">Admin Account</div>
                  <div className="truncate font-mono text-[11px] text-slate-500">admin@clearledger.bank</div>
                </button>
                <button
                  type="button"
                  onClick={() => fillDemo('aarav.mehta@example.com', 'Customer@2026!')}
                  className="rounded-lg border border-slate-200 bg-slate-50 p-2.5 text-left transition hover:border-blue-400 hover:bg-blue-50/40"
                >
                  <div className="text-xs font-semibold text-slate-800">Customer Account</div>
                  <div className="truncate font-mono text-[11px] text-slate-500">aarav.mehta@example.com</div>
                </button>
              </div>
            </div>

            <p className="mt-6 text-center text-xs text-slate-500">
              New customer?{' '}
              <Link to="/register" className="font-semibold text-blue-700 hover:underline">
                Create a simulated account
              </Link>
            </p>
          </div>
        </div>
      </div>
    </div>
  );
};
