import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { KeyRound, Mail, Save, ShieldCheck, UserRound } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import Toast from './Toast.jsx';
import { Card, PageHeader } from './components/BentoUI.jsx';
import {
  GOOGLE_ONLY_PASSWORD_MESSAGE,
  friendlyPasswordError,
  isEmailPasswordUser,
  validateNewPassword,
} from './passwordAuth.js';

const inputClass =
  'field-input mt-1.5';
const prettyRole = (role) =>
  (role || 'Account').replaceAll('_', ' ').replace(/\b\w/g, (l) => l.toUpperCase());
const displayDate = (value) =>
  value
    ? new Intl.DateTimeFormat('en-PH', { dateStyle: 'long' }).format(new Date(value))
    : 'Not available';
const initialOf = (value) => (value || 'A').trim().charAt(0).toUpperCase();

function Field({ label, value, onChange, ...props }) {
  return (
    <label className="block text-sm font-medium text-slate-700">
      {label}
      <input value={value} onChange={onChange} className={inputClass} {...props} />
    </label>
  );
}

// ── Inline change-password form ───────────────────────────────────────────────
function ChangePasswordForm({ firebaseUser }) {
  const { changeEmailPassword, sendPasswordResetLink } = useAuth();
  const [passwords, setPasswords] = useState({ current: '', next: '', confirm: '' });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [toast, setToast] = useState(null);
  const [resetBusy, setResetBusy] = useState(false);
  const [resetError, setResetError] = useState('');
  const [resetMessage, setResetMessage] = useState('');

  const set = (key) => (e) => setPasswords((v) => ({ ...v, [key]: e.target.value }));
  const googleOnly = !isEmailPasswordUser(firebaseUser);

  const submit = async (e) => {
    e.preventDefault();
    if (!passwords.current) { setError('Enter your current password.'); return; }
    const validation = validateNewPassword(passwords.current, passwords.next, passwords.confirm);
    if (validation) { setError(validation); return; }
    setBusy(true); setError('');
    try {
      await changeEmailPassword(passwords.current, passwords.next);
      setPasswords({ current: '', next: '', confirm: '' });
      setToast({ type: 'success', message: 'Your password was updated.' });
    } catch (reason) {
      setError(friendlyPasswordError(reason));
    } finally {
      setBusy(false);
    }
  };

  const sendSetPasswordLink = async () => {
    const email = firebaseUser?.email;
    if (!email) { setResetError('No email address is available for this account.'); return; }
    setResetBusy(true); setResetError(''); setResetMessage('');
    try {
      setResetMessage(await sendPasswordResetLink(email));
    } catch (reason) {
      setResetError(friendlyPasswordError(reason, 'The password email could not be sent.'));
    } finally {
      setResetBusy(false);
    }
  };

  return (
    <div>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />

      {googleOnly ? (
        <div className="space-y-4">
          <p className="rounded-2xl border border-sky-100 bg-sky-50 p-4 text-sm leading-6 text-sky-900">
            {GOOGLE_ONLY_PASSWORD_MESSAGE}
          </p>
          <button
            type="button"
            onClick={sendSetPasswordLink}
            disabled={resetBusy}
            className="btn-secondary min-h-11 w-full sm:w-auto"
          >
            <Mail size={16} />
            {resetBusy ? 'Sending…' : 'Set a password'}
          </button>
          {resetMessage && (
            <p role="status" className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">
              {resetMessage}
            </p>
          )}
          {resetError && (
            <p role="alert" className="rounded-xl bg-rose-50 p-3 text-sm text-rose-800">
              {resetError}
            </p>
          )}
        </div>
      ) : (
        <form onSubmit={submit} className="space-y-4">
          {error && (
            <p role="alert" className="rounded-xl bg-rose-50 p-3 text-sm text-rose-800">
              {error}
            </p>
          )}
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
          <button type="submit" disabled={busy} className="btn-primary min-h-11 w-full sm:w-auto">
            <KeyRound size={16} />
            {busy ? 'Updating…' : 'Change password'}
          </button>
        </form>
      )}
    </div>
  );
}

// ── Main page ─────────────────────────────────────────────────────────────────
export default function ProfilePage() {
  const { session, firebaseUser } = useAuth();
  const [searchParams] = useSearchParams();
  const securityRef = useRef(null);
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ fullName: '', mobileNumber: '', address: '' });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [toast, setToast] = useState(null);

  const changePasswordRequested = searchParams.get('changePassword') === '1';

  useEffect(() => {
    if (!changePasswordRequested) return;
    securityRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }, [changePasswordRequested, loading]);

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

  if (loading) return <div role="status" className="py-12 text-sm text-slate-500">Loading profile…</div>;

  const displayName = form.fullName || profile?.fullName || session?.fullName || '';
  const email = profile?.email || firebaseUser?.email || session?.email || 'Not available';

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />

      <PageHeader
        eyebrow="Your account"
        title="Profile"
        description="Keep your contact details and sign-in security up to date."
      />

      {error && (
        <div role="alert" className="mb-5 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
          {error}
        </div>
      )}

      <div className="grid gap-5 lg:grid-cols-2">
        {/* Personal details */}
        <Card className="flex flex-col">
          <div className="mb-6 flex items-center gap-3">
            <span className="grid h-12 w-12 place-items-center rounded-2xl bg-brand text-lg font-semibold text-white">
              {initialOf(displayName)}
            </span>
            <div>
              <h2 className="card-title">Personal details</h2>
              <p className="text-xs text-slate-500">Role: {prettyRole(session?.role)}</p>
            </div>
          </div>

          <dl className="mb-5 grid gap-3 rounded-2xl bg-slate-50 p-4 sm:grid-cols-2">
            <div>
              <dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Email</dt>
              <dd className="mt-1 flex items-center gap-2 break-all text-sm text-slate-700">
                <Mail size={14} className="shrink-0 text-slate-400" />
                {email}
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

          <form onSubmit={save} className="flex flex-1 flex-col space-y-4">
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
            <footer className="mt-auto border-t border-line pt-5">
              <button type="submit" disabled={saving} className="btn-primary min-h-11 w-full sm:w-auto">
                <Save size={16} />
                {saving ? 'Saving…' : 'Save profile'}
              </button>
            </footer>
          </form>
        </Card>

        {/* Security */}
        <div ref={securityRef} className={`scroll-mt-24 ${changePasswordRequested ? 'rounded-[26px] ring-2 ring-brand/30' : ''}`}>
          <Card>
            <div className="mb-5 flex items-center gap-3">
              <span className="grid h-12 w-12 place-items-center rounded-2xl bg-brand-50 text-brand">
                <ShieldCheck size={22} />
              </span>
              <div>
                <h2 className="card-title">Security</h2>
                <p className="text-xs text-slate-500">Change the password used to sign in.</p>
              </div>
            </div>
            <ChangePasswordForm firebaseUser={firebaseUser} />
          </Card>
        </div>
      </div>
    </>
  );
}
