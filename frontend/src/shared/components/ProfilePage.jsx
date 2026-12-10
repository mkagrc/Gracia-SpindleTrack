import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  BadgeCheck, Camera, Check, Clock3, Eye, EyeOff, KeyRound, LoaderCircle, Mail, MapPin, Phone, Save, ShieldAlert,
  ShieldCheck, Trash2, UserRound, UserX, X,
} from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import { getMyAccountRequest, submitAccountRequest } from '@shared/services/accountRequests.js';
import { accountRequestMessage, isRecentLogin, requestStatusLabel, requestTypeLabel } from '@shared/utils/accountRequest.js';
import Toast from '@shared/components/Toast.jsx';
import { Card } from '@shared/components/BentoUI.jsx';
import {
  GOOGLE_ONLY_PASSWORD_MESSAGE,
  friendlyPasswordError,
  isEmailPasswordUser,
  validateNewPassword,
} from '@shared/services/passwordAuth.js';
import AddressPicker from '@shared/components/AddressPicker.jsx';
import ImageCropModal from '@shared/components/ImageCropModal.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import { deleteProfilePhoto, uploadProfilePhoto } from '@shared/services/profilePhotoService.js';
import { validateProfilePhotoFile } from '@shared/utils/profilePhoto.js';
import { validateProfileDraft } from '@shared/utils/profileDraft.js';
import { normalizePhilippineMobile } from '@shared/utils/philippineMobile.js';
import { buildViewOnMapUrl } from '@shared/utils/maps.js';
import { isValidPhCoordinate } from '@shared/utils/philippines.js';

const inputClass = 'field-input mt-1.5';
const prettyRole = (role) =>
  (role || 'Account').replaceAll('_', ' ').replace(/\b\w/g, (l) => l.toUpperCase());
const displayDate = (value) =>
  value
    ? new Intl.DateTimeFormat('en-PH', { dateStyle: 'long' }).format(new Date(value))
    : 'Not available';
const displayDateTime = (value) => {
  if (!value) return 'Not available';
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime())
    ? 'Not available'
    : new Intl.DateTimeFormat('en-PH', { dateStyle: 'medium', timeStyle: 'short' }).format(parsed);
};
const initialOf = (value) => (value || 'A').trim().charAt(0).toUpperCase();

const ROLE_EYEBROW = {
  PLATFORM_ADMIN: 'Platform administration',
  OWNER: 'Owner workspace',
  STAFF: 'Staff workspace',
  CUSTOMER: 'Customer account',
};

function Field({ label, value, onChange, ...props }) {
  return (
    <label className="block text-sm font-medium text-slate-700">
      {label}
      <input value={value} onChange={onChange} className={inputClass} {...props} />
    </label>
  );
}

function passwordChecks(value) {
  const password = String(value || '');
  return [
    { key: 'length', label: 'At least 8 characters', ok: password.length >= 8 },
    { key: 'upper', label: 'One uppercase letter', ok: /[A-Z]/.test(password) },
    { key: 'number', label: 'One number', ok: /\d/.test(password) },
    { key: 'symbol', label: 'One symbol', ok: /[^A-Za-z0-9]/.test(password) },
  ];
}

