import { Component, lazy, Suspense, useEffect, useRef, useState } from 'react';
import { Link, Navigate, Route, Routes, useLocation, useNavigate, useParams } from 'react-router-dom';
import {
  Activity, ArrowDown, ArrowLeft, ArrowRight, BadgeCheck, Check, ChevronLeft,
  ChevronRight, CircleHelp, ClipboardList, Download, Droplets, FileCheck2, FileText,
  LoaderCircle, Navigation, Package, Search, ShieldCheck,
  ShoppingBag, Store, Upload, UserRound, Users, AlertTriangle, Clock3, MapPin, Phone, Mail,
  Building2, Plus, ImagePlus, Trash2,
} from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import AppShell, { Brand } from './components/AppShell.jsx';
import { Card, EmptyState, HeroCard, PageHeader as PageHeading, StatCard } from './components/BentoUI.jsx';
import {
  RESEND_COOLDOWN_SECONDS,
  VERIFICATION_SENT_MESSAGE,
  VERIFY_BEFORE_SIGNIN_MESSAGE,
  cooldownRemainingSeconds as passwordResetCooldownSeconds,
} from './emailVerificationAuth.js';
import ConfirmDialog from './ConfirmDialog.jsx';
import Toast from './Toast.jsx';
import { AcceptInvitationPage, CustomerInvitationsPage, OwnerStaffPage } from './Step5BPages.jsx';
import { CustomerOrdersPage, NewOrderPage, OrderDetailPage, OrdersListPage, OwnerOrdersPage, StaffOrdersPage } from './OrdersPages.jsx';
import CustomerOrderDetailPage from './CustomerOrderDetailPage.jsx';
import { OwnerAddOnsPage, OwnerServicesAndAddOnsPage } from './OwnerCatalogPages.jsx';
import { OwnerDashboardMetrics, OwnerReportsPage, OwnerUnclaimedPage } from './OwnerOperationsPages.jsx';
import ProfilePage from './ProfilePage.jsx';
import StaffDashboard, { FloatingPanel, StaffCatalogPage } from './StaffDashboard.jsx';
import PublicOrderLookupPage from './PublicOrderLookupPage.jsx';
import PublicShopsPage from './PublicShopsPage.jsx';
import PayPalReturnPage from './PayPalReturnPage.jsx';
import { postAuthDestination, rememberInvitationReturn, takeInvitationReturn } from './invitationReturn.js';
import { nearMeShopTarget, shopSearchTarget } from './welcomeSearch.js';
import { CEBU_MUNICIPALITIES, DEFAULT_PROVINCE } from './cebuMunicipalities.js';

const ShopLocationPickerLazy = lazy(() => import('./ShopLocationPicker.jsx'));
function LocationPickerWrapper(props) {
  return (
    <Suspense fallback={<div className="flex h-[340px] items-center justify-center rounded-xl bg-slate-50 text-sm text-slate-400">Loading map…</div>}>
      <ShopLocationPickerLazy {...props} />
    </Suspense>
  );
}
import { formatAdminOrderCount } from './adminOrderCounts.js';
import { roleMayAccess } from './roleAccess.js';
import { normalizePagedRows, normalizeReadyOrderLists } from './orderPageData.js';
import { publicLayoutMode } from './routeLayout.js';
import { formatDate, formatDateTime, formatPeso } from './formatters.js';
import {
  GOOGLE_ONLY_PASSWORD_MESSAGE,
  PASSWORD_RESET_COOLDOWN_SECONDS,
  PASSWORD_RESET_MESSAGE,
  cooldownRemainingSeconds,
  friendlyPasswordError,
  isEmailPasswordUser,
  validateNewPassword,
  validatePasswordResetEmail,
} from './passwordAuth.js';

const ROLE_HOME = { PLATFORM_ADMIN: '/admin/shops', OWNER: '/owner', STAFF: '/staff', CUSTOMER: '/customer/orders' };
const ROLE_LABEL = { PLATFORM_ADMIN: 'Platform Admin', OWNER: 'Owner', STAFF: 'Staff', CUSTOMER: 'Customer' };
const FILE_LIMIT = 5 * 1024 * 1024;
const ACCEPTED_MIME = new Set(['image/jpeg', 'image/png', 'application/pdf']);
const ACCEPTED_EXT = /\.(jpe?g|png|pdf)$/i;

function homeFor(session) { return ROLE_HOME[session?.role] || '/'; }
function humanRole(role) { return ROLE_LABEL[role] || role?.replaceAll('_', ' ') || 'Account'; }
function dateLabel(value) { return formatDate(value); }
function lastSeenLabel(value) { if (value === null || value === undefined || value === '') return 'No presence recorded'; const formatted = formatDateTime(Number(value)); return formatted === '—' ? 'No presence recorded' : formatted; }
function orderCountLabel(value) { return formatAdminOrderCount(value); }
function prettyStatus(value) { return (value || 'UNKNOWN').replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase()); }

function LoadingState({ label = 'Loading…', compact = false }) {
  return <div className={`flex items-center justify-center gap-3 text-sm text-slate-500 ${compact ? 'py-8' : 'min-h-64 flex-1'}`} role="status"><LoaderCircle size={20} className="animate-spin text-brand" aria-hidden="true" />{label}</div>;
}
function ErrorBanner({ error, onRetry }) {
  if (!error) return null;
  return <div role="alert" className="flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"><span>{error}</span>{onRetry && <button type="button" onClick={onRetry} className="font-semibold underline underline-offset-2">Try again</button>}</div>;
}
function StatusPill({ status }) {
  const kind = status === 'ACTIVE' ? 'badge-success' : status === 'PENDING' ? 'badge-warning' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'badge-danger' : 'badge-neutral';
  return <span className={`badge ${kind}`}>{prettyStatus(status)}</span>;
}
function TextField({ label, value, onChange, ...props }) {
  return <label className="field-label">{label}<input value={value} onChange={onChange} {...props} className="field-input mt-1.5" /></label>;
}
function TextAreaField({ label, value, onChange, ...props }) {
  return <label className="field-label">{label}<textarea value={value} onChange={onChange} {...props} className="field-textarea mt-1.5" /></label>;
}
function MunicipalityFields({ municipality, province, onMunicipalityChange, onProvinceChange }) {
  const options = municipality && !CEBU_MUNICIPALITIES.includes(municipality)
    ? [municipality, ...CEBU_MUNICIPALITIES]
    : CEBU_MUNICIPALITIES;
  return (
    <div className="grid gap-4 sm:grid-cols-2">
      <label className="field-label">
        Municipality / City
        <select
          value={municipality}
          onChange={onMunicipalityChange}
          className="field-input mt-1.5"
        >
          <option value="">Select municipality…</option>
          {options.map((name) => <option key={name} value={name}>{name}</option>)}
        </select>
      </label>
      <TextField
        label="Province"
        maxLength={160}
        placeholder="e.g. Cebu"
        value={province}
        onChange={onProvinceChange}
      />
    </div>
  );
}

