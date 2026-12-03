import { useEffect, useRef, useState } from 'react';
import { KeyRound, Mail, Save, UserRound, X } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import Toast from './Toast.jsx';
import { isTopModal, registerModal } from './modalStack.js';
import {
  GOOGLE_ONLY_PASSWORD_MESSAGE,
  friendlyPasswordError,
  isEmailPasswordUser,
  validateNewPassword,
} from './passwordAuth.js';

const MODAL_ID = 'profile-password';
const inputClass = 'field-input mt-1.5';
const prettyRole = (role) =>
  (role || 'Account').replaceAll('_', ' ').replace(/\b\w/g, (l) => l.toUpperCase());
const displayDate = (value) =>
  value
    ? new Intl.DateTimeFormat('en-PH', { dateStyle: 'long' }).format(new Date(value))
    : 'Not available';

function Field({ label, value, onChange, ...props }) {
  return (
    <label className="block text-sm font-medium text-slate-700">
      {label}
      <input value={value} onChange={onChange} className={inputClass} {...props} />
    </label>
  );
}

// ── Focus trap ────────────────────────────────────────────────────────────────
function useFocusTrap(ref, active) {
  useEffect(() => {
    if (!active || !ref.current) return;
    const focusable = ref.current.querySelectorAll(
      'a[href],button:not([disabled]),textarea,input,select,[tabindex]:not([tabindex="-1"])'
    );
    if (!focusable.length) return;
    focusable[0].focus();
    const trap = (e) => {
      if (e.key !== 'Tab') return;
      if (e.shiftKey) {
        if (document.activeElement === focusable[0]) { e.preventDefault(); focusable[focusable.length - 1].focus(); }
      } else {
        if (document.activeElement === focusable[focusable.length - 1]) { e.preventDefault(); focusable[0].focus(); }
      }
    };
    document.addEventListener('keydown', trap);
    return () => document.removeEventListener('keydown', trap);
  }, [ref, active]);
}

