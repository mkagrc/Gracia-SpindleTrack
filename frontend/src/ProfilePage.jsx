import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { KeyRound, Mail, Save, UserRound, X } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import Toast from './Toast.jsx';
import {
  GOOGLE_ONLY_PASSWORD_MESSAGE,
  friendlyPasswordError,
  isEmailPasswordUser,
  validateNewPassword,
} from './passwordAuth.js';

const inputClass =
  'mt-1.5 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 text-sm outline-none transition focus:border-brand focus:ring-4 focus:ring-brand-light/30';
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
    const handleKey = (e) => { if (e.key === 'Escape') onClose(); };
    document.addEventListener('keydown', handleKey);
    return () => document.removeEventListener('keydown', handleKey);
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
      className="modal-backdrop fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-4 sm:items-center"
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="pwd-modal-title"
        className="modal-panel w-full max-w-md rounded-3xl bg-white shadow-2xl"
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
                <p role="alert" className="mb-4 rounded-xl bg-rose-50 p-3 text-sm text-rose-800">
                  {error}
                </p>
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
                    className="btn-primary min-h-11 text-sm"
                  >
                    {busy ? 'Updating\u2026' : 'Change password'}
                  </button>
                  <button
                    type="button"
                    onClick={onClose}
                    className="btn-secondary min-h-11 text-sm"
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
  const [searchParams, setSearchParams] = useSearchParams();
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ fullName: '', mobileNumber: '', address: '' });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [toast, setToast] = useState(null);
  const [showPasswordModal, setShowPasswordModal] = useState(false);

  const changePasswordRequested = searchParams.get('changePassword') === '1';

  useEffect(() => {
    if (changePasswordRequested) setShowPasswordModal(true);
  }, [changePasswordRequested]);

  const closePasswordModal = () => {
    setShowPasswordModal(false);
    if (changePasswordRequested) setSearchParams({}, { replace: true });
  };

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
    closePasswordModal();
    setToast({ type: 'success', message: 'Your password was updated.' });
  };

  if (loading) return <div role="status" className="py-12 text-sm text-slate-500">Loading profile…</div>;

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />

      {/* Page heading */}
      <div className="mb-7">
        <p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Your account</p>
        <h1 className="mt-2 text-2xl font-semibold tracking-tight text-ink sm:text-3xl">Profile</h1>
        <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">
          Keep your contact details and sign-in security up to date.
        </p>
      </div>

      {error && (
        <div role="alert" className="mb-5 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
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
              className={`${inputClass} py-3`}
            />
          </label>
          <footer className="grid grid-cols-2 gap-2 border-t border-slate-100 pt-5 sm:gap-3">
            <button type="submit" disabled={saving} className="btn-primary h-11 w-full px-2 text-xs sm:px-4 sm:text-sm"><Save size={16} />{saving ? 'Saving\u2026' : 'Save profile'}</button>
            <button type="button" onClick={() => setShowPasswordModal(true)} className="btn-secondary h-11 w-full gap-2 px-2 text-xs sm:px-4 sm:text-sm"><KeyRound size={15} />Change password</button>
          </footer>
        </form>
      </section>

      {/* Password modal */}
      {showPasswordModal && (
        <PasswordModal
          firebaseUser={firebaseUser}
          onClose={closePasswordModal}
          onSuccess={handlePasswordSuccess}
        />
      )}
    </>
  );
}