function PublicFrame({ children }) {
  return <div className="flex min-h-[100dvh] flex-col bg-canvas"><header className="border-b border-slate-200 bg-white"><div className="mx-auto flex min-h-[68px] max-w-7xl items-center justify-between gap-4 px-5 sm:px-8"><Brand /><Link to="/sign-in" className="inline-flex min-h-10 items-center rounded-xl px-4 text-sm font-semibold text-slate-700 hover:bg-slate-100">Sign in</Link></div></header><div className="flex flex-1 flex-col">{children}</div><footer className="mt-auto border-t border-slate-200 bg-white px-5 py-5 text-center text-xs text-slate-400">SpindleTrack - Multi-shop laundry workspace</footer></div>;
}
function HomePage() {
  const { session } = useAuth();
  const navigate = useNavigate();
  const [municipality, setMunicipality] = useState('');
  if (session) return <Navigate to={homeFor(session)} replace />;
  const findShop = () => navigate(shopSearchTarget(municipality));
  const search = (event) => { event.preventDefault(); findShop(); };
  const steps = [
    { icon: Package, title: '1. Drop off', copy: 'Hand your laundry to a nearby shop.' },
    { icon: Activity, title: '2. Track every stage', copy: 'Follow progress with your order code.' },
    { icon: ShoppingBag, title: '3. Pick up', copy: 'Collect when your order is ready.' },
  ];
  return <PublicFrame><main className="relative flex-1 overflow-hidden">
    <div aria-hidden="true" className="pointer-events-none absolute inset-0 bg-gradient-to-b from-brand-50 via-brand-50/50 to-canvas" />
    <div aria-hidden="true" className="pointer-events-none absolute inset-x-0 top-0 flex justify-center overflow-hidden">
      <svg className="h-[420px] w-[820px] max-w-none text-brand-200/60" viewBox="0 0 820 420" fill="none"><circle cx="410" cy="60" r="300" stroke="currentColor" strokeWidth="1.5" /><circle cx="410" cy="60" r="220" stroke="currentColor" strokeWidth="1.5" strokeDasharray="4 10" /><circle cx="410" cy="60" r="140" stroke="currentColor" strokeWidth="1.5" /></svg>
    </div>
    <div className="relative mx-auto w-full max-w-4xl px-5 py-14 text-center sm:px-8 sm:py-20 lg:py-24">
      <span className="welcome-rise inline-flex items-center gap-2 rounded-full border border-brand-100 bg-white/80 px-3.5 py-1.5 text-xs font-semibold text-brand-800 shadow-sm backdrop-blur"><Droplets size={15} aria-hidden="true" />Laundry tracking, made simple</span>
      <h1 className="welcome-rise welcome-delay-1 mx-auto mt-6 max-w-3xl text-4xl font-semibold leading-[1.08] tracking-tight text-ink sm:text-5xl lg:text-6xl">Spin it. Track it. <span className="text-brand">Wear it.</span></h1>
      <p className="welcome-rise welcome-delay-2 mx-auto mt-5 max-w-xl text-base leading-7 text-slate-600 sm:text-lg">Find a laundry shop near you and follow your order from drop-off to pickup.</p>
      <form onSubmit={search} className="welcome-rise welcome-delay-3 mx-auto mt-9 flex w-full max-w-2xl flex-col gap-3 sm:flex-row">
        <label htmlFor="welcome-municipality" className="sr-only">Municipality or city</label>
        <select id="welcome-municipality" value={municipality} onChange={(event) => setMunicipality(event.target.value)} className="min-h-12 flex-1 rounded-xl border border-slate-200 bg-white px-4 text-sm text-slate-900 outline-none transition placeholder:text-slate-400 focus:border-brand focus:ring-4 focus:ring-brand-light/30">
          <option value="">Select your municipality / city</option>
          {CEBU_MUNICIPALITIES.map((name) => <option key={name} value={name}>{name}</option>)}
        </select>
        <button type="button" onClick={() => navigate(nearMeShopTarget())} className="btn-secondary min-h-12 shrink-0 px-4"><Navigation size={17} aria-hidden="true" />Use my location</button>
      </form>
      <div className="welcome-rise welcome-delay-4 mx-auto mt-4 flex w-full max-w-2xl flex-col justify-center gap-3 sm:flex-row">
        <button type="button" onClick={findShop} className="btn-accent min-h-12 px-6"><Search size={17} aria-hidden="true" />Find a shop</button>
        <Link to="/track-order" className="btn-secondary min-h-12 px-6"><Package size={17} aria-hidden="true" />Track my order</Link>
      </div>
      <p className="welcome-rise welcome-delay-4 mt-3 text-xs leading-5 text-slate-500">Track with your order code, no account needed.</p>
    </div>
    <section aria-label="How SpindleTrack works" className="relative mx-auto w-full max-w-5xl px-5 pb-14 sm:px-8 sm:pb-20">
      <div className="grid gap-3 sm:grid-cols-3 sm:gap-4">
        {steps.map((step, index) => {
          const Icon = step.icon;
          return <div key={step.title} className={`tile-card welcome-rise welcome-delay-${index + 5} flex cursor-default items-start gap-3 p-4 text-left sm:flex-col sm:p-5`}>
            <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-brand-50 text-brand"><Icon size={19} aria-hidden="true" /></span>
            <div><h2 className="text-sm font-semibold text-ink">{step.title}</h2><p className="mt-1 text-xs leading-5 text-slate-500">{step.copy}</p></div>
          </div>;
        })}
      </div>
    </section>
  </main></PublicFrame>;
}
function SignInPage() {
  const navigate = useNavigate(); const location = useLocation();
  const { signInGoogle, signInEmail, createEmailAccount, resendEmailVerification, sessionError, clearSessionError } = useAuth();
  const [mode, setMode] = useState(new URLSearchParams(location.search).get('mode') === 'create' ? 'create' : 'signin'); const [email, setEmail] = useState(''); const [password, setPassword] = useState(''); const [confirm, setConfirm] = useState('');
  const [busy, setBusy] = useState(false); const [error, setError] = useState(''); const [notice, setNotice] = useState('');
  const [needsVerification, setNeedsVerification] = useState(false); const [verifyBusy, setVerifyBusy] = useState(false);
  const [cooldownUntilMs, setCooldownUntilMs] = useState(0);
  const [cooldownLeft, setCooldownLeft] = useState(0);
  useEffect(() => {
    const remaining = cooldownRemainingSeconds(cooldownUntilMs);
    setCooldownLeft(remaining);
    if (remaining <= 0) return undefined;
    const timer = setInterval(() => {
      const next = cooldownRemainingSeconds(cooldownUntilMs);
      setCooldownLeft(next);
      if (next <= 0) clearInterval(timer);
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldownUntilMs]);
  const go = (session) => {
    const target = location.state?.from;
    const fallback = target ? `${target.pathname || '/'}${target.search || ''}${target.hash || ''}` : '';
    const returnPath = takeInvitationReturn() || postAuthDestination(session, fallback);
    navigate(returnPath, { replace: true });
  };
  const resendVerification = async () => {
    if (cooldownLeft > 0 || verifyBusy) return;
    if (!email.trim() || !password) {
      setError('Enter your email and password below, then click Resend verification email.');
      return;
    }
    setVerifyBusy(true); setError(''); setNotice(''); clearSessionError();
    try {
      const result = await resendEmailVerification(email.trim(), password);
      if (result?.alreadyVerified) {
        setNeedsVerification(false);
        setNotice('Your email is already verified. Click Sign in to continue.');
      } else {
        setCooldownUntilMs(Date.now() + RESEND_COOLDOWN_SECONDS * 1000);
        setNotice(VERIFICATION_SENT_MESSAGE);
      }
    } catch (reason) {
      setError(friendly(reason));
    } finally {
      setVerifyBusy(false);
    }
  };
  const friendly = (reason) => {
    const code = reason?.code || '';
    if (code.includes('popup-closed-by-user')) return 'The Google sign-in window was closed before finishing.';
    if (['invalid-credential', 'wrong-password', 'user-not-found'].some((item) => code.includes(item))) return 'Email or password was not recognized.';
    if (code.includes('email-already-in-use')) return 'An account already uses this email. Sign in instead.';
    if (code.includes('weak-password')) return 'Use a password with at least 6 characters.';
    if (code.includes('too-many-requests')) return 'Too many requests. Please wait a moment before trying again.';
    return apiErrorMessage(reason, reason?.message || 'Sign-in could not be completed. Please try again.');
  };
  const doGoogle = async () => { setBusy(true); setError(''); setNeedsVerification(false); clearSessionError(); try { go(await signInGoogle()); } catch (e) { setError(friendly(e)); } finally { setBusy(false); } };
  const doSubmit = async (event) => {
    event.preventDefault(); setBusy(true); setError(''); setNotice(''); clearSessionError();
    try {
      if (mode === 'create') {
        if (password !== confirm) throw new Error('Passwords do not match.');
        await createEmailAccount(email.trim(), password);
        setNeedsVerification(false);
        setMode('signin'); setPassword(''); setConfirm('');
        setNotice(VERIFICATION_SENT_MESSAGE);
      } else {
        setNeedsVerification(false);
        go(await signInEmail(email.trim(), password));
      }
    } catch (e) {
      if (e?.code === 'auth/email-not-verified' || e?.message === VERIFY_BEFORE_SIGNIN_MESSAGE) {
        setNeedsVerification(true);
        setError(VERIFY_BEFORE_SIGNIN_MESSAGE);
      } else {
        setNeedsVerification(false);
        setError(friendly(e));
      }
    } finally { setBusy(false); }
  };
  return <PublicFrame><main className="mx-auto flex w-full max-w-xl flex-1 items-center px-5 py-10"><section className="w-full rounded-3xl border border-slate-100 bg-white p-7 shadow-soft sm:p-10"><div className="mx-auto grid h-14 w-14 place-items-center rounded-2xl bg-brand-50 text-brand"><Droplets size={28} /></div><h1 className="mt-5 text-center text-2xl font-semibold text-ink">{mode === 'create' ? 'Create your account' : 'Welcome back'}</h1><p className="mt-2 text-center text-sm leading-6 text-slate-500">Sign in to your secure shop workspace. Email/password accounts must verify their email.</p><ErrorBanner error={error || sessionError} />{needsVerification && mode === 'signin' && <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5"><span className="text-xs text-amber-900">Need another verification link?</span><button type="button" disabled={verifyBusy || busy || cooldownLeft > 0} onClick={resendVerification} className="min-h-9 rounded-lg border border-amber-300 bg-white px-3 text-xs font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-50">{verifyBusy ? 'Sending\u2026' : cooldownLeft > 0 ? `Resend verification email (${cooldownLeft}s)` : 'Resend verification email'}</button></div>}{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<button type="button" onClick={doGoogle} disabled={busy} className="mt-6 inline-flex min-h-12 w-full items-center justify-center gap-3 rounded-xl border border-slate-200 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60">{busy ? <LoaderCircle size={18} className="animate-spin" /> : <span className="font-bold text-blue-600">G</span>}Continue with Google</button><div className="my-6 flex items-center gap-3 text-[10px] uppercase tracking-widest text-slate-400"><span className="h-px flex-1 bg-slate-200" />or email and password<span className="h-px flex-1 bg-slate-200" /></div><form className="space-y-4" onSubmit={doSubmit}><TextField label="Email address" type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} /><TextField label="Password" type="password" required minLength={6} autoComplete={mode === 'create' ? 'new-password' : 'current-password'} value={password} onChange={(e) => setPassword(e.target.value)} />{mode === 'create' && <TextField label="Confirm password" type="password" required minLength={6} autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />}<button disabled={busy} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Please wait\u2026' : mode === 'create' ? 'Create account and verify email' : 'Sign in'}</button></form>{mode === 'signin' && <Link to="/forgot-password" className="mt-4 block text-center text-sm font-semibold text-brand">Forgot password?</Link>}<p className="mt-5 text-center text-sm text-slate-600">{mode === 'create' ? 'Already have an account?' : 'New to SpindleTrack?'} <button type="button" onClick={() => { setMode(mode === 'create' ? 'signin' : 'create'); setError(''); setNotice(''); setNeedsVerification(false); }} className="font-semibold text-brand">{mode === 'create' ? 'Sign in' : 'Create an account'}</button></p><p className="mt-3 text-center text-xs leading-5 text-slate-400">New accounts start as customers. A verified email is required to continue.</p></section></main></PublicFrame>;
}

function ForgotPasswordPage() {
  const navigate = useNavigate();
  const { sendPasswordResetLink } = useAuth();
  const [email, setEmail] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [cooldownUntilMs, setCooldownUntilMs] = useState(0);
  const [cooldownLeft, setCooldownLeft] = useState(0);

  useEffect(() => {
    const update = () => setCooldownLeft(cooldownRemainingSeconds(cooldownUntilMs));
    update();
    if (!cooldownUntilMs || cooldownUntilMs <= Date.now()) return undefined;
    const timer = setInterval(update, 1000);
    return () => clearInterval(timer);
  }, [cooldownUntilMs]);

  const submit = async (event) => {
    event.preventDefault();
    const validation = validatePasswordResetEmail(email);
    if (validation) { setError(validation); setNotice(''); return; }
    if (cooldownLeft > 0 || busy) return;
    setBusy(true); setError(''); setNotice('');
    try {
      const message = await sendPasswordResetLink(email.trim());
      setNotice(message || PASSWORD_RESET_MESSAGE);
      setCooldownUntilMs(Date.now() + PASSWORD_RESET_COOLDOWN_SECONDS * 1000);
    } catch (reason) {
      setError(friendlyPasswordError(reason, 'We could not send the reset link. Please try again.'));
    } finally { setBusy(false); }
  };

  return <PublicFrame><main className="mx-auto flex w-full max-w-xl flex-1 items-center px-5 py-10"><section className="w-full rounded-3xl border border-slate-100 bg-white p-7 shadow-soft sm:p-10"><h1 className="text-2xl font-semibold text-ink">Forgot password?</h1><p className="mt-2 text-sm leading-6 text-slate-500">Enter your email and we’ll send a password reset link.</p><div className="mt-5"><ErrorBanner error={error} /></div>{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm leading-6 text-emerald-800">{notice}</p>}<form className="mt-5 space-y-4" onSubmit={submit}><TextField label="Email address" type="email" autoComplete="email" value={email} onChange={(event) => { setEmail(event.target.value); setError(''); }} aria-invalid={Boolean(error)} /><button type="submit" disabled={busy || cooldownLeft > 0} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Sending…' : cooldownLeft > 0 ? `Send reset link (${cooldownLeft}s)` : 'Send reset link'}</button></form><button type="button" onClick={() => navigate('/sign-in')} className="mt-5 w-full text-center text-sm font-semibold text-brand">Back to sign in</button></section></main></PublicFrame>;
}

function AccountSecurityPage() {
  const { firebaseUser, changeEmailPassword } = useAuth();
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const passwordUser = isEmailPasswordUser(firebaseUser);

  const submit = async (event) => {
    event.preventDefault();
    if (!currentPassword) { setError('Enter your current password.'); return; }
    const validation = validateNewPassword(currentPassword, newPassword, confirmPassword);
    if (validation) { setError(validation); return; }
    setBusy(true); setError(''); setNotice('');
    try {
      await changeEmailPassword(currentPassword, newPassword);
      setCurrentPassword(''); setNewPassword(''); setConfirmPassword('');
      setNotice('Your password was updated.');
    } catch (reason) {
      setError(friendlyPasswordError(reason));
    } finally { setBusy(false); }
  };

  return <><PageHeading eyebrow="Account" title="Account security" description="Update the password used to sign in to SpindleTrack." />{!passwordUser ? <section className="max-w-2xl rounded-3xl border border-sky-100 bg-sky-50 p-6 text-sm leading-6 text-sky-900"><p className="font-semibold">Password sign-in is not enabled</p><p className="mt-2">{GOOGLE_ONLY_PASSWORD_MESSAGE}</p></section> : <section className="max-w-2xl rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><ErrorBanner error={error} />{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<form className="mt-5 space-y-4" onSubmit={submit}><TextField label="Current password" type="password" autoComplete="current-password" value={currentPassword} onChange={(event) => setCurrentPassword(event.target.value)} /><TextField label="New password" type="password" autoComplete="new-password" value={newPassword} onChange={(event) => setNewPassword(event.target.value)} /><p className="-mt-2 text-xs text-slate-500">At least 8 characters with one letter and one number.</p><TextField label="Confirm new password" type="password" autoComplete="new-password" value={confirmPassword} onChange={(event) => setConfirmPassword(event.target.value)} /><button type="submit" disabled={busy} className="min-h-11 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Updating…' : 'Change password'}</button></form></section>}</>;
}

function RoleGuard({ roles, children }) {
  const { session, loading } = useAuth(); const location = useLocation();
  if (loading) return <LoadingState label="Checking your account…" />;
  if (!session) return <Navigate to="/sign-in" replace state={{ from: location }} />;
  if (!roleMayAccess(session.role, roles)) return <Navigate to={homeFor(session)} replace />;
  return children;
}
function SoonPage({ title }) {
  return <><PageHeading eyebrow="Coming soon" title={title} description="This feature is not available yet. SpindleTrack will show it here when the supporting backend workflow is ready." /><EmptyState icon={Clock3} title={`${title} is not built yet`}>No placeholder records are displayed. For now, use the available shop status and profile features.</EmptyState></>;
}
// StaffDashboard is now in StaffDashboard.jsx — imported above.
function OwnerStaffPresenceCard() {
  const { session } = useAuth();
  const [staff, setStaff] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  const shopIsActive = session?.shopStatus === 'ACTIVE' || session?.shop?.status === 'ACTIVE';
  useEffect(() => {
    if (!shopIsActive) return undefined;
    let active = true; setLoading(true); setError('');
    api.get('/api/shops/mine/staff-presence').then(({ data }) => { if (active) setStaff(Array.isArray(data) ? data : []); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [shopIsActive, reload]);
  if (!shopIsActive) return null;
  return <section className="mt-6 rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-6"><div className="flex flex-wrap items-center justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Staff presence</p><h2 className="mt-1 text-lg font-semibold">Your staff</h2><p className="mt-1 text-sm text-slate-500">Presence is scoped to your shop. Refresh to check the latest status.</p></div><button type="button" disabled={loading} onClick={() => setReload((value) => value + 1)} className="min-h-10 rounded-xl border border-slate-200 px-3 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50">Refresh</button></div>
    {error && <div className="mt-4"><ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} /></div>}
    {loading ? <LoadingState label="Loading staff presence…" compact /> : error ? null : !staff?.length ? <div className="mt-4"><EmptyState icon={Users} title="No staff accounts yet">Staff presence will appear here after staff accounts are assigned to your shop.</EmptyState></div> : <ul className="mt-4 divide-y divide-slate-100 rounded-2xl border border-slate-100">{staff.map((person, index) => <li key={`${person.name || 'staff'}-${index}`} className="flex flex-wrap items-center justify-between gap-3 px-4 py-3"><div className="flex items-center gap-3"><span className={`h-2.5 w-2.5 rounded-full ${person.online ? 'bg-emerald-500' : 'bg-slate-300'}`} aria-hidden="true" /><div><p className="text-sm font-semibold text-ink">{person.name || 'Staff member'}</p><p className="mt-0.5 text-xs text-slate-500">Last seen: {lastSeenLabel(person.lastSeen)}</p></div></div><span role="status" className={`rounded-full px-2.5 py-1 text-xs font-semibold ${person.online ? 'bg-emerald-50 text-emerald-800' : 'bg-slate-100 text-slate-600'}`}>{person.online ? 'Online' : 'Offline'}</span></li>)}</ul>}
  </section>;
}
function OwnerDashboard() {
  const { session } = useAuth(); const [registration, setRegistration] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  useEffect(() => { let active = true; setLoading(true); setError(''); api.get('/api/shops/mine/registration').then(({ data }) => { if (active) setRegistration(data); }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [reload]);
  if (loading) return <LoadingState label="Loading your shop status…" />;
  if (error) return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" /><ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} /></>;
  if (!registration) return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" /><EmptyState title="No shop registration found">Ask the platform administrator to check the shop linked to your account.</EmptyState></>;
  const status = registration.status;
  const copy = {
    PENDING: ['Waiting for approval', 'Your registration has been received. Shop operations become available after platform review.'],
    REJECTED: ['Changes requested', registration.rejectionReason || 'Review the administrator’s note, update your details or documents, and resubmit.'],
    DEACTIVATED: ['Shop deactivated', 'Your shop is deactivated. Shop operations are blocked; contact the platform administrator for assistance.'],
    ACTIVE: ['Shop is active', 'Your shop profile is ready. Manage services, staff, and shop orders from the sidebar.'],
  }[status] || ['Shop status', 'Your current shop status is shown below.'];
  return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" description={registration.shopName} /><section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><div className="flex flex-wrap items-start justify-between gap-4"><div className="flex items-start gap-4"><span className="grid h-12 w-12 place-items-center rounded-2xl bg-brand-50 text-brand"><Store size={23} /></span><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Shop status</p><h2 className="mt-1 text-xl font-semibold">{registration.shopName}</h2></div></div><StatusPill status={status} /></div><div className={`mt-6 rounded-2xl p-5 ${status === 'PENDING' ? 'bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50' : 'bg-emerald-50'}`}><h3 className="font-semibold text-ink">{copy[0]}</h3><p className="mt-2 text-sm leading-6 text-slate-600">{copy[1]}</p></div>{status === 'REJECTED' && <div className="mt-5"><Link to="/shop-registration" className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-700">Edit and resubmit <ArrowRight size={16} /></Link></div>}{status === 'ACTIVE' && <p className="mt-5 text-sm text-slate-500">Shop profile is available in the sidebar. Services, staff, and orders are available for an active shop.</p>}</section></>;
}

const OWNER_DASHBOARD_TILES = [
  { id: 'orders', label: 'Orders', icon: ClipboardList, summary: 'Review and manage shop orders.' },
  { id: 'services', label: 'Services', icon: Activity, summary: 'Manage services and pricing.' },
  { id: 'staff', label: 'Staff', icon: Users, summary: 'Invite and manage shop staff.' },
  { id: 'pickup', label: 'Pickup Queue', icon: CircleHelp, summary: 'Track finished orders awaiting pickup.' },
  { id: 'profile', label: 'Shop Profile', icon: Store, summary: 'Edit shop details and location.' },
];

function OwnerWorkspaceDashboard({ initialPanel }) {
  const { session } = useAuth();
  const location = useLocation();
  const [registration, setRegistration] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [openPanel, setOpenPanel] = useState(initialPanel ?? location.state?.openPanel ?? null);
  useEffect(() => {
    if (initialPanel !== undefined) setOpenPanel(initialPanel);
  }, [initialPanel]);

  useEffect(() => {
    let active = true;
    setLoading(true); setError('');
    api.get('/api/shops/mine/registration')
      .then(({ data }) => { if (active) setRegistration(data); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  if (loading) return <LoadingState label="Loading your shop status…" />;
  if (error) return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" /><ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} /></>;
  if (!registration) return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" /><EmptyState title="No shop registration found">Ask the platform administrator to check the shop linked to your account.</EmptyState></>;

  const status = registration.status;
  const active = status === 'ACTIVE' || session?.shopStatus === 'ACTIVE' || session?.shop?.status === 'ACTIVE';
  const statusCopy = {
    PENDING: ['Waiting for approval', 'Your registration has been received. Shop operations become available after platform review.'],
    REJECTED: ['Changes requested', registration.rejectionReason || 'Review the administrator’s note, update your details or documents, and resubmit.'],
    DEACTIVATED: ['Shop deactivated', 'Your shop is deactivated. Shop operations are blocked; contact the platform administrator for assistance.'],
    ACTIVE: ['Shop is active', 'Your shop profile is ready. Manage services, staff, and shop orders from the dashboard.'],
  }[status] || ['Shop status', 'Your current shop status is shown below.'];
  const panelTitles = { orders: 'Orders', services: 'Services', staff: 'Staff', pickup: 'Pickup Queue', profile: 'Shop Profile' };
  const panelDescriptions = { orders: 'Review and manage orders for your shop.', services: 'Manage services and pricing for your shop.', staff: 'Invite and manage staff assigned to your shop.', pickup: 'Finished orders awaiting customer pickup.', profile: 'Manage your shop profile and location.' };
  const renderPanel = () => {
    if (openPanel === 'orders') return <OrdersListPage readOnly embedded />;
    if (openPanel === 'services') return <OwnerServicesAndAddOnsPage embedded />;
    if (openPanel === 'staff') return <OwnerStaffPage embedded />;
    if (openPanel === 'pickup') return <OwnerUnclaimedPage embedded />;
    if (openPanel === 'profile') return <ShopProfilePage embedded />;
    return null;
  };
  return <>
    <PageHeading eyebrow="Owner workspace" title="Shop dashboard" description="Manage your active laundry operation from one focused workspace." />
    <section className="rounded-3xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5" aria-label="Shop status">
      <div className="flex flex-wrap items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-2xl bg-brand-50 text-brand"><Store size={21} /></span><div className="min-w-0 flex-1"><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Shop status</p><h2 className="truncate text-lg font-semibold text-ink">{registration.shopName}</h2></div><StatusPill status={status} /></div>
      <div className={`mt-4 rounded-2xl px-4 py-3 ${status === 'PENDING' ? 'bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50' : 'bg-emerald-50'}`}><p className="font-semibold text-ink">{statusCopy[0]}</p><p className="mt-1 text-sm leading-5 text-slate-600">{statusCopy[1]}</p>{status === 'REJECTED' && <Link to="/shop-registration" className="mt-3 inline-flex min-h-9 items-center gap-2 rounded-lg bg-brand px-3 text-xs font-semibold text-white hover:bg-brand-700">Edit and resubmit <ArrowRight size={14} /></Link>}</div>
    </section>
    {active && <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3" role="list" aria-label="Owner workspace actions">{OWNER_DASHBOARD_TILES.map(({ id, label, icon: Icon, summary }) => <button key={id} type="button" role="listitem" onClick={() => setOpenPanel(id)} className="tile-card flex min-h-[170px] flex-col items-start gap-3 text-left" aria-haspopup="dialog"><span className="grid h-11 w-11 place-items-center rounded-xl bg-brand-50 text-brand"><Icon size={21} aria-hidden="true" /></span><div><p className="text-base font-semibold text-ink">{label}</p><p className="mt-1 max-w-xs text-xs leading-5 text-slate-500">{summary}</p></div><span className="mt-auto inline-flex items-center gap-1 text-xs font-semibold text-brand">Open <ArrowRight size={12} /></span></button>)}</div>}
    <OwnerDashboardMetrics />
    <OwnerStaffPresenceCard />
    {active && openPanel && <FloatingPanel id={openPanel} title={panelTitles[openPanel]} description={panelDescriptions[openPanel]} onClose={() => setOpenPanel(null)}>{renderPanel()}</FloatingPanel>}
  </>;
}
const DASHBOARD_TIMEZONE = 'Asia/Manila';
function dashboardDay(offset = 0) {
  const value = new Date();
  value.setDate(value.getDate() + offset);
  return new Intl.DateTimeFormat('en-CA', { timeZone: DASHBOARD_TIMEZONE }).format(value);
}
const dashboardIncome = (row) => Number(row?.income ?? row?.sales ?? row?.amount ?? 0);
function dashboardDailySeries(rows, days = 14) {
  const source = Array.isArray(rows) ? rows : [];
  const byDate = new Map(source.map((row) => [String(row.date || row.day || row.period), dashboardIncome(row)]));
  return Array.from({ length: days }, (_, index) => {
    const date = dashboardDay(index - days + 1);
    return { date, income: byDate.get(date) || 0 };
  });
}
function dashboardMonthlySeries(rows, year) {
  const source = Array.isArray(rows) ? rows : [];
  const byMonth = new Map(source.map((row) => [String(row.month || row.period), dashboardIncome(row)]));
  return Array.from({ length: 12 }, (_, index) => {
    const month = `${year}-${String(index + 1).padStart(2, '0')}`;
    return { month, income: byMonth.get(month) || 0 };
  });
}
const shortDashboardDate = (value) => new Intl.DateTimeFormat('en-PH', { month: 'short', day: 'numeric', timeZone: DASHBOARD_TIMEZONE }).format(new Date(`${value}T12:00:00+08:00`));
const dashboardOrderCount = (value) => { const count = Number(value || 0); return `${count} order${count === 1 ? '' : 's'}`; };

function DashboardSparkline({ values }) {
  const max = Math.max(...values, 1);
  const points = values.map((value, index) => `${10 + (index / Math.max(values.length - 1, 1)) * 280},${70 - (value / max) * 55}`).join(' ');
  return <svg viewBox="0 0 300 80" className="mt-4 h-16 w-full" role="img" aria-label="Paid income trend for the last seven days"><polyline points={points} fill="none" stroke="#FACC15" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" /></svg>;
}

function OwnerBentoDashboard() {
  const { session } = useAuth();
  const [registration, setRegistration] = useState(null);
  const [counts, setCounts] = useState({ services: 0, addOns: 0, orders: 0, staff: 0, pickup: 0 });
  const [metrics, setMetrics] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [metricsError, setMetricsError] = useState('');
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true); setError(''); setMetricsError('');
    const to = dashboardDay();
    const params = { from: dashboardDay(-13), to, year: Number(to.slice(0, 4)), timezone: DASHBOARD_TIMEZONE };
    Promise.allSettled([
      api.get('/api/shops/mine/registration'),
      api.get('/api/shops/services'),
      api.get('/api/shops/add-ons'),
      api.get('/api/shops/orders', { params: { page: 0 } }),
      api.get('/api/shops/mine/staff'),
      api.get('/api/shops/mine/ready-orders'),
      api.get('/api/shops/mine/reports', { params }),
    ]).then(([registrationResult, servicesResult, addOnsResult, ordersResult, staffResult, readyResult, reportsResult]) => {
      if (!active) return;
      if (registrationResult.status === 'rejected') {
        setError(apiErrorMessage(registrationResult.reason)); setLoading(false); return;
      }
      const list = (result) => (result.status === 'fulfilled' && Array.isArray(result.value.data) ? result.value.data : []);
      const paged = ordersResult.status === 'fulfilled' ? normalizePagedRows(ordersResult.value.data) : null;
      const ready = readyResult.status === 'fulfilled' ? normalizeReadyOrderLists(readyResult.value.data) : null;
      setRegistration(registrationResult.value.data);
      setCounts({
        services: list(servicesResult).filter((row) => row.active !== false).length,
        addOns: list(addOnsResult).filter((row) => row.active !== false).length,
        orders: paged?.totalElements ?? 0,
        staff: list(staffResult).length,
        pickup: ready?.unclaimed?.length ?? 0,
      });
      if (reportsResult.status === 'fulfilled') setMetrics(reportsResult.value.data || {});
      else setMetricsError(apiErrorMessage(reportsResult.reason, 'Shop metrics could not be loaded.'));
      setLoading(false);
    });
    return () => { active = false; };
  }, [reload]);

  if (loading && !registration) return <LoadingState label="Loading your shop dashboard…" />;
  if (error && !registration) return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" description="Manage your active shop's operations from one focused workspace." /><ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} /></>;
  if (!registration) return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" /><EmptyState title="No shop registration found">Ask the platform administrator to check the shop linked to your account.</EmptyState></>;

  const status = registration.status;
  const active = status === 'ACTIVE' || session?.shopStatus === 'ACTIVE' || session?.shop?.status === 'ACTIVE';
  const statusCopy = {
    PENDING: ['Waiting for approval', 'Your registration has been received. Shop operations become available after platform review.'],
    REJECTED: ['Changes requested', registration.rejectionReason || 'Review the administrator’s note, update your details or documents, and resubmit.'],
    DEACTIVATED: ['Shop deactivated', 'Your shop is deactivated. Shop operations are blocked; contact the platform administrator for assistance.'],
    ACTIVE: ['Shop is active', 'Your shop profile is ready. Manage services, staff, and shop orders from the dashboard.'],
  }[status] || ['Shop status', 'Your current shop status is shown below.'];
  const year = Number(dashboardDay().slice(0, 4));
  const daily = dashboardDailySeries(metrics?.daily || metrics?.dailySales || metrics?.days, 14);
  const monthlyRows = dashboardMonthlySeries(metrics?.monthly || metrics?.monthlySales || metrics?.months, year);
  const hasDaily = daily.some((row) => row.income > 0);
  const hasMonthly = monthlyRows.some((row) => row.income > 0);
  const dailyMax = Math.max(...daily.map((row) => row.income), 1);
  const monthlyMax = Math.max(...monthlyRows.map((row) => row.income), 1);
  const dailyPoints = daily.map((row, index) => `${10 + (index / Math.max(daily.length - 1, 1)) * 280},${88 - (row.income / dailyMax) * 66}`).join(' ');
  const refresh = () => setReload((value) => value + 1);

  return <>
    <PageHeading eyebrow="Owner workspace" title="Shop dashboard" description="Manage your active shop's operations from one focused workspace." />
    <Card title="Shop status" className="mb-5" action={<Link to="/shop-registration" className="text-xs font-semibold text-brand hover:text-brand-700">Registration status</Link>}>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-2xl bg-brand-50 text-brand"><Store size={21} /></span><div><p className="font-semibold text-ink">{registration.shopName}</p><div className="mt-1"><StatusPill status={status} /></div></div></div>
      </div>
      <div className={`mt-4 rounded-2xl px-4 py-3 ${status === 'PENDING' ? 'bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50' : 'bg-emerald-50'}`}>
        <p className="font-semibold text-ink">{statusCopy[0]}</p>
        <p className="mt-1 text-sm leading-5 text-slate-600">{statusCopy[1]}</p>
        {status === 'REJECTED' && <Link to="/shop-registration" className="mt-3 inline-flex min-h-9 items-center gap-2 rounded-lg bg-brand px-3 text-xs font-semibold text-white hover:bg-brand-700">Edit and resubmit <ArrowRight size={14} /></Link>}
      </div>
    </Card>
    <div className="bento-grid">
      <HeroCard eyebrow="Income today" value={metrics ? formatPeso(metrics.today?.income ?? 0) : '—'} description={metrics ? `${dashboardOrderCount(metrics.today?.orderCount)} created today.` : 'Loading today’s income…'}>
        {hasDaily ? <DashboardSparkline values={daily.slice(-7).map((row) => row.income)} /> : <p className="mt-4 text-xs text-brand-100">Paid income recorded today will appear as a trend here.</p>}
      </HeroCard>
      <StatCard label="Orders" value={counts.orders} caption="Shop orders" to="/owner/orders" />
      <StatCard label="Services and Add-ons" value={counts.services + counts.addOns} caption={`${counts.services} services · ${counts.addOns} add-ons`} to="/owner/services" />
      <StatCard label="Staff" value={counts.staff} caption="Assigned to your shop" to="/owner/staff" />
      <StatCard label="Pickup Queue" value={counts.pickup} caption="Awaiting customer pickup" to="/owner/unclaimed" />
      <StatCard label="Shop Profile" value={active ? 'Active' : 'Review'} caption="Identity, address, and map location" to="/owner/profile" />
    </div>
    <Card title="Recent performance" className="mt-5" action={<button type="button" onClick={refresh} disabled={loading} className="btn-secondary min-h-9 px-3 text-xs">Refresh</button>}>
      <div className="grid gap-4 sm:grid-cols-2">
        <StatCard label="Income today" value={metrics ? formatPeso(metrics.today?.income ?? 0) : '—'} caption={metrics ? `${dashboardOrderCount(metrics.today?.orderCount)} created today` : 'Loading…'} />
        <StatCard label="Income this month" value={metrics ? formatPeso(metrics.thisMonth?.income ?? 0) : '—'} caption={metrics ? `${dashboardOrderCount(metrics.thisMonth?.orderCount)} created this month` : 'Loading…'} />
      </div>
      <p className="mt-4 text-xs leading-5 text-slate-500">Income is based on recorded PAID payments; order totals count orders created in each period.</p>
      {metricsError && <p role="alert" className="mt-3 rounded-xl bg-amber-50 p-3 text-xs text-amber-800">{metricsError}</p>}
    </Card>
    <div className="mt-5 grid gap-5 xl:grid-cols-2">
      <Card title="Daily paid income · last 14 days" action={<Link to="/owner/reports" className="text-xs font-semibold text-brand hover:text-brand-700">Reports</Link>}>
        {hasDaily ? <>
          <svg viewBox="0 0 300 100" className="mt-3 h-40 w-full" role="img" aria-label="Daily paid income for the last fourteen days">
            <line x1="10" y1="88" x2="290" y2="88" stroke="#E2E8F0" strokeWidth="1" />
            <polyline points={dailyPoints} fill="none" stroke="#1E3A8A" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
          <div className="flex justify-between text-[10px] text-slate-400"><span>{shortDashboardDate(daily[0].date)}</span><span>{shortDashboardDate(daily[daily.length - 1].date)}</span></div>
        </> : <p className="mt-4 text-sm text-slate-500">No paid income in the last 14 days. <Link to="/owner/reports" className="font-semibold text-brand">Open reports</Link>.</p>}
      </Card>
      <Card title={`Monthly paid income · ${year}`} action={<Link to="/owner/reports" className="text-xs font-semibold text-brand hover:text-brand-700">Reports</Link>}>
        {hasMonthly ? <>
          <div className="mt-4 flex h-36 items-end gap-1.5">{monthlyRows.map((row) => <div key={row.month} className="flex h-full flex-1 flex-col justify-end" title={`${row.month}: ${formatPeso(row.income)}`}><div className="w-full rounded-t bg-[#CA8A04]" style={{ height: `${Math.max((row.income / monthlyMax) * 100, row.income ? 6 : 0)}%` }} /></div>)}</div>
          <div className="mt-2 flex justify-between text-[10px] text-slate-400"><span>{year}-01</span><span>{year}-12</span></div>
        </> : <p className="mt-4 text-sm text-slate-500">No paid income in {year}. <Link to="/owner/reports" className="font-semibold text-brand">Open reports</Link>.</p>}
      </Card>
    </div>
  </>;
}

function validateFiles(files, currentCount = 0) {
  if (files.length < 1) return 'Choose at least one JPG, PNG, or PDF file.';
  if (currentCount + files.length > 5) return 'A registration can have no more than five documents total.';
  for (const file of files) {
    if (file.size > FILE_LIMIT) return `${file.name} is larger than 5 MB.`;
    const extOk = ACCEPTED_EXT.test(file.name);
    const mimeOk = !file.type || ACCEPTED_MIME.has(file.type);
    if (!extOk || !mimeOk) return `${file.name} is not a supported JPG, PNG, or PDF file.`;
  }
  return '';
}
function DocumentUploader({ files, onChange, existingCount = 0, multiple = true, title = 'Verification documents' }) {
  return <label className="block text-sm font-medium text-slate-700">{title}<span className="mt-1.5 flex min-h-12 items-center gap-3 rounded-xl border border-dashed border-slate-300 bg-slate-50 px-3.5"><Upload size={18} className="shrink-0 text-brand" /><input type="file" multiple={multiple} accept=".jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf" onChange={onChange} className="w-full text-sm text-slate-600 file:mr-3 file:rounded-lg file:border-0 file:bg-white file:px-3 file:py-2 file:font-semibold file:text-slate-700" /></span><span className="mt-2 block text-xs font-normal leading-5 text-slate-500">1–5 JPG, PNG, or PDF files total · max 5 MB each · {existingCount} already attached</span>{files.length > 0 && <ul className="mt-3 space-y-1.5">{files.map((file) => <li key={`${file.name}-${file.lastModified}`} className="flex items-center gap-2 text-xs text-slate-600"><FileText size={14} className="text-brand" />{file.name} · {(file.size / (1024 * 1024)).toFixed(2)} MB</li>)}</ul>}</label>;
}
function ShopRegistrationPage() {
  const { firebaseUser, syncSession } = useAuth(); const navigate = useNavigate();
  const [form, setForm] = useState({ shopName: '', address: '', municipality: '', province: DEFAULT_PROVINCE, contactNumber: '' }); const [files, setFiles] = useState([]); const [busy, setBusy] = useState(false); const [error, setError] = useState(''); const [notice, setNotice] = useState('');
  const update = (key) => (e) => setForm((prev) => ({ ...prev, [key]: e.target.value }));
  const updateMunicipality = (e) => setForm((prev) => ({ ...prev, municipality: e.target.value, province: prev.province || DEFAULT_PROVINCE }));
  const selectFiles = (e) => { const list = Array.from(e.target.files || []); const problem = list.length > 5 ? 'Choose no more than five documents.' : validateFiles(list); if (problem) { setError(problem); setFiles([]); e.target.value = ''; return; } setError(''); setFiles(list); };
  const submit = async (e) => { e.preventDefault(); setBusy(true); setError(''); setNotice(''); try { const problem = validateFiles(files); if (problem) throw new Error(problem); const payload = new FormData(); payload.append('shop', new Blob([JSON.stringify(form)], { type: 'application/json' })); files.forEach((file) => payload.append('documents', file)); await api.post('/api/shops/register', payload); const next = await syncSession(firebaseUser); setNotice('Your shop registration was submitted for review.'); navigate(homeFor(next), { replace: true }); } catch (reason) { setError(apiErrorMessage(reason, 'Shop registration could not be submitted.')); } finally { setBusy(false); } };
  return <><PageHeading eyebrow="Customer" title="Register your shop" description="Submit your shop profile and verification documents for platform review." /><section className="max-w-3xl rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><div className="mb-6 flex items-start gap-3 rounded-2xl bg-brand-50 p-4 text-sm leading-6 text-brand-900"><ShieldCheck size={19} className="mt-0.5 shrink-0" /><p>One registration per eligible customer account. Once submitted, your account becomes the shop owner account.</p></div><ErrorBanner error={error} />{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<form onSubmit={submit} className="mt-6 space-y-5"><TextField label="Shop name" required maxLength={160} autoComplete="organization" placeholder="e.g. Fresh Fold Laundry" value={form.shopName} onChange={update('shopName')} /><TextAreaField label="Shop address" required maxLength={500} rows={3} autoComplete="street-address" placeholder="Street, barangay, city, and province" value={form.address} onChange={update('address')} /><MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} /><TextField label="Contact number" required type="tel" minLength={7} maxLength={32} autoComplete="tel" placeholder="e.g. +63 917 000 0000" value={form.contactNumber} onChange={update('contactNumber')} /><DocumentUploader files={files} onChange={selectFiles} /><button disabled={busy} className="inline-flex min-h-12 items-center gap-2 rounded-xl bg-brand px-5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? <><LoaderCircle size={18} className="animate-spin" />Submitting…</> : <>Submit for review <ArrowRight size={17} /></>}</button></form></section></>;
}
async function openPrivateDocument(document) {
  const { data } = await api.get(`/api/shops/documents/${document.id}`, { responseType: 'blob' });
  const localUrl = URL.createObjectURL(data); const link = window.document.createElement('a');
  link.href = localUrl; link.download = document.originalFilename || 'verification-document';
  window.document.body.appendChild(link); link.click(); link.remove(); window.setTimeout(() => URL.revokeObjectURL(localUrl), 1500);
}
function RegistrationStatusPage() {
  const [registration, setRegistration] = useState(null); const [form, setForm] = useState({ shopName: '', address: '', municipality: '', province: DEFAULT_PROVINCE, contactNumber: '' });
  const [files, setFiles] = useState([]); const [loading, setLoading] = useState(true); const [busy, setBusy] = useState(false); const [error, setError] = useState(''); const [notice, setNotice] = useState(''); const [reload, setReload] = useState(0); const [pendingRemoval, setPendingRemoval] = useState(null); const [toast, setToast] = useState(null);
  useEffect(() => { let active = true; setLoading(true); setError(''); api.get('/api/shops/mine/registration').then(({ data }) => { if (active) { setRegistration(data); setForm({ shopName: data.shopName || '', address: data.address || '', municipality: data.municipality || '', province: data.province || DEFAULT_PROVINCE, contactNumber: data.contactNumber || '' }); } }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [reload]);
  const existing = registration?.documents || []; const update = (key) => (e) => setForm((prev) => ({ ...prev, [key]: e.target.value }));
  const updateMunicipality = (e) => setForm((prev) => ({ ...prev, municipality: e.target.value, province: prev.province || DEFAULT_PROVINCE }));
  const selectFiles = (e) => { const list = Array.from(e.target.files || []); const problem = validateFiles(list, existing.length); if (problem) { setError(problem); setFiles([]); e.target.value = ''; return; } setError(''); setFiles(list); };
  const download = async (doc) => { setError(''); try { await openPrivateDocument(doc); } catch (e) { setError(apiErrorMessage(e, 'The private document could not be opened.')); } };
  const remove = async (doc) => {
    setBusy(true); setError(''); setNotice('');
    try {
      await api.delete(`/api/shops/mine/registration/documents/${doc.id}`);
      setPendingRemoval(null);
      setToast({ type: 'success', message: `Removed ${doc.originalFilename} from ${registration.shopName}.` });
      setReload((value) => value + 1);
    } catch (reason) {
      const message = apiErrorMessage(reason);
      setToast({ type: 'error', message });
      throw new Error(message);
    } finally { setBusy(false); }
  };
  const resubmit = async (e) => { e.preventDefault(); setBusy(true); setError(''); setNotice(''); try { if (existing.length + files.length < 1) throw new Error('A resubmission must retain or include at least one verification document.'); if (existing.length + files.length > 5) throw new Error('A registration can have no more than five documents total.'); const payload = new FormData(); payload.append('shop', new Blob([JSON.stringify(form)], { type: 'application/json' })); files.forEach((file) => payload.append('documents', file)); await api.put('/api/shops/mine/registration', payload); setFiles([]); setNotice('Your updated registration has been resubmitted for review.'); setReload((v) => v + 1); } catch (e2) { setError(apiErrorMessage(e2, 'The registration could not be resubmitted.')); } finally { setBusy(false); } };
  if (loading) return <LoadingState label="Loading registration status…" />;
  return <><Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} /><PageHeading eyebrow="Owner workspace" title="Shop registration" description="Review your status, documents, and any requested changes." /><ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />{notice && <p role="status" className="mb-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}{!registration ? <EmptyState title="Registration not found" icon={Store}>No shop registration is attached to this owner account.</EmptyState> : <div className="grid gap-6 xl:grid-cols-[.9fr_1.1fr]"><section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft"><div className="flex items-start justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Current status</p><h2 className="mt-2 text-xl font-semibold">{registration.shopName}</h2></div><StatusPill status={registration.status} /></div><div className={`mt-5 rounded-2xl p-4 text-sm leading-6 ${registration.status === 'PENDING' ? 'bg-amber-50 text-amber-900' : registration.status === 'REJECTED' || registration.status === 'DEACTIVATED' ? 'bg-rose-50 text-rose-900' : 'bg-emerald-50 text-emerald-900'}`}>{registration.status === 'PENDING' ? 'Your registration is waiting for platform review.' : registration.status === 'REJECTED' ? registration.rejectionReason || 'Please update your registration and resubmit.' : registration.status === 'DEACTIVATED' ? 'This shop is deactivated. Shop operations are blocked; contact the platform administrator.' : 'Your shop registration is active.'}</div><dl className="mt-5 space-y-4 text-sm"><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Address</dt><dd className="mt-1 text-slate-700">{registration.address}</dd></div>{(registration.municipality || registration.province) && <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Municipality / Province</dt><dd className="mt-1 text-slate-700">{[registration.municipality, registration.province].filter(Boolean).join(', ')}</dd></div>}<div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Contact</dt><dd className="mt-1 text-slate-700">{registration.contactNumber}</dd></div><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Registered</dt><dd className="mt-1 text-slate-700">{dateLabel(registration.registeredAt)}</dd></div></dl></section><section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft"><div className="flex items-center justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Private files</p><h2 className="mt-1 text-lg font-semibold">Verification documents</h2></div><span className="rounded-lg bg-slate-100 px-2 py-1 text-xs font-semibold text-slate-600">{existing.length}/5</span></div>{existing.length === 0 ? <p className="mt-4 rounded-xl bg-slate-50 p-4 text-sm text-slate-500">No documents are attached.</p> : <ul className="mt-4 divide-y divide-slate-100 rounded-2xl border border-slate-100">{existing.map((doc) => <li key={doc.id} className="flex flex-wrap items-center justify-between gap-2 p-3"><div className="flex min-w-0 items-center gap-3"><FileText size={18} className="shrink-0 text-brand" /><div className="min-w-0"><p className="truncate text-sm font-medium">{doc.originalFilename}</p><p className="text-xs text-slate-500">{doc.contentType} · {(doc.sizeBytes / (1024 * 1024)).toFixed(2)} MB</p></div></div><div className="flex gap-1"><button type="button" onClick={() => download(doc)} className="inline-flex min-h-9 items-center gap-1 rounded-lg px-2 text-xs font-semibold text-brand hover:bg-brand-50"><Download size={14} />Open</button>{registration.status === 'REJECTED' && <button type="button" disabled={busy} onClick={() => setPendingRemoval(doc)} className="min-h-9 rounded-lg px-2 text-xs font-semibold text-rose-700 hover:bg-rose-50">Remove</button>}</div></li>)}</ul>}
    <p className="mt-3 text-xs leading-5 text-slate-400">Documents are downloaded through the authenticated API; no public file URL is used.</p>
    {registration.status === 'REJECTED' && <form onSubmit={resubmit} className="mt-6 space-y-4 border-t border-slate-100 pt-5"><div><h3 className="font-semibold">Edit and resubmit</h3><p className="mt-1 text-xs leading-5 text-slate-500">Update the shop details and/or documents requested by the administrator.</p></div><TextField label="Shop name" required maxLength={160} value={form.shopName} onChange={update('shopName')} /><TextAreaField label="Shop address" required maxLength={500} rows={3} value={form.address} onChange={update('address')} /><MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} /><TextField label="Contact number" required type="tel" minLength={7} maxLength={32} value={form.contactNumber} onChange={update('contactNumber')} /><DocumentUploader files={files} onChange={selectFiles} existingCount={existing.length} title="Add verification documents" /><button disabled={busy} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Resubmitting…' : 'Resubmit for review'}</button></form>}</section></div>}{pendingRemoval && <ConfirmDialog
    title="Remove verification document?"
    message={`Remove "${pendingRemoval.originalFilename}" from ${registration.shopName}? This cannot be undone.`}
    confirmLabel="Remove"
    cancelLabel="Cancel"
    tone="danger"
    loading={busy}
    onConfirm={() => remove(pendingRemoval)}
    onCancel={() => setPendingRemoval(null)}
    formatError={apiErrorMessage}
  />}</>;
}
function ShopProfilePage({ embedded = false }) {
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ name: '', address: '', municipality: '', province: DEFAULT_PROVINCE, contactNumber: '', latitude: '', longitude: '' });
  const [imageFile, setImageFile] = useState(null);
  const [imagePreview, setImagePreview] = useState('');
  const imageInputRef = useRef(null);
  const [showMap, setShowMap] = useState(false);
  const [geoStatus, setGeoStatus] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let active = true; setLoading(true); setError('');
    api.get('/api/shops/mine').then(({ data }) => {
      if (active) {
        setProfile(data);
        setForm({
          name: data.name || '',
          address: data.address || '',
          municipality: data.municipality || '',
          province: data.province || DEFAULT_PROVINCE,
          contactNumber: data.contactNumber || '',
          latitude: data.latitude != null ? String(data.latitude) : '',
          longitude: data.longitude != null ? String(data.longitude) : '',
        });
      }
    }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  useEffect(() => {
    if (!imageFile) {
      const storedImage = profile?.profileImageUrl
        ? new URL(profile.profileImageUrl, api.defaults.baseURL || window.location.origin).toString()
        : '';
      setImagePreview(storedImage);
      return undefined;
    }
    const objectUrl = URL.createObjectURL(imageFile);
    setImagePreview(objectUrl);
    return () => URL.revokeObjectURL(objectUrl);
  }, [imageFile, profile?.profileImageUrl]);

  const update = (key) => (e) => setForm((prev) => ({ ...prev, [key]: e.target.value }));
  const updateMunicipality = (e) => setForm((prev) => ({ ...prev, municipality: e.target.value, province: prev.province || DEFAULT_PROVINCE }));

  const selectProfileImage = (event) => {
    const file = event.target.files?.[0];
    if (!file) return;
    const supportedType = new Set(['image/jpeg', 'image/png', 'image/webp']);
    const supportedName = /\.(jpe?g|png|webp)$/i.test(file.name);
    if (file.size > 2 * 1024 * 1024) {
      setError('The shop image must be 2 MB or smaller.');
      event.target.value = '';
      return;
    }
    if (!supportedName || (file.type && !supportedType.has(file.type))) {
      setError('Choose a JPG, PNG, or WebP image.');
      event.target.value = '';
      return;
    }
    setError('');
    setNotice('');
    setImageFile(file);
  };

  const uploadProfileImage = async () => {
    if (!imageFile) return;
    setBusy(true); setError(''); setNotice('');
    try {
      const payload = new FormData();
      payload.append('image', imageFile);
      const { data } = await api.post('/api/shops/mine/profile-image', payload);
      setProfile(data);
      setImageFile(null);
      if (imageInputRef.current) imageInputRef.current.value = '';
      setNotice('Shop image updated.');
    } catch (reason) {
      setError(apiErrorMessage(reason, 'The shop image could not be uploaded.'));
    } finally { setBusy(false); }
  };

  const removeProfileImage = async () => {
    setBusy(true); setError(''); setNotice('');
    try {
      const { data } = await api.delete('/api/shops/mine/profile-image');
      setProfile(data);
      setImageFile(null);
      if (imageInputRef.current) imageInputRef.current.value = '';
      setNotice('Shop image removed.');
    } catch (reason) {
      setError(apiErrorMessage(reason, 'The shop image could not be removed.'));
    } finally { setBusy(false); }
  };

  const useMyLocation = () => {
    if (!navigator.geolocation) { setGeoStatus('Your browser does not support location access.'); return; }
    setGeoStatus('Requesting location…');
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = parseFloat(pos.coords.latitude.toFixed(7));
        const lng = parseFloat(pos.coords.longitude.toFixed(7));
        setForm((prev) => ({ ...prev, latitude: String(lat), longitude: String(lng) }));
        setShowMap(true);
        setGeoStatus('Location set from your device.');
      },
      (err) => {
        if (err.code === 1) setGeoStatus('Location permission was denied. Enable it in your browser settings, or enter coordinates manually.');
        else setGeoStatus('Your location could not be determined. Enter coordinates manually or pick on the map.');
      },
      { enableHighAccuracy: true, timeout: 10000 },
    );
  };

  const handleMapChange = (lat, lng) => {
    setForm((prev) => ({ ...prev, latitude: String(lat), longitude: String(lng) }));
  };

  const save = async (e) => {
    e.preventDefault(); setBusy(true); setError(''); setNotice('');
    const latVal = form.latitude.trim();
    const lngVal = form.longitude.trim();
    const hasLat = latVal !== '';
    const hasLng = lngVal !== '';
    if (hasLat !== hasLng) { setError('Enter both latitude and longitude, or leave both empty.'); setBusy(false); return; }
    const lat = hasLat ? parseFloat(latVal) : null;
    const lng = hasLng ? parseFloat(lngVal) : null;
    if (hasLat && (Number.isNaN(lat) || lat < -90 || lat > 90)) { setError('Latitude must be a number between -90 and 90.'); setBusy(false); return; }
    if (hasLng && (Number.isNaN(lng) || lng < -180 || lng > 180)) { setError('Longitude must be a number between -180 and 180.'); setBusy(false); return; }
    try {
      const { data } = await api.put('/api/shops/mine', {
        name: form.name, address: form.address, contactNumber: form.contactNumber,
        municipality: form.municipality || null, province: form.province || null,
        latitude: lat, longitude: lng,
      });
      setProfile(data);
      setForm({
        name: data.name, address: data.address, contactNumber: data.contactNumber,
        municipality: data.municipality || '',
        province: data.province || DEFAULT_PROVINCE,
        latitude: data.latitude != null ? String(data.latitude) : '',
        longitude: data.longitude != null ? String(data.longitude) : '',
      });
      setNotice('Shop profile updated.');
    } catch (e2) { setError(apiErrorMessage(e2)); } finally { setBusy(false); }
  };

  const clearCoords = () => setForm((prev) => ({ ...prev, latitude: '', longitude: '' }));

  const previewLat = parseFloat(form.latitude);
  const previewLng = parseFloat(form.longitude);
  const coordsValid = !Number.isNaN(previewLat) && !Number.isNaN(previewLng)
    && previewLat >= -90 && previewLat <= 90 && previewLng >= -180 && previewLng <= 180;

  if (loading) return <LoadingState label="Loading shop profile…" />;
  return <>
    {!embedded && <PageHeading eyebrow="Owner workspace" title="Shop profile" description="Edit the name, address, contact number, and optional map location for your shop." />}
    {embedded && <p className="mb-5 text-sm text-slate-500">Edit the name, address, contact number, and optional map location for your shop.</p>}
    {error && <ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />}
    {!profile ? !error && <EmptyState icon={Store} title="Shop profile unavailable">No profile is available for this account.</EmptyState> : <div className="mx-auto max-w-5xl">
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-7">
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-5"><div className="flex items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-xl bg-brand-50 text-brand"><Store size={21} /></span><div><h2 className="font-semibold">Shop profile</h2><p className="text-xs text-slate-500">Changes are limited to your assigned shop.</p></div></div><StatusPill status={profile.status} /></div>
        <section aria-label="Shop image" className="mb-6 flex flex-wrap items-center gap-4 rounded-2xl border border-slate-100 bg-slate-50 p-4">
          <div className="grid h-24 w-24 shrink-0 place-items-center overflow-hidden rounded-2xl border border-slate-200 bg-white text-brand">
            {imagePreview ? <img src={imagePreview} alt={`${profile.name || 'Shop'} profile`} className="h-full w-full object-cover" /> : <Store size={30} aria-hidden="true" />}
          </div>
          <div className="min-w-0 flex-1">
            <h3 className="text-sm font-semibold text-slate-800">Shop image</h3>
            <p className="mt-1 text-xs leading-5 text-slate-500">Upload a JPG, PNG, or WebP image up to 2 MB. A selected image is previewed before upload.</p>
            <input ref={imageInputRef} type="file" accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp" onChange={selectProfileImage} className="sr-only" aria-label="Choose a shop image" />
            <div className="mt-3 flex flex-wrap gap-2">
              <button type="button" disabled={busy} onClick={() => imageInputRef.current?.click()} className="btn-secondary min-h-10 px-3 text-xs"><ImagePlus size={15} className="text-brand" />{profile.profileImageUrl ? 'Replace image' : 'Choose image'}</button>
              {imageFile && <button type="button" disabled={busy} onClick={uploadProfileImage} className="btn-primary min-h-10 px-3 text-xs">{busy ? 'Uploading…' : 'Upload image'}</button>}
              {profile.profileImageUrl && <button type="button" disabled={busy} onClick={removeProfileImage} className="btn-danger min-h-10 px-3 text-xs"><Trash2 size={14} />Remove image</button>}
            </div>
            {imageFile && <p className="mt-2 truncate text-xs text-slate-500">Selected: {imageFile.name}</p>}
          </div>
        </section>
        {notice && <p role="status" className="mb-5 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
        {(!profile.municipality || profile.latitude == null || profile.longitude == null) && <div role="note" className="mb-5 flex items-start gap-3 rounded-2xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900"><AlertTriangle size={18} className="mt-0.5 shrink-0" /><p>Set your shop&rsquo;s municipality and map pin below so customers can find you in &ldquo;Near me&rdquo; searches with accurate distances.</p></div>}
        <form onSubmit={save}>
          <div className="grid gap-5 lg:grid-cols-2">
            <section className="rounded-2xl border border-slate-200 p-4 sm:p-5"><div className="mb-4"><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Shop identity</p><p className="mt-1 text-xs text-slate-500">The public name and contact number customers will see.</p></div><div className="space-y-4"><TextField label="Shop name" required maxLength={160} value={form.name} onChange={update('name')} /><TextField label="Contact number" required type="tel" minLength={7} maxLength={32} value={form.contactNumber} onChange={update('contactNumber')} /></div></section>
            <section className="rounded-2xl border border-slate-200 p-4 sm:p-5"><div className="mb-4"><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Address</p><p className="mt-1 text-xs text-slate-500">Use the address and municipality where the shop operates.</p></div><div className="space-y-4"><TextAreaField label="Shop address" required maxLength={500} rows={3} value={form.address} onChange={update('address')} /><MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} /></div></section>
          </div>
          <section className="mt-5 rounded-2xl border border-slate-200 p-4 sm:p-5"><div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Map location</p><p className="mt-1 text-xs text-slate-500">Optional location used for the public directory and distance search.</p>{profile.latitude != null && <p className="mt-2 text-xs text-slate-500">Saved coordinates: {Number(profile.latitude).toFixed(5)}, {Number(profile.longitude).toFixed(5)}</p>}</div><div className="flex flex-wrap gap-2"><button type="button" onClick={useMyLocation} className="btn-secondary min-h-9 px-3 text-xs"><MapPin size={14} className="text-brand" />Use my location</button><button type="button" onClick={() => setShowMap((v) => !v)} className="min-h-9 rounded-xl border border-brand-200 px-3 text-xs font-semibold text-brand-800 hover:bg-brand-50">{showMap ? 'Hide map' : 'Pick on map'}</button>{(form.latitude || form.longitude) && <button type="button" onClick={clearCoords} className="btn-danger min-h-9 px-3 text-xs">Clear</button>}</div></div>{geoStatus && <p className="mt-2 text-xs text-slate-500" role="status">{geoStatus}</p>}<div className="mt-4 grid gap-3 sm:grid-cols-2"><label className="block text-xs font-medium text-slate-700">Latitude <span className="font-normal text-slate-400">(-90 to 90)</span><input type="number" step="any" min="-90" max="90" value={form.latitude} onChange={update('latitude')} placeholder="e.g. 10.3772" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label><label className="block text-xs font-medium text-slate-700">Longitude <span className="font-normal text-slate-400">(-180 to 180)</span><input type="number" step="any" min="-180" max="180" value={form.longitude} onChange={update('longitude')} placeholder="e.g. 123.9578" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label></div>{showMap && <div className="mt-4"><p className="mb-2 text-xs text-slate-500">Click anywhere on the map or drag the pin to set your shop's location.</p><LocationPickerWrapper lat={coordsValid ? previewLat : null} lng={coordsValid ? previewLng : null} onChange={handleMapChange} /></div>}</section>
          <footer className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-5"><p className="text-xs text-slate-400">Changes apply to your assigned shop.</p><button disabled={busy} className="btn-primary min-h-11 px-5">{busy ? 'Saving…' : 'Save changes'}</button></footer>
        </form>
      </section>
    </div>}
  </>;
}

function AdminShopsPage() {
  const [statusFilter, setStatusFilter] = useState(''); const [query, setQuery] = useState(''); const [submittedQuery, setSubmittedQuery] = useState(''); const [page, setPage] = useState(0); const [data, setData] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  useEffect(() => { let active = true; setLoading(true); setError(''); api.get('/api/admin/shops', { params: { ...(statusFilter ? { status: statusFilter } : {}), ...(submittedQuery ? { search: submittedQuery } : {}), page } }).then(({ data: result }) => { if (active) setData(result); }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [statusFilter, submittedQuery, page, reload]);
  const doSearch = (e) => { e.preventDefault(); setPage(0); setSubmittedQuery(query.trim()); };
  const rows = data?.content || []; const size = data?.size || 20; const total = data?.totalElements || 0; const pages = Math.max(1, Math.ceil(total / size));
  return <><PageHeading eyebrow="Platform administration" title="Shops" description="Review shop profiles, owners, staff, documents, and aggregate counts." /><section className="rounded-3xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5"><form onSubmit={doSearch} className="grid gap-3 sm:grid-cols-[minmax(220px,1fr)_190px_auto]"><label className="relative block"><span className="sr-only">Search shops</span><Search size={17} className="absolute left-3 top-3.5 text-slate-400" /><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search shop, owner, or email" className="min-h-11 w-full rounded-xl border border-slate-200 pl-10 pr-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label><label><span className="sr-only">Filter by status</span><select value={statusFilter} onChange={(e) => { setPage(0); setStatusFilter(e.target.value); }} className="min-h-11 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm text-slate-700 outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30"><option value="">All statuses · Pending first</option>{['PENDING', 'ACTIVE', 'REJECTED', 'DEACTIVATED'].map((s) => <option key={s} value={s}>{prettyStatus(s)}</option>)}</select></label><button className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-700"><Search size={16} />Search</button></form></section><div className="mt-5">{error && <ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />}{loading ? <LoadingState label="Loading shops…" /> : !rows.length ? <div className="mt-4"><EmptyState icon={Store} title="No shops found">Try changing the search or status filter.</EmptyState></div> : <><div className="mt-4 overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-soft"><div className="flex items-center justify-between border-b border-slate-100 px-5 py-4"><div><h2 className="font-semibold">Shop registrations</h2><p className="mt-0.5 text-xs text-slate-500">{total} total</p></div><span className="text-xs text-slate-500">Page {page + 1} of {pages}</span></div><div className="overflow-x-auto"><table className="w-full min-w-[850px] text-left text-sm"><thead className="bg-slate-50 text-[10px] uppercase tracking-[.13em] text-slate-400"><tr><th className="px-5 py-3 font-bold">Shop</th><th className="px-4 py-3 font-bold">Owner</th><th className="px-4 py-3 font-bold">Email</th><th className="px-4 py-3 font-bold">Registered</th><th className="px-4 py-3 font-bold">Status</th><th className="px-4 py-3 text-right font-bold">Staff</th><th className="px-4 py-3 text-right font-bold">Orders</th><th className="px-5 py-3" /></tr></thead><tbody className="divide-y divide-slate-100">{rows.map((shop) => <tr key={shop.id} className="hover:bg-slate-50/70"><td className="px-5 py-4"><Link className="font-semibold text-ink hover:text-brand" to={`/admin/shops/${shop.id}`}>{shop.name}</Link><p className="mt-1 text-xs text-slate-400">ID {shop.id}</p></td><td className="px-4 py-4 text-slate-700">{shop.ownerName || '—'}</td><td className="px-4 py-4 text-slate-500">{shop.ownerEmail || '—'}</td><td className="px-4 py-4 whitespace-nowrap text-slate-500">{dateLabel(shop.registrationDate)}</td><td className="px-4 py-4"><StatusPill status={shop.status} /></td><td className="px-4 py-4 text-right tabular-nums">{shop.staffCount}</td><td className="px-4 py-4 text-right tabular-nums">{orderCountLabel(shop.orderCount)}</td><td className="px-5 py-4"><Link to={`/admin/shops/${shop.id}`} className="inline-flex items-center gap-1 whitespace-nowrap text-xs font-semibold text-brand">Details <ArrowRight size={14} /></Link></td></tr>)}</tbody></table></div><div className="flex items-center justify-between gap-3 border-t border-slate-100 px-4 py-3"><p className="text-xs text-slate-500">Showing {rows.length} of {total}</p><div className="flex gap-2"><button type="button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40"><ChevronLeft size={15} />Previous</button><button type="button" disabled={page + 1 >= pages} onClick={() => setPage((p) => Math.min(pages - 1, p + 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40">Next<ChevronRight size={15} /></button></div></div></div></>}</div></>;
}
function AdminShopDetailPage() {
  const { id } = useParams();
  const [shop, setShop] = useState(null); const [loading, setLoading] = useState(true); const [busy, setBusy] = useState(false);
  const [error, setError] = useState(''); const [reload, setReload] = useState(0); const [confirmAction, setConfirmAction] = useState('');
  const [rejectReason, setRejectReason] = useState(''); const [toast, setToast] = useState(null);
  useEffect(() => {
    let active = true; setLoading(true); setError('');
    api.get(`/api/admin/shops/${id}`).then(({ data }) => { if (active) setShop(data); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [id, reload]);
  const beginAction = (action) => { setRejectReason(''); setConfirmAction(action); };
  const doAction = async (action, body) => {
    setBusy(true); setError('');
    try {
      await api.post(`/api/admin/shops/${id}/${action}`, body || undefined);
      setConfirmAction(''); setRejectReason('');
      const result = action === 'approve' ? 'approved' : action === 'reject' ? 'rejected' : action === 'deactivate' ? 'deactivated' : 'activated';
      setToast({ type: 'success', message: `Shop "${shop.name}" ${result}.${action === 'reject' ? ' The owner can now view the reason and resubmit.' : ''}` });
      setReload((value) => value + 1);
    } catch (reason) {
      const message = reason?.response?.status === 409
        ? (reason?.response?.data?.message || 'The shop status changed before this action completed. Refresh the page and review the current status.')
        : apiErrorMessage(reason);
      setToast({ type: 'error', message });
      throw new Error(message);
    } finally { setBusy(false); }
  };
  const download = async (doc) => { setError(''); try { await openPrivateDocument(doc); } catch (reason) { setError(apiErrorMessage(reason, 'The private verification document could not be opened.')); } };
  const dialog = confirmAction ? {
    approve: { title: 'Approve shop?', message: `Approve "${shop?.name}"? The owner will be able to use the shop right away.`, confirmLabel: 'Approve', tone: 'default' },
    reject: { title: 'Reject shop?', message: `Reject "${shop?.name}"? Add a reason of up to 500 characters; the owner will see it and may resubmit.`, confirmLabel: 'Reject', tone: 'danger', reasonRequired: true },
    deactivate: { title: 'Deactivate shop?', message: `Deactivate "${shop?.name}"? The owner and staff will lose access to shop operations.`, confirmLabel: 'Deactivate', tone: 'danger' },
    activate: { title: 'Activate shop?', message: `Activate "${shop?.name}"? Shop operations will be restored.`, confirmLabel: 'Activate', tone: 'default' },
  }[confirmAction] : null;
  if (loading) return <LoadingState label="Loading shop details…" />;
  if (!shop) return <><Link to="/admin/shops" className="mb-5 inline-flex items-center gap-2 text-sm font-semibold text-brand"><ArrowLeft size={16} />Back to shops</Link><ErrorBanner error={error || 'Shop details are unavailable.'} onRetry={() => setReload((value) => value + 1)} /></>;
  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <Link to="/admin/shops" className="mb-5 inline-flex items-center gap-2 text-sm font-semibold text-brand hover:text-brand-800"><ArrowLeft size={16} />Back to shops</Link>
    <PageHeading eyebrow={`Shop ID ${shop.id}`} title={shop.name} description="Administrative shop profile and verification details." action={<StatusPill status={shop.status} />} />
    {error && <div className="mb-5"><ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} /></div>}
    <div className="mb-6 flex flex-wrap gap-2">
      {shop.status === 'PENDING' && <>
        <button disabled={busy} onClick={() => beginAction('approve')} className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-emerald-600 px-4 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50"><BadgeCheck size={16} />Approve</button>
        <button disabled={busy} onClick={() => beginAction('reject')} className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-rose-200 px-4 text-sm font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50">Reject</button>
      </>}
      {shop.status === 'ACTIVE' && <button disabled={busy} onClick={() => beginAction('deactivate')} className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-rose-200 px-4 text-sm font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50"><AlertTriangle size={16} />Deactivate</button>}
      {shop.status === 'DEACTIVATED' && <button disabled={busy} onClick={() => beginAction('activate')} className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-emerald-600 px-4 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50"><BadgeCheck size={16} />Activate</button>}
    </div>
    <div className="grid gap-5 xl:grid-cols-3">
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft xl:col-span-2"><div className="flex items-center gap-2"><Store size={18} className="text-brand" /><h2 className="font-semibold">Shop profile</h2></div><dl className="mt-5 grid gap-5 sm:grid-cols-2"><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Name</dt><dd className="mt-1 text-sm font-medium">{shop.name}</dd></div><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Registered</dt><dd className="mt-1 text-sm">{dateLabel(shop.registrationDate)}</dd></div><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Address</dt><dd className="mt-1 flex items-start gap-2 text-sm text-slate-700"><MapPin size={15} className="mt-0.5 shrink-0 text-slate-400" />{shop.address}</dd></div><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Contact</dt><dd className="mt-1 flex items-center gap-2 text-sm text-slate-700"><Phone size={15} className="text-slate-400" />{shop.contactNumber}</dd></div></dl>{shop.rejectionReason && <div className="mt-5 rounded-2xl bg-rose-50 p-4"><p className="text-xs font-bold uppercase tracking-wide text-rose-700">Rejection reason</p><p className="mt-1 text-sm leading-6 text-rose-900">{shop.rejectionReason}</p></div>}</section>
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft"><h2 className="font-semibold">Shop counts</h2><div className="mt-4 grid grid-cols-2 gap-3"><div className="rounded-2xl bg-slate-50 p-4"><p className="text-xs text-slate-500">Staff</p><p className="mt-1 text-2xl font-semibold">{shop.staffCount}</p></div><div className="rounded-2xl bg-slate-50 p-4"><p className="text-xs text-slate-500">Orders</p><p className="mt-1 text-2xl font-semibold">{orderCountLabel(shop.orderCount)}</p></div></div><p className="mt-3 text-xs leading-5 text-slate-400">Counts only; no customer or order details are displayed.</p></section>
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft"><div className="flex items-center gap-2"><UserRound size={18} className="text-brand" /><h2 className="font-semibold">Owner</h2></div>{shop.owner ? <div className="mt-4 space-y-3"><p className="text-sm font-semibold">{shop.owner.name}</p><p className="flex items-center gap-2 break-all text-sm text-slate-500"><Mail size={15} className="shrink-0" />{shop.owner.email}</p></div> : <p className="mt-4 text-sm text-slate-500">No owner record is attached.</p>}</section>
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft"><div className="flex items-center justify-between"><div className="flex items-center gap-2"><Users size={18} className="text-brand" /><h2 className="font-semibold">Staff</h2></div><span className="text-xs text-slate-400">{shop.staff?.length || 0}</span></div>{!shop.staff?.length ? <p className="mt-4 text-sm text-slate-500">No staff accounts.</p> : <ul className="mt-3 divide-y divide-slate-100">{shop.staff.map((person) => <li key={person.id} className="py-3"><div className="flex items-center justify-between gap-2"><p className="text-sm font-medium">{person.name}</p><StatusPill status={person.status} /></div><p className="mt-1 break-all text-xs text-slate-500">{person.email}</p></li>)}</ul>}</section>
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft xl:col-span-1"><div className="flex items-center gap-2"><FileCheck2 size={18} className="text-brand" /><h2 className="font-semibold">Documents</h2></div>{!shop.documents?.length ? <p className="mt-4 text-sm text-slate-500">No verification documents attached.</p> : <ul className="mt-3 divide-y divide-slate-100">{shop.documents.map((doc) => <li key={doc.id} className="flex items-center justify-between gap-2 py-3"><div className="min-w-0"><p className="truncate text-sm font-medium">{doc.originalFilename}</p><p className="text-xs text-slate-500">{doc.contentType} · {(doc.sizeBytes / (1024 * 1024)).toFixed(2)} MB</p></div><button type="button" onClick={() => download(doc)} aria-label={`Open ${doc.originalFilename} through authenticated API`} className="grid h-9 w-9 shrink-0 place-items-center rounded-lg text-brand hover:bg-brand-50"><Download size={16} /></button></li>)}</ul>}<p className="mt-3 text-xs leading-5 text-slate-400">Opened via authenticated API; no public URLs.</p></section>
    </div>
    {dialog && <ConfirmDialog
      title={dialog.title}
      message={dialog.message}
      confirmLabel={dialog.confirmLabel}
      cancelLabel="Cancel"
      tone={dialog.tone}
      loading={busy}
      onConfirm={() => doAction(confirmAction, confirmAction === 'reject' ? { reason: rejectReason.trim() } : undefined)}
      onCancel={() => setConfirmAction('')}
      formatError={apiErrorMessage}
      reasonRequired={dialog.reasonRequired || false}
      reasonValue={rejectReason}
      onReasonChange={(event) => setRejectReason(event.target.value)}
    />}
  </>;
}
function AdminUsersPage() {
  const [role, setRole] = useState(''); const [page, setPage] = useState(0); const [data, setData] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  useEffect(() => {
    let active = true; setLoading(true); setError('');
    api.get('/api/admin/users', { params: { ...(role ? { role } : {}), page } })
      .then(({ data: result }) => { if (active) setData(normalizePagedRows(result)); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [role, page, reload]);
  const rows = Array.isArray(data?.content) ? data.content : []; const size = data?.size || 20; const total = data?.totalElements || 0; const pages = Math.max(1, Math.ceil(total / size));
  return <><PageHeading eyebrow="Platform administration" title="Users" description="Review account roles and current presence. Customer email addresses are not included." /><section className="rounded-3xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5"><label className="block max-w-sm text-sm font-medium text-slate-700">Filter by role<select value={role} onChange={(event) => { setRole(event.target.value); setPage(0); }} className="mt-1.5 min-h-11 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30"><option value="">All roles</option>{['PLATFORM_ADMIN', 'OWNER', 'STAFF', 'CUSTOMER'].map((value) => <option key={value} value={value}>{humanRole(value)}</option>)}</select></label></section><div className="mt-5">{error && <ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} />}{loading ? <LoadingState label="Loading users…" /> : error ? null : !rows.length ? <EmptyState icon={Users} title="No users found">No accounts match this role filter.</EmptyState> : <div className="overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-soft"><div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-4"><div><h2 className="font-semibold">Account directory</h2><p className="mt-0.5 text-xs text-slate-500">{total} total accounts · {size} per page</p></div><span className="text-xs text-slate-500">Page {page + 1} of {pages}</span></div><div className="overflow-x-auto"><table className="w-full min-w-[760px] text-left text-sm"><thead className="bg-slate-50 text-[10px] uppercase tracking-[.13em] text-slate-400"><tr><th className="px-5 py-3 font-bold">Name</th><th className="px-4 py-3 font-bold">Email</th><th className="px-4 py-3 font-bold">Role</th><th className="px-4 py-3 font-bold">Presence</th><th className="px-5 py-3 font-bold">Last seen</th></tr></thead><tbody className="divide-y divide-slate-100">{rows.map((user, index) => <tr key={`${user.role}-${user.name || 'user'}-${index}`}><td className="px-5 py-4 font-medium text-ink">{user.name || '—'}</td><td className="px-4 py-4 text-slate-500">{user.email || (user.role === 'CUSTOMER' ? 'Not displayed' : '—')}</td><td className="px-4 py-4"><span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-700">{humanRole(user.role)}</span></td><td className="px-4 py-4"><span className={`inline-flex items-center gap-2 rounded-full px-2.5 py-1 text-xs font-semibold ${user.online ? 'bg-emerald-50 text-emerald-800' : 'bg-slate-100 text-slate-600'}`}><span className={`h-2 w-2 rounded-full ${user.online ? 'bg-emerald-500' : 'bg-slate-400'}`} aria-hidden="true" />{user.online ? 'Online' : 'Offline'}</span></td><td className="px-5 py-4 text-xs text-slate-500">{lastSeenLabel(user.lastSeen)}</td></tr>)}</tbody></table></div><div className="flex items-center justify-between gap-3 border-t border-slate-100 px-4 py-3"><p className="text-xs text-slate-500">Showing {rows.length} of {total}</p><div className="flex gap-2"><button type="button" disabled={page === 0} onClick={() => setPage((value) => Math.max(0, value - 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40"><ChevronLeft size={15} />Previous</button><button type="button" disabled={page + 1 >= pages} onClick={() => setPage((value) => Math.min(pages - 1, value + 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40">Next<ChevronRight size={15} /></button></div></div></div>}</div></>;
}

class AppErrorBoundary extends Component {
  state = { hasError: false };

  static getDerivedStateFromError() { return { hasError: true }; }

  componentDidCatch(error) {
    console.error('SpindleTrack UI rendering error', error?.name || 'Error');
  }

  render() {
    if (this.state.hasError) return <main className="grid min-h-[100dvh] place-items-center bg-canvas px-5"><section className="max-w-md rounded-3xl border border-slate-100 bg-white p-7 text-center shadow-soft"><h1 className="text-xl font-semibold text-ink">Something went wrong</h1><p className="mt-2 text-sm leading-6 text-slate-600">Reload the page to try again.</p><button type="button" onClick={() => window.location.reload()} className="mt-5 min-h-11 rounded-xl bg-brand px-5 text-sm font-semibold text-white">Reload page</button></section></main>;
    return this.props.children;
  }
}

function AppRoutes() {
  const { session, loading } = useAuth();
  const location = useLocation();
  useEffect(() => { if (!session) rememberInvitationReturn(location); }, [location.pathname, location.search, session]);
  if (loading) return <LoadingState label="Checking your account…" />;
  if (publicLayoutMode(session) === 'public') return <Routes><Route path="/accept-invitation" element={<PublicFrame><AcceptInvitationPage /></PublicFrame>} /><Route path="/track-order" element={<PublicFrame><PublicOrderLookupPage /></PublicFrame>} /><Route path="/paypal/return" element={<PublicFrame><PayPalReturnPage mode="return" /></PublicFrame>} /><Route path="/paypal/cancel" element={<PublicFrame><PayPalReturnPage mode="cancel" /></PublicFrame>} /><Route path="/shops/*" element={<PublicFrame><PublicShopsPage /></PublicFrame>} /><Route path="/sign-in" element={<SignInPage />} /><Route path="/create-account" element={<SignInPage />} /><Route path="/forgot-password" element={<ForgotPasswordPage />} /><Route path="*" element={<HomePage />} /></Routes>;
  return <AppShell><Routes>
    <Route path="/" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="/track-order" element={<PublicOrderLookupPage />} />
    <Route path="/shops/*" element={<PublicShopsPage />} />
    <Route path="/customer/orders" element={<RoleGuard roles={['CUSTOMER']}><CustomerOrdersPage customerName={session?.fullName || ''} /></RoleGuard>} />
    <Route path="/customer/orders/:orderId" element={<RoleGuard roles={['CUSTOMER']}><CustomerOrderDetailPage /></RoleGuard>} />
    <Route path="/customer/invitations" element={<RoleGuard roles={['CUSTOMER']}><CustomerInvitationsPage /></RoleGuard>} />
    <Route path="/profile" element={<RoleGuard roles={['CUSTOMER', 'OWNER', 'STAFF', 'PLATFORM_ADMIN']}><ProfilePage /></RoleGuard>} />
    <Route path="/account/security" element={<Navigate to="/profile" replace />} />
    <Route path="/register-shop" element={<RoleGuard roles={['CUSTOMER']}><ShopRegistrationPage /></RoleGuard>} />
    <Route path="/owner" element={<RoleGuard roles={['OWNER']}><OwnerBentoDashboard /></RoleGuard>} />
    <Route path="/shop-status" element={<Navigate to="/owner" replace />} />
    <Route path="/owner/profile" element={<RoleGuard roles={['OWNER']}><ShopProfilePage /></RoleGuard>} />
    <Route path="/shop-registration" element={<RoleGuard roles={['OWNER']}><RegistrationStatusPage /></RoleGuard>} />
    <Route path="/owner/orders" element={<RoleGuard roles={['OWNER']}><OwnerOrdersPage /></RoleGuard>} />
    <Route path="/owner/orders/:orderId" element={<RoleGuard roles={['OWNER']}><OrderDetailPage readOnly /></RoleGuard>} />
    <Route path="/owner/services" element={<RoleGuard roles={['OWNER']}><OwnerServicesAndAddOnsPage /></RoleGuard>} />
    <Route path="/owner/add-ons" element={<RoleGuard roles={['OWNER']}><OwnerAddOnsPage /></RoleGuard>} />
    <Route path="/owner/staff" element={<RoleGuard roles={['OWNER']}><OwnerStaffPage /></RoleGuard>} />
    <Route path="/owner/unclaimed" element={<RoleGuard roles={['OWNER']}><OwnerUnclaimedPage /></RoleGuard>} />
    <Route path="/owner/reports" element={<RoleGuard roles={['OWNER']}><OwnerReportsPage /></RoleGuard>} />
    <Route path="/staff" element={<RoleGuard roles={['STAFF']}><StaffDashboard /></RoleGuard>} />
    <Route path="/staff/new-order" element={<RoleGuard roles={['STAFF']}><StaffDashboard initialPanel="new-order" /></RoleGuard>} />
    <Route path="/staff/orders" element={<RoleGuard roles={['STAFF']}><StaffOrdersPage /></RoleGuard>} />
    <Route path="/staff/orders/:orderId" element={<RoleGuard roles={['STAFF']}><OrderDetailPage /></RoleGuard>} />
    <Route path="/staff/services" element={<RoleGuard roles={['STAFF']}><StaffCatalogPage /></RoleGuard>} />
    <Route path="/staff/unclaimed" element={<RoleGuard roles={['STAFF']}><OwnerUnclaimedPage staff /></RoleGuard>} />
    <Route path="/paypal/return" element={<RoleGuard roles={['CUSTOMER', 'STAFF']}><PayPalReturnPage mode="return" /></RoleGuard>} />
    <Route path="/paypal/cancel" element={<RoleGuard roles={['CUSTOMER', 'STAFF']}><PayPalReturnPage mode="cancel" /></RoleGuard>} />
    <Route path="/admin" element={<RoleGuard roles={['PLATFORM_ADMIN']}><AdminShopsPage /></RoleGuard>} />
    <Route path="/admin/shops" element={<RoleGuard roles={['PLATFORM_ADMIN']}><AdminShopsPage /></RoleGuard>} />
    <Route path="/admin/shops/:id" element={<RoleGuard roles={['PLATFORM_ADMIN']}><AdminShopDetailPage /></RoleGuard>} />
    <Route path="/admin/users" element={<RoleGuard roles={['PLATFORM_ADMIN']}><AdminUsersPage /></RoleGuard>} />
    <Route path="/accept-invitation" element={<AcceptInvitationPage />} />
    <Route path="/sign-in" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="/create-account" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="/forgot-password" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="*" element={<Navigate to={homeFor(session)} replace />} />
  </Routes></AppShell>;
}
export default function App() { return <AppErrorBoundary><AppRoutes /></AppErrorBoundary>; }