// ── Password modal ────────────────────────────────────────────────────────────
function PasswordModal({ firebaseUser, onClose, onSuccess }) {
  const { changeEmailPassword } = useAuth();
  const panelRef = useRef(null);
  const [passwords, setPasswords] = useState({ current: '', next: '', confirm: '' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useFocusTrap(panelRef, true);

  useEffect(() => {
    const unregister = registerModal(MODAL_ID);
    const handleKey = (e) => { if (e.key === 'Escape' && isTopModal(MODAL_ID)) onClose(); };
    document.addEventListener('keydown', handleKey);
    return () => { document.removeEventListener('keydown', handleKey); unregister(); };
  }, [onClose]);

  const set = (key) => (e) => setPasswords((v) => ({ ...v, [key]: e.target.value }));

  const submit = async (e) => {
    e.preventDefault();
    if (!passwords.current) { setError('Enter your current password.'); return; }
    const validation = validateNewPassword(passwords.current, passwords.next, passwords.confirm);
    if (validation) { setError(validation); return; }
    setBusy(true); setError('');
    try {
      await changeEmailPassword(passwords.current, passwords.next);
      onSuccess();
    } catch (reason) {
      setError(friendlyPasswordError(reason));
    } finally {
      setBusy(false);
    }
  };

  const googleOnly = !isEmailPasswordUser(firebaseUser);

  return (
    <div
      className="modal-backdrop fixed inset-0 z-modal flex items-end justify-center bg-slate-950/45 p-4 sm:items-center"
      onClick={(e) => { if (e.target === e.currentTarget && isTopModal(MODAL_ID)) onClose(); }}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="pwd-modal-title"
        className="modal-panel modal-sm w-full rounded-3xl bg-white shadow-2xl"
      >
        {/* Header */}
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
          <h2 id="pwd-modal-title" className="text-lg font-semibold text-ink">Change password</h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="btn-ghost h-9 w-9 rounded-xl text-slate-500"
          >
            <X size={18} />
          </button>
        </div>

        {/* Body */}
        <div className="px-6 py-5">
          {googleOnly ? (
            <p className="rounded-2xl border border-sky-100 bg-sky-50 p-4 text-sm leading-6 text-sky-900">
              {GOOGLE_ONLY_PASSWORD_MESSAGE}
            </p>
          ) : (
            <>
              {error && (
                <p role="alert" className="alert alert-error mb-4">{error}</p>
              )}
              <form onSubmit={submit} className="space-y-4">
                <Field
                  label="Current password"
                  type="password"
                  autoComplete="current-password"
                  value={passwords.current}
                  onChange={set('current')}
                />
                <Field
                  label="New password"
                  type="password"
                  autoComplete="new-password"
                  value={passwords.next}
                  onChange={set('next')}
                />
                <p className="-mt-2 text-xs text-slate-500">
                  At least 8 characters with one letter and one number.
                </p>
                <Field
                  label="Confirm new password"
                  type="password"
                  autoComplete="new-password"
                  value={passwords.confirm}
                  onChange={set('confirm')}
                />
                <div className="flex flex-wrap gap-3 pt-1">
                  <button
                    type="submit"
                    disabled={busy}
                    className="btn-primary btn-md"
                  >
                    {busy ? 'Updating\u2026' : 'Change password'}
                  </button>
                  <button
                    type="button"
                    onClick={onClose}
                    className="btn-secondary btn-md"
                  >
                    Cancel
                  </button>
                </div>
              </form>
            </>
          )}
        </div>
      </div>
    </div>
  );
}

// ── Main page ─────────────────────────────────────────────────────────────────
export default function ProfilePage() {
  const { session, firebaseUser } = useAuth();
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ fullName: '', mobileNumber: '', address: '' });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [toast, setToast] = useState(null);
  const [showPasswordModal, setShowPasswordModal] = useState(false);

  useEffect(() => {
    let active = true;
    api.get('/api/me/profile')
      .then(({ data }) => {
        if (!active) return;
        setProfile(data || {});
        setForm({
          fullName: data?.fullName || data?.name || session?.fullName || '',
          mobileNumber: data?.mobileNumber || data?.phone || '',
          address: data?.address || '',
        });
      })
      .catch((reason) => {
        if (active) setError(apiErrorMessage(reason, 'Your profile could not be loaded.'));
      })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [session?.fullName]);

  const update = (key) => (e) => setForm((cur) => ({ ...cur, [key]: e.target.value }));

  const save = async (e) => {
    e.preventDefault();
    setSaving(true); setError('');
    try {
      const { data } = await api.put('/api/me/profile', form);
      setProfile(data || { ...profile, ...form });
      setToast({ type: 'success', message: 'Profile updated.' });
    } catch (reason) {
      setError(apiErrorMessage(reason, 'Your profile could not be updated.'));
    } finally {
      setSaving(false);
    }
  };

  const handlePasswordSuccess = () => {
    setShowPasswordModal(false);
    setToast({ type: 'success', message: 'Your password was updated.' });
  };

  if (loading) return (
    <div role="status">
      <span className="sr-only">Loading profile…</span>
      <div className="mb-7 space-y-2">
        <span className="skeleton block h-3 w-24" />
        <span className="skeleton block h-8 w-36" />
        <span className="skeleton block h-4 w-64 max-w-full" />
      </div>
      <div className="mx-auto max-w-[720px] rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-6">
        <div className="mb-6 flex items-center gap-3">
          <span className="skeleton h-11 w-11 rounded-xl" />
          <div className="space-y-2"><span className="skeleton block h-4 w-36" /><span className="skeleton block h-3 w-20" /></div>
        </div>
        <div className="mb-5 grid gap-3 rounded-2xl bg-slate-50 p-4 sm:grid-cols-2">
          <span className="skeleton block h-10 w-full" />
          <span className="skeleton block h-10 w-full" />
        </div>
        <div className="space-y-4">
          <span className="skeleton block h-14 w-full" />
          <span className="skeleton block h-14 w-full" />
          <span className="skeleton block h-24 w-full" />
        </div>
      </div>
    </div>
  );

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />

      {/* Page heading */}
      <div className="mb-7">
        <p className="page-eyebrow">Your account</p>
        <h1 className="page-title mt-2">Profile</h1>
        <p className="page-desc mt-2">
          Keep your contact details and sign-in security up to date.
        </p>
      </div>

      {error && (
        <div role="alert" className="alert alert-error mb-5">
          {error}
        </div>
      )}

      {/* Compact centered personal details card */}
      <section className="mx-auto max-w-[720px] rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-6">
        {/* Card header row */}
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <span className="grid h-11 w-11 place-items-center rounded-xl bg-brand-50 text-brand">
              <UserRound size={21} />
            </span>
            <div>
              <h2 className="font-semibold">Personal details</h2>
              <p className="text-xs text-slate-500">Role: {prettyRole(session?.role)}</p>
            </div>
          </div>
        </div>

        {/* Read-only info row */}
        <dl className="mb-5 grid gap-3 rounded-2xl bg-slate-50 p-4 sm:grid-cols-2">
          <div>
            <dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Email</dt>
            <dd className="mt-1 flex items-center gap-2 break-all text-sm text-slate-700">
              <Mail size={14} className="shrink-0 text-slate-400" />
              {profile?.email || firebaseUser?.email || session?.email || 'Not available'}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Member since</dt>
            <dd className="mt-1 text-sm text-slate-700">
              {displayDate(
                profile?.createdAt || profile?.accountCreatedAt || firebaseUser?.metadata?.creationTime
              )}
            </dd>
          </div>
        </dl>

        {/* Editable form */}
        <form onSubmit={save} className="space-y-4">
          <Field label="Full name" required maxLength={160} value={form.fullName} onChange={update('fullName')} />
          <Field label="Mobile number" type="tel" maxLength={32} value={form.mobileNumber} onChange={update('mobileNumber')} />
          <label className="block text-sm font-medium text-slate-700">
            Address
            <textarea
              rows={3}
              maxLength={500}
              value={form.address}
              onChange={update('address')}
              className="field-textarea mt-1.5"
            />
          </label>
          <footer className="flex flex-col gap-2 border-t border-slate-100 pt-5 sm:flex-row sm:gap-3">
            <button type="submit" disabled={saving} className="btn-primary btn-md w-full sm:flex-1"><Save size={16} />{saving ? 'Saving\u2026' : 'Save profile'}</button>
            <button type="button" onClick={() => setShowPasswordModal(true)} className="btn-secondary btn-md w-full sm:flex-1"><KeyRound size={15} />Change password</button>
          </footer>
        </form>
      </section>

      {/* Password modal */}
      {showPasswordModal && (
        <PasswordModal
          firebaseUser={firebaseUser}
          onClose={() => setShowPasswordModal(false)}
          onSuccess={handlePasswordSuccess}
        />
      )}
    </>
  );
}
