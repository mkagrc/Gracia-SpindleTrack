import { useEffect, useState } from 'react';
import { Mail, Save, UserRound } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import { GOOGLE_ONLY_PASSWORD_MESSAGE, friendlyPasswordError, isEmailPasswordUser, validateNewPassword } from './passwordAuth.js';

const inputClass = 'mt-1.5 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 text-sm outline-none transition focus:border-brand focus:ring-4 focus:ring-teal-50';
const prettyRole = (role) => (role || 'Account').replaceAll('_', ' ').replace(/\b\w/g, (letter) => letter.toUpperCase());
const displayDate = (value) => value ? new Intl.DateTimeFormat('en-PH', { dateStyle: 'long' }).format(new Date(value)) : 'Not available';

function Field({ label, value, onChange, ...props }) {
  return <label className="block text-sm font-medium text-slate-700">{label}<input value={value} onChange={onChange} className={inputClass} {...props} /></label>;
}

export default function ProfilePage() {
  const { session, firebaseUser, changeEmailPassword } = useAuth();
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ fullName: '', mobileNumber: '', address: '' });
  const [loading, setLoading] = useState(true); const [saving, setSaving] = useState(false);
  const [error, setError] = useState(''); const [notice, setNotice] = useState('');
  const [passwords, setPasswords] = useState({ current: '', next: '', confirm: '' });
  const [passwordError, setPasswordError] = useState(''); const [passwordNotice, setPasswordNotice] = useState(''); const [passwordBusy, setPasswordBusy] = useState(false);

  useEffect(() => {
    let active = true;
    api.get('/api/me/profile').then(({ data }) => {
      if (!active) return;
      setProfile(data || {});
      setForm({ fullName: data?.fullName || data?.name || session?.fullName || '', mobileNumber: data?.mobileNumber || data?.phone || '', address: data?.address || '' });
    }).catch((reason) => { if (active) setError(apiErrorMessage(reason, 'Your profile could not be loaded.')); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [session?.fullName]);

  const update = (key) => (event) => setForm((current) => ({ ...current, [key]: event.target.value }));
  const save = async (event) => {
    event.preventDefault(); setSaving(true); setError(''); setNotice('');
    try { const { data } = await api.put('/api/me/profile', form); setProfile(data || { ...profile, ...form }); setNotice('Profile updated.'); }
    catch (reason) { setError(apiErrorMessage(reason, 'Your profile could not be updated.')); }
    finally { setSaving(false); }
  };
  const changePassword = async (event) => {
    event.preventDefault(); setPasswordError(''); setPasswordNotice('');
    if (!passwords.current) { setPasswordError('Enter your current password.'); return; }
    const validation = validateNewPassword(passwords.current, passwords.next, passwords.confirm);
    if (validation) { setPasswordError(validation); return; }
    setPasswordBusy(true);
    try { await changeEmailPassword(passwords.current, passwords.next); setPasswords({ current: '', next: '', confirm: '' }); setPasswordNotice('Your password was updated.'); }
    catch (reason) { setPasswordError(friendlyPasswordError(reason)); }
    finally { setPasswordBusy(false); }
  };

  if (loading) return <div role="status" className="py-12 text-sm text-slate-500">Loading profile…</div>;
  return <section>
    <div className="mb-7"><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Your account</p><h1 className="mt-2 text-2xl font-semibold tracking-tight text-ink sm:text-3xl">Profile</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Keep your contact details and sign-in security up to date.</p></div>
    {error && <div role="alert" className="mb-5 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">{error}</div>}
    <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.2fr)_minmax(300px,.8fr)]">
      <section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8">
        <div className="mb-6 flex items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-xl bg-teal-50 text-brand"><UserRound size={21} /></span><div><h2 className="font-semibold">Personal details</h2><p className="text-xs text-slate-500">Role: {prettyRole(session?.role)}</p></div></div>
        {notice && <p role="status" className="mb-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
        <dl className="mb-5 grid gap-3 rounded-2xl bg-slate-50 p-4 sm:grid-cols-2"><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Email</dt><dd className="mt-1 flex items-center gap-2 break-all text-sm text-slate-700"><Mail size={14} className="shrink-0 text-slate-400" />{profile?.email || firebaseUser?.email || session?.email || 'Not available'}</dd></div><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Member since</dt><dd className="mt-1 text-sm text-slate-700">{displayDate(profile?.createdAt || profile?.accountCreatedAt || firebaseUser?.metadata?.creationTime)}</dd></div></dl>
        <form onSubmit={save} className="space-y-4"><Field label="Full name" required maxLength={160} value={form.fullName} onChange={update('fullName')} /><Field label="Mobile number" type="tel" maxLength={32} value={form.mobileNumber} onChange={update('mobileNumber')} /><label className="block text-sm font-medium text-slate-700">Address<textarea rows={3} maxLength={500} value={form.address} onChange={update('address')} className={`${inputClass} py-3`} /></label><button disabled={saving} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-teal-700 disabled:opacity-60"><Save size={16} />{saving ? 'Saving…' : 'Save profile'}</button></form>
      </section>
      <section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><h2 className="font-semibold">Change password</h2><p className="mt-2 text-sm leading-6 text-slate-500">Re-enter your current password before setting a new one.</p>{!isEmailPasswordUser(firebaseUser) ? <p className="mt-5 rounded-2xl border border-sky-100 bg-sky-50 p-4 text-sm leading-6 text-sky-900">{GOOGLE_ONLY_PASSWORD_MESSAGE}</p> : <>{passwordError && <p role="alert" className="mt-5 rounded-xl bg-rose-50 p-3 text-sm text-rose-800">{passwordError}</p>}{passwordNotice && <p role="status" className="mt-5 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{passwordNotice}</p>}<form onSubmit={changePassword} className="mt-5 space-y-4"><Field label="Current password" type="password" autoComplete="current-password" value={passwords.current} onChange={(e) => setPasswords((v) => ({ ...v, current: e.target.value }))} /><Field label="New password" type="password" autoComplete="new-password" value={passwords.next} onChange={(e) => setPasswords((v) => ({ ...v, next: e.target.value }))} /><p className="-mt-2 text-xs text-slate-500">At least 8 characters with one letter and one number.</p><Field label="Confirm new password" type="password" autoComplete="new-password" value={passwords.confirm} onChange={(e) => setPasswords((v) => ({ ...v, confirm: e.target.value }))} /><button disabled={passwordBusy} className="min-h-11 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-teal-700 disabled:opacity-60">{passwordBusy ? 'Updating…' : 'Change password'}</button></form></>}</section>
    </div>
  </section>;
}
