import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Landmark, UserPlus } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { ErrorBanner } from '../components/UiPrimitives';

export const RegisterPage: React.FC = () => {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ fullName: '', email: '', password: '', phone: '', address: '' });
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await register(form);
      navigate('/accounts');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Registration failed');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-[#F4F6FA] px-4 py-12">
      <div className="w-full max-w-md">
        <div className="mb-6 flex items-center justify-center gap-2.5">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#0B192C] text-teal-300 shadow">
            <Landmark className="h-5 w-5" />
          </div>
          <div>
            <div className="text-base font-bold tracking-wider text-slate-900">CLEARLEDGER</div>
            <div className="text-[10px] uppercase tracking-widest text-slate-500">Customer Onboarding</div>
          </div>
        </div>

        <div className="cl-card p-8">
          <h2 className="text-xl font-semibold text-slate-900">Create customer profile</h2>
          <p className="mt-1 text-sm text-slate-500">Register with BCrypt-secured authentication and RBAC role assignment.</p>

          <div className="mt-6">
            {error && <ErrorBanner message={error} onDismiss={() => setError('')} />}
            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label className="mb-1.5 block text-xs font-medium text-slate-700">Full name</label>
                <input
                  type="text"
                  required
                  value={form.fullName}
                  onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                  placeholder="Ananya Verma"
                  className="cl-input"
                />
              </div>
              <div>
                <label className="mb-1.5 block text-xs font-medium text-slate-700">Email address</label>
                <input
                  type="email"
                  required
                  value={form.email}
                  onChange={(e) => setForm({ ...form, email: e.target.value })}
                  placeholder="ananya@example.com"
                  className="cl-input"
                />
              </div>
              <div>
                <label className="mb-1.5 block text-xs font-medium text-slate-700">Password (min 8 characters)</label>
                <input
                  type="password"
                  required
                  minLength={8}
                  value={form.password}
                  onChange={(e) => setForm({ ...form, password: e.target.value })}
                  placeholder="Strong password"
                  className="cl-input"
                />
              </div>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-slate-700">Phone</label>
                  <input
                    type="text"
                    value={form.phone}
                    onChange={(e) => setForm({ ...form, phone: e.target.value })}
                    placeholder="+91-98xxx-xxxxx"
                    className="cl-input"
                  />
                </div>
                <div>
                  <label className="mb-1.5 block text-xs font-medium text-slate-700">City / Address</label>
                  <input
                    type="text"
                    value={form.address}
                    onChange={(e) => setForm({ ...form, address: e.target.value })}
                    placeholder="Mumbai"
                    className="cl-input"
                  />
                </div>
              </div>
              <button type="submit" disabled={submitting} className="cl-btn-primary w-full py-2.5">
                <UserPlus className="h-4 w-4" />
                {submitting ? 'Creating account...' : 'Register customer'}
              </button>
            </form>
          </div>

          <p className="mt-6 text-center text-xs text-slate-500">
            Already registered?{' '}
            <Link to="/login" className="font-semibold text-blue-700 hover:underline">
              Sign in
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
};