function PasswordField({ id, label, value, onChange, autoComplete, visible, onToggle }) {
  return (
    <label className="block text-sm font-medium text-slate-700" htmlFor={id}>
      {label}
      <span className="relative mt-1.5 block">
        <input
          id={id}
          type={visible ? 'text' : 'password'}
          value={value}
          onChange={onChange}
          autoComplete={autoComplete}
          className="field-input pr-11"
        />
        <button
          type="button"
          onClick={onToggle}
          aria-label={visible ? `Hide ${label.toLowerCase()}` : `Show ${label.toLowerCase()}`}
          aria-pressed={visible}
          className="absolute right-1 top-1/2 grid h-9 w-9 -translate-y-1/2 place-items-center rounded-lg text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
        >
          {visible ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
        </button>
      </span>
    </label>
  );
}

// ── Change-password modal ─────────────────────────────────────────────────────
function ChangePasswordModal({ firebaseUser, onClose, onSuccess }) {
  const { changeEmailPassword, sendPasswordResetLink } = useAuth();
  const dialogRef = useRef(null);
  const [passwords, setPasswords] = useState({ current: '', next: '', confirm: '' });
  const [visible, setVisible] = useState({ current: false, next: false, confirm: false });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [resetBusy, setResetBusy] = useState(false);
  const [resetError, setResetError] = useState('');
  const [resetMessage, setResetMessage] = useState('');

  const googleOnly = !isEmailPasswordUser(firebaseUser);
  const checks = passwordChecks(passwords.next);
  const passed = checks.filter((item) => item.ok).length;
  const strength = passed <= 1 ? 'Weak' : passed < 4 ? 'Fair' : 'Strong';
  const matches = passwords.confirm.length > 0 && passwords.next === passwords.confirm;
  const valid = !googleOnly
    && passwords.current.length > 0
    && passed === 4
    && matches;

  const set = (key) => (event) => setPasswords((value) => ({ ...value, [key]: event.target.value }));
  const toggle = (key) => () => setVisible((value) => ({ ...value, [key]: !value[key] }));
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  useEffect(() => {
    const previous = document.activeElement;
    const node = dialogRef.current;
    const focusables = () => Array.from(
      node?.querySelectorAll('button, input, [href], select, textarea, [tabindex]:not([tabindex="-1"])') || [],
    ).filter((element) => !element.disabled);
    focusables()[0]?.focus();
    const onKey = (event) => {
      if (event.key === 'Escape') { event.preventDefault(); onCloseRef.current(); return; }
      if (event.key !== 'Tab') return;
      const items = focusables();
      if (!items.length) return;
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
      else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      previous?.focus?.();
    };
  }, []);

  const submit = async (event) => {
    event.preventDefault();
    if (!passwords.current) { setError('Enter your current password.'); return; }
    const validation = validateNewPassword(passwords.current, passwords.next, passwords.confirm);
    if (validation) { setError(validation); return; }
    if (passed !== 4) { setError('Meet every password requirement before continuing.'); return; }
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
    <div
      className="profile-modal-backdrop"
      onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}
    >
      <div ref={dialogRef} role="dialog" aria-modal="true" aria-labelledby="change-password-title" className="profile-modal">
        <div className="profile-modal-head">
          <span className="profile-modal-icon" aria-hidden="true"><KeyRound size={19} /></span>
          <div className="min-w-0 flex-1">
            <h2 id="change-password-title" className="text-lg font-bold text-[#0A1F3C]">Change password</h2>
            <p className="mt-0.5 text-xs leading-5 text-slate-500">Update the password used to sign in to SpindleTrack.</p>
          </div>
          <button type="button" onClick={onClose} aria-label="Close change password dialog" className="grid h-9 w-9 shrink-0 place-items-center rounded-lg text-slate-400 transition hover:bg-slate-100 hover:text-slate-600">
            <X size={18} aria-hidden="true" />
          </button>
        </div>

        {googleOnly ? (
          <div className="profile-modal-body space-y-4">
            <p className="rounded-2xl border border-sky-100 bg-sky-50 p-4 text-sm leading-6 text-sky-900">{GOOGLE_ONLY_PASSWORD_MESSAGE}</p>
            <button type="button" onClick={sendSetPasswordLink} disabled={resetBusy} className="btn-secondary min-h-11 w-full">
              <Mail size={16} aria-hidden="true" />
              {resetBusy ? 'Sending…' : 'Send set-password email'}
            </button>
            {resetMessage && <p role="status" className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{resetMessage}</p>}
            {resetError && <p role="alert" className="rounded-xl bg-rose-50 p-3 text-sm text-rose-800">{resetError}</p>}
          </div>
        ) : (
          <form id="change-password-form" onSubmit={submit} className="profile-modal-body space-y-4">
            {error && <p role="alert" className="rounded-xl bg-rose-50 p-3 text-sm text-rose-800">{error}</p>}
            <PasswordField id="current-password" label="Current password" value={passwords.current} onChange={set('current')} autoComplete="current-password" visible={visible.current} onToggle={toggle('current')} />
            <PasswordField id="new-password" label="New password" value={passwords.next} onChange={set('next')} autoComplete="new-password" visible={visible.next} onToggle={toggle('next')} />

            <div>
              <div className="flex items-center justify-between text-xs font-semibold">
                <span className="text-slate-500">Password strength</span>
                <span className={strength === 'Strong' ? 'text-emerald-700' : strength === 'Fair' ? 'text-amber-700' : 'text-rose-700'} aria-live="polite">{strength}</span>
              </div>
              <div className="profile-strength-track mt-1.5" role="presentation">
                <span className={`profile-strength-fill is-${strength.toLowerCase()}`} style={{ width: `${(passed / 4) * 100}%` }} />
              </div>
              <ul className="mt-2.5 grid gap-1.5 sm:grid-cols-2">
                {checks.map((item) => (
                  <li key={item.key} className={`profile-check ${item.ok ? 'is-met' : ''}`}>
                    <Check size={13} aria-hidden="true" />{item.label}
                  </li>
                ))}
                <li className={`profile-check ${matches ? 'is-met' : ''}`}><Check size={13} aria-hidden="true" />Passwords match</li>
              </ul>
            </div>

            <PasswordField id="confirm-password" label="Confirm new password" value={passwords.confirm} onChange={set('confirm')} autoComplete="new-password" visible={visible.confirm} onToggle={toggle('confirm')} />
          </form>
        )}

        <div className="profile-modal-footer">
          <button type="button" onClick={onClose} className="btn-secondary min-h-11 px-4 text-sm">Cancel</button>
          {!googleOnly && (
            <button type="submit" form="change-password-form" disabled={!valid || busy} className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#0A1F3C] px-5 text-sm font-semibold text-white transition hover:bg-[#123A6B] disabled:cursor-not-allowed disabled:opacity-50">
              {busy ? <><LoaderCircle size={16} className="animate-spin" aria-hidden="true" />Updating…</> : 'Update password'}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}

// ── Account deactivation / deletion request dialog ────────────────────────────
function AccountRequestDialog({ type, emailPassword, recentLogin, onCancel, onSubmit }) {
  const [reason, setReason] = useState('');
  const [password, setPassword] = useState('');
  const [visible, setVisible] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const needsPassword = type === 'DELETE' && emailPassword;
  const needsRecentLogin = type === 'DELETE' && !emailPassword;
  const blocked = needsRecentLogin && !recentLogin;

  const submit = async (event) => {
    event.preventDefault();
    if (blocked) {
      setError('For your security, sign out and sign in again before deleting your account.');
      return;
    }
    if (needsPassword && !password) {
      setError('Enter your password to continue.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await onSubmit({ type, reason: reason.trim() || null, password: password || null });
    } catch (failure) {
      setError(apiErrorMessage(failure, 'The account request could not be submitted.'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div
      className="profile-modal-backdrop"
      onMouseDown={(event) => { if (!busy && event.target === event.currentTarget) onCancel(); }}
    >
      <form
        onSubmit={submit}
        role="dialog"
        aria-modal="true"
        aria-labelledby="account-request-title"
        className="profile-modal"
      >
        <div className="profile-modal-head">
          <span className="profile-modal-icon" aria-hidden="true"><ShieldAlert size={19} /></span>
          <div className="min-w-0 flex-1">
            <h2 id="account-request-title" className="text-lg font-bold text-[#0A1F3C]">
              {type === 'DELETE' ? 'Request account deletion' : 'Request deactivation'}
            </h2>
            <p className="mt-0.5 text-xs leading-5 text-slate-500">A platform administrator reviews every request.</p>
          </div>
          <button type="button" onClick={onCancel} disabled={busy} aria-label="Close account request dialog" className="grid h-9 w-9 shrink-0 place-items-center rounded-lg text-slate-400 transition hover:bg-slate-100 hover:text-slate-600">
            <X size={18} aria-hidden="true" />
          </button>
        </div>

        <div className="profile-modal-body space-y-4">
          <p className="rounded-2xl border border-rose-100 bg-rose-50 p-4 text-sm leading-6 text-rose-900">{accountRequestMessage(type)}</p>
          {needsPassword && (
            <PasswordField
              id="deletion-password"
              label="Confirm your password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="current-password"
              visible={visible}
              onToggle={() => setVisible((current) => !current)}
            />
          )}
          {needsRecentLogin && !recentLogin && (
            <p role="alert" className="rounded-xl bg-amber-50 p-3 text-sm text-amber-900">You signed in a while ago. Sign out and sign in again, then retry the deletion request.</p>
          )}
          {needsRecentLogin && recentLogin && (
            <p className="text-xs text-slate-500">You signed in recently, so no password re-entry is needed.</p>
          )}
          <label className="block text-sm font-medium text-slate-700">
            Reason (optional)
            <textarea
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              maxLength={500}
              rows={3}
              placeholder="Tell the administrator why you are leaving…"
              className="field-input mt-1.5"
            />
            <span className="mt-1 block text-right text-xs text-slate-500">{reason.length}/500</span>
          </label>
          {error && <p role="alert" className="rounded-xl bg-rose-50 p-3 text-sm text-rose-800">{error}</p>}
        </div>

        <div className="profile-modal-footer">
          <button type="button" onClick={onCancel} disabled={busy} className="btn-secondary min-h-11 px-4 text-sm">Cancel</button>
          <button
            type="submit"
            disabled={busy || blocked}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-rose-600 px-5 text-sm font-semibold text-white transition hover:bg-rose-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {busy && <LoaderCircle size={16} className="animate-spin" aria-hidden="true" />}
            {busy ? 'Submitting…' : 'Submit request'}
          </button>
        </div>
      </form>
    </div>
  );
}

// ── Main page ─────────────────────────────────────────────────────────────────
export default function ProfilePage() {
  const { session, firebaseUser, syncSession, reauthenticateAccount } = useAuth();
  const [searchParams] = useSearchParams();
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({
    fullName: '', mobileNumber: '', address: '', latitude: null, longitude: null,
  });
  const [editing, setEditing] = useState(false);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [toast, setToast] = useState(null);
  const [passwordOpen, setPasswordOpen] = useState(false);
  const [stats, setStats] = useState(null);
  const [photoBusy, setPhotoBusy] = useState(false);
  const [photoError, setPhotoError] = useState('');
  const [cropSrc, setCropSrc] = useState('');
  const [cropName, setCropName] = useState('');
  const [removePhotoOpen, setRemovePhotoOpen] = useState(false);
  const [accountRequest, setAccountRequest] = useState(null);
  const [requestType, setRequestType] = useState(null);
  const photoInputRef = useRef(null);

  const changePasswordRequested = searchParams.get('changePassword') === '1';
  const isAdmin = session?.role === 'PLATFORM_ADMIN';

  useEffect(() => {
    if (changePasswordRequested) setPasswordOpen(true);
  }, [changePasswordRequested]);

  useEffect(() => {
    if (!isAdmin) return undefined;
    let active = true;
    const load = async () => {
      try {
        const [shopsResponse, usersResponse] = await Promise.all([
          api.get('/api/admin/shops', { params: { page: 0 } }),
          api.get('/api/admin/users', { params: { page: 0 } }),
        ]);
        const first = shopsResponse.data || {};
        let shops = Array.isArray(first.content) ? first.content : [];
        const size = first.size || 20;
        const total = first.totalElements || shops.length;
        const pages = Math.min(25, Math.max(1, Math.ceil(total / size)));
        if (pages > 1) {
          const rest = await Promise.all(Array.from({ length: pages - 1 }, (_, index) => (
            api.get('/api/admin/shops', { params: { page: index + 1 } })
              .then(({ data }) => (Array.isArray(data?.content) ? data.content : []))
              .catch(() => [])
          )));
          shops = [...shops, ...rest.flat()];
        }
        if (!active) return;
        setStats({
          shops: total,
          users: usersResponse.data?.totalElements || 0,
          orders: shops.reduce((sum, shop) => sum + (Number(shop.orderCount) || 0), 0),
        });
      } catch {
        if (active) setStats(null);
      }
    };
    void load();
    return () => { active = false; };
  }, [isAdmin]);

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
          latitude: data?.latitude ?? null,
          longitude: data?.longitude ?? null,
        });
      })
      .catch((reason) => {
        if (active) setError(apiErrorMessage(reason, 'Your profile could not be loaded.'));
      })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [session?.fullName]);

  useEffect(() => {
    let active = true;
    getMyAccountRequest()
      .then((data) => { if (active) setAccountRequest(data); })
      .catch(() => {});
    return () => { active = false; };
  }, []);

  const submitAccountRequestForm = async ({ type, reason, password }) => {
    if (type === 'DELETE' && password) await reauthenticateAccount(password);
    const created = await submitAccountRequest({ type, reason });
    setAccountRequest(created);
    setRequestType(null);
    setToast({
      type: 'success',
      message: type === 'DELETE'
        ? 'Deletion request submitted. A platform administrator will review it.'
        : 'Deactivation request submitted. A platform administrator will review it.',
    });
  };

  const update = (key) => (e) => setForm((cur) => ({ ...cur, [key]: e.target.value }));

  const save = async (e) => {
    e.preventDefault();
    const fullName = form.fullName.trim();
    const address = form.address.trim();
    const mobileNumber = form.mobileNumber.trim() ? normalizePhilippineMobile(form.mobileNumber) : '';
    const validation = validateProfileDraft({
      fullName, mobileNumber, address, latitude: form.latitude, longitude: form.longitude,
    });
    if (validation) { setError(validation); return; }
    setSaving(true); setError('');
    try {
      const { data } = await api.put('/api/me/profile', {
        fullName, mobileNumber, address, latitude: form.latitude, longitude: form.longitude,
      });
      const saved = {
        fullName: data?.fullName || fullName,
        mobileNumber: data?.mobileNumber ?? mobileNumber,
        address: data?.address ?? address,
        latitude: data?.latitude ?? form.latitude,
        longitude: data?.longitude ?? form.longitude,
      };
      setForm(saved);
      setProfile(data || { ...profile, ...saved });
      setEditing(false);
      if (firebaseUser) {
        try { await syncSession(firebaseUser); } catch { /* the saved profile still stands */ }
      }
      setToast({ type: 'success', message: 'Profile updated.' });
    } catch (reason) {
      setError(apiErrorMessage(reason, 'Your profile could not be updated.'));
    } finally {
      setSaving(false);
    }
  };

  const cancelEdit = () => {
    setForm({
      fullName: profile?.fullName || profile?.name || session?.fullName || '',
      mobileNumber: profile?.mobileNumber || profile?.phone || '',
      address: profile?.address || '',
      latitude: profile?.latitude ?? null,
      longitude: profile?.longitude ?? null,
    });
    setEditing(false);
  };

  const pickPhoto = () => photoInputRef.current?.click();

  const onFilePicked = (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    const validation = validateProfilePhotoFile(file);
    if (validation) { setPhotoError(validation); return; }
    setPhotoError('');
    setCropName(file.name);
    setCropSrc(URL.createObjectURL(file));
  };

  const closeCrop = () => {
    setCropSrc((current) => {
      if (current) URL.revokeObjectURL(current);
      return '';
    });
    setCropName('');
  };

  const applyCrop = async (blob) => {
    closeCrop();
    if (!firebaseUser) return;
    setPhotoBusy(true); setPhotoError('');
    try {
      const photoUrl = await uploadProfilePhoto(firebaseUser.uid, blob);
      const { data } = await api.put('/api/me/profile/photo', { photoUrl });
      setProfile((current) => ({ ...(current || {}), ...(data || {}), photoUrl: data?.photoUrl || photoUrl }));
      try { await syncSession(firebaseUser); } catch { /* the saved photo still stands */ }
      setToast({ type: 'success', message: 'Profile picture updated.' });
    } catch (reason) {
      setPhotoError(apiErrorMessage(reason, 'The profile picture could not be saved.'));
    } finally {
      setPhotoBusy(false);
    }
  };

  const removePhoto = async () => {
    if (!firebaseUser) return;
    setPhotoBusy(true); setPhotoError('');
    try {
      await deleteProfilePhoto(firebaseUser.uid);
      const { data } = await api.delete('/api/me/profile/photo');
      setProfile((current) => ({ ...(current || {}), ...(data || {}), photoUrl: data?.photoUrl ?? null }));
      try { await syncSession(firebaseUser); } catch { /* the cleared photo still stands */ }
      setRemovePhotoOpen(false);
      setToast({ type: 'success', message: 'Profile picture removed.' });
    } catch (reason) {
      const message = apiErrorMessage(reason, 'The profile picture could not be removed.');
      setPhotoError(message);
      throw new Error(message);
    } finally {
      setPhotoBusy(false);
    }
  };

  if (loading) return <div role="status" className="py-12 text-sm text-slate-500">Loading profile…</div>;

  const displayName = form.fullName || profile?.fullName || session?.fullName || '';
  const photoUrl = profile?.photoUrl || session?.photoUrl || null;
  const pinSaved = isValidPhCoordinate(form.latitude, form.longitude);
  const pinUrl = pinSaved
    ? buildViewOnMapUrl({ latitude: form.latitude, longitude: form.longitude })
    : '';
  const email = profile?.email || firebaseUser?.email || session?.email || 'Not available';
  const role = session?.role;
  const emailVerified = firebaseUser?.emailVerified;
  const lastSignIn = firebaseUser?.metadata?.lastSignInTime;
  const recentlySignedIn = isRecentLogin(lastSignIn);

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
      <input
        ref={photoInputRef}
        type="file"
        accept="image/jpeg,image/png,image/webp"
        className="sr-only"
        aria-label="Choose profile picture"
        onChange={onFilePicked}
      />

      <section className="profile-banner mb-4">
        <div className="flex flex-wrap items-center gap-4">
          <div className="flex flex-col items-center gap-2">
            <span className="profile-avatar" aria-hidden="true">
              {photoUrl ? <img src={photoUrl} alt="" /> : initialOf(displayName)}
            </span>
            <div className="flex flex-wrap justify-center gap-1.5">
              <button
                type="button"
                onClick={pickPhoto}
                disabled={photoBusy}
                className="inline-flex min-h-8 items-center gap-1.5 rounded-full bg-white/15 px-3 text-[11px] font-semibold text-white backdrop-blur transition hover:bg-white/25 disabled:opacity-60"
              >
                {photoBusy ? <LoaderCircle size={13} className="animate-spin" aria-hidden="true" /> : <Camera size={13} aria-hidden="true" />}
                {photoUrl ? 'Replace' : 'Add photo'}
              </button>
              {photoUrl && (
                <button
                  type="button"
                  onClick={() => setRemovePhotoOpen(true)}
                  disabled={photoBusy}
                  className="inline-flex min-h-8 items-center gap-1.5 rounded-full bg-white/10 px-3 text-[11px] font-semibold text-white/90 backdrop-blur transition hover:bg-rose-500/40 disabled:opacity-60"
                >
                  <Trash2 size={13} aria-hidden="true" />Remove
                </button>
              )}
            </div>
          </div>
          <div className="min-w-0 flex-1">
            <p className="text-[11px] font-bold uppercase tracking-[0.16em] text-cyan-200">{ROLE_EYEBROW[role] || 'Your account'}</p>
            <h1 className="mt-1 truncate text-2xl font-extrabold text-white sm:text-3xl">{displayName || 'Your profile'}</h1>
            <div className="mt-2 flex flex-wrap gap-2">
              <span className="profile-pill">{prettyRole(role)}</span>
              <span className="profile-pill"><span className="h-2 w-2 rounded-full bg-emerald-400" aria-hidden="true" />Active</span>
            </div>
          </div>
        </div>

        {isAdmin && (
          <div className="mt-5 grid grid-cols-3 gap-3">
            {[
              { label: 'Shops', value: stats?.shops },
              { label: 'Users', value: stats?.users },
              { label: 'Orders', value: stats?.orders },
            ].map((item) => (
              <div key={item.label} className="profile-stat-glass">
                <p className="text-[10px] font-bold uppercase tracking-[0.14em] text-cyan-100">{item.label}</p>
                <p className="mt-1 text-xl font-extrabold tabular-nums text-white sm:text-2xl">{item.value == null ? '\u2014' : item.value.toLocaleString()}</p>
              </div>
            ))}
          </div>
        )}
      </section>

      {error && (
        <div role="alert" className="mb-4 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">{error}</div>
      )}
      {photoError && (
        <div role="alert" className="mb-4 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">{photoError}</div>
      )}

      <div className="grid gap-4 xl:grid-cols-[minmax(0,1.6fr)_minmax(0,1fr)]">
        <Card>
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2"><UserRound size={18} className="text-cyan-700" aria-hidden="true" /><h2 className="card-title">Personal details</h2></div>
            {editing && <span className="text-xs font-semibold text-cyan-800">Editing</span>}
          </div>

          {editing ? (
            <form onSubmit={save} className="mt-5 space-y-4">
              <Field label="Full name" required maxLength={160} value={form.fullName} onChange={update('fullName')} />
              <div>
                <Field label="Mobile number" type="tel" inputMode="tel" maxLength={32} placeholder="09171234567" value={form.mobileNumber} onChange={update('mobileNumber')} />
                <p className="mt-1 text-xs text-slate-500">Philippine mobile format, e.g. 09171234567.</p>
              </div>
              <AddressPicker
                address={form.address}
                latitude={form.latitude}
                longitude={form.longitude}
                onAddressChange={(value) => setForm((current) => ({ ...current, address: value }))}
                onLocationChange={(lat, lng) => setForm((current) => ({ ...current, latitude: lat, longitude: lng }))}
              />
              <div className="flex flex-wrap gap-2 border-t border-[#EEF3F9] pt-5">
                <button type="button" onClick={cancelEdit} disabled={saving} className="btn-secondary min-h-11 px-4 text-sm">Cancel</button>
                <button type="submit" disabled={saving} className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#0A1F3C] px-5 text-sm font-semibold text-white transition hover:bg-[#123A6B] disabled:opacity-50">
                  <Save size={16} aria-hidden="true" />{saving ? 'Saving…' : 'Save changes'}
                </button>
              </div>
            </form>
          ) : (
            <>
              <dl className="mt-5 grid gap-3 sm:grid-cols-2">
                <div className="profile-tile">
                  <span className="profile-tile-icon" aria-hidden="true"><UserRound size={15} /></span>
                  <div className="min-w-0"><dt className="profile-tile-label">Full name</dt><dd className="mt-0.5 break-words text-sm font-semibold text-ink">{displayName || 'Not set'}</dd></div>
                </div>
                <div className="profile-tile">
                  <span className="profile-tile-icon" aria-hidden="true"><Mail size={15} /></span>
                  <div className="min-w-0"><dt className="profile-tile-label">Email</dt><dd className="mt-0.5 flex flex-wrap items-center gap-1.5 break-all text-sm font-semibold text-ink">{email}{emailVerified && <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[10.5px] font-bold text-emerald-800"><BadgeCheck size={12} aria-hidden="true" />Verified</span>}</dd></div>
                </div>
                <div className="profile-tile">
                  <span className="profile-tile-icon" aria-hidden="true"><ShieldCheck size={15} /></span>
                  <div className="min-w-0"><dt className="profile-tile-label">Role</dt><dd className="mt-0.5 text-sm font-semibold text-ink">{prettyRole(role)}</dd></div>
                </div>
                <div className="profile-tile">
                  <span className="profile-tile-icon" aria-hidden="true"><Phone size={15} /></span>
                  <div className="min-w-0"><dt className="profile-tile-label">Mobile</dt><dd className="mt-0.5 text-sm font-semibold text-ink">{form.mobileNumber || 'Not set'}</dd></div>
                </div>
                <div className="profile-tile sm:col-span-2">
                  <span className="profile-tile-icon" aria-hidden="true"><MapPin size={15} /></span>
                  <div className="min-w-0">
                    <dt className="profile-tile-label">Address</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-ink">{form.address || 'Not set'}</dd>
                    <dd className="mt-1 text-xs text-slate-500">
                      {pinSaved
                        ? <a href={pinUrl} target="_blank" rel="noopener noreferrer" className="font-semibold text-brand">Pin saved · View on map</a>
                        : 'No pin set'}
                    </dd>
                  </div>
                </div>
                <div className="profile-tile sm:col-span-2">
                  <span className="profile-tile-icon" aria-hidden="true"><Clock3 size={15} /></span>
                  <div className="min-w-0"><dt className="profile-tile-label">Member since</dt><dd className="mt-0.5 text-sm font-semibold text-ink">{displayDate(profile?.createdAt || profile?.accountCreatedAt || firebaseUser?.metadata?.creationTime)}</dd></div>
                </div>
              </dl>
              <div className="mt-6 flex flex-wrap gap-2 border-t border-[#EEF3F9] pt-5">
                <button type="button" onClick={() => setEditing(true)} className="btn-secondary min-h-11 px-4 text-sm">Edit details</button>
                <button type="button" onClick={() => setPasswordOpen(true)} className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#0A1F3C] px-5 text-sm font-semibold text-white transition hover:bg-[#123A6B]">
                  <KeyRound size={16} aria-hidden="true" />Change password
                </button>
              </div>
            </>
          )}
        </Card>

        <div className="space-y-4">
          <Card>
            <h2 className="card-title">Account summary</h2>
            <ul className="mt-4 space-y-3.5">
              <li className="flex items-center justify-between gap-3">
                <span className="flex items-center gap-2 text-sm text-slate-600"><BadgeCheck size={16} className="text-emerald-600" aria-hidden="true" />Status</span>
                <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-800"><span className="h-1.5 w-1.5 rounded-full bg-emerald-500" aria-hidden="true" />Active</span>
              </li>
              <li className="flex items-center justify-between gap-3">
                <span className="flex items-center gap-2 text-sm text-slate-600"><Mail size={16} className="text-cyan-700" aria-hidden="true" />Email verified</span>
                <span className={`text-xs font-semibold ${emailVerified ? 'text-emerald-700' : 'text-amber-700'}`}>{emailVerified ? 'Verified' : 'Not verified'}</span>
              </li>
              <li className="flex items-center justify-between gap-3">
                <span className="flex items-center gap-2 text-sm text-slate-600"><Clock3 size={16} className="text-slate-500" aria-hidden="true" />Last sign-in</span>
                <span className="text-right text-xs font-medium text-slate-600">{displayDateTime(lastSignIn)}</span>
              </li>
            </ul>
          </Card>

          <Card>
            <h2 className="card-title">Account actions</h2>
            {accountRequest?.status === 'PENDING' ? (
              <div className="mt-4 rounded-2xl border border-amber-200 bg-amber-50 p-4 text-sm leading-6 text-amber-900">
                <p className="font-semibold">{requestTypeLabel(accountRequest.type)} request pending</p>
                <p className="mt-1">Submitted {displayDateTime(accountRequest.createdAt)}. A platform administrator will review it.</p>
              </div>
            ) : (
              <>
                {accountRequest && (
                  <p className="mt-3 text-xs text-slate-500">
                    Your last request was {requestStatusLabel(accountRequest.status).toLowerCase()} on {displayDateTime(accountRequest.decidedAt)}.
                  </p>
                )}
                <p className="mt-3 text-xs leading-5 text-slate-500">
                  Deactivate to disable sign-in temporarily, or request permanent deletion of your account.
                </p>
                <div className="mt-4 flex flex-col gap-2">
                  <button type="button" onClick={() => setRequestType('DEACTIVATE')} className="btn-secondary min-h-11 justify-center text-sm">
                    <ShieldAlert size={16} aria-hidden="true" />Request deactivation
                  </button>
                  <button
                    type="button"
                    onClick={() => setRequestType('DELETE')}
                    className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-rose-200 bg-white px-4 text-sm font-semibold text-rose-700 transition hover:bg-rose-50"
                  >
                    <UserX size={16} aria-hidden="true" />Request account deletion
                  </button>
                </div>
              </>
            )}
          </Card>

          {isAdmin && (
            <section className="profile-access-card">
              <p className="text-[11px] font-bold uppercase tracking-[0.16em] text-cyan-200">Admin access</p>
              <p className="mt-1.5 text-sm leading-6 text-white/70">Full platform oversight: approvals, shop profiles, accounts, and ratings.</p>
              <div className="mt-3 flex flex-wrap gap-2">
                {['Approvals', 'Shops', 'Users', 'Ratings'].map((item) => (
                  <span key={item} className="profile-access-chip">{item}</span>
                ))}
              </div>
            </section>
          )}
        </div>
      </div>

      {requestType && (
        <AccountRequestDialog
          key={requestType}
          type={requestType}
          emailPassword={isEmailPasswordUser(firebaseUser)}
          recentLogin={recentlySignedIn}
          onCancel={() => setRequestType(null)}
          onSubmit={submitAccountRequestForm}
        />
      )}

      {passwordOpen && (
        <ChangePasswordModal
          firebaseUser={firebaseUser}
          onClose={() => setPasswordOpen(false)}
          onSuccess={() => {
            setPasswordOpen(false);
            setToast({ type: 'success', message: 'Your password was updated.' });
          }}
        />
      )}

      {cropSrc && (
        <ImageCropModal
          imageSrc={cropSrc}
          fileName={cropName}
          title="Adjust profile picture"
          hint="Drag to reposition, then zoom or rotate. The square is shown as your profile picture."
          onCancel={closeCrop}
          onApply={(blob) => { void applyCrop(blob); }}
        />
      )}

      {removePhotoOpen && (
        <ConfirmDialog
          title="Remove profile picture?"
          message="Your current picture will be removed from your profile and deleted from storage."
          confirmLabel="Remove picture"
          tone="danger"
          loading={photoBusy}
          onConfirm={removePhoto}
          onCancel={() => { if (!photoBusy) setRemovePhotoOpen(false); }}
        />
      )}
    </>
  );
}
