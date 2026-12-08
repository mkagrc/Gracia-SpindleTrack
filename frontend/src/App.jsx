import { Component, Fragment, lazy, Suspense, useEffect, useRef, useState } from 'react';
import { Link, Navigate, Route, Routes, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  Activity, ArrowDown, ArrowLeft, ArrowRight, BadgeCheck, Check, ChevronLeft,
  ChevronRight, CircleHelp, ClipboardList, Copy, Download, FileCheck2, FileText,
  LoaderCircle, Navigation, Package, Search, ShieldCheck,
  ShoppingBag, Store, Upload, UserRound, Users, AlertTriangle, Clock3, MapPin, Phone, Mail,
  Building2, Plus, ImagePlus, Trash2, Wrench,
} from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import AppShell from '@shared/layout/AppShell.jsx';
import Brand from '@shared/layout/Brand.jsx';
import BrandLogo from '@shared/layout/BrandLogo.jsx';
import WelcomeHero, { WelcomeActiveShops, WelcomeFaq, WelcomeOwnerBanner, WelcomeSteps } from '@features/welcome/components/WelcomeHero.jsx';
import { Card, CountUp, EmptyState, HeroCard, ListRow, PageHeader as PageHeading, PaymentBadge, StageBadge, StatCard } from '@shared/components/BentoUI.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import ImageCropModal from '@shared/components/ImageCropModal.jsx';
import {
  RESEND_COOLDOWN_SECONDS,
  VERIFICATION_SENT_MESSAGE,
  VERIFY_BEFORE_SIGNIN_MESSAGE,
  cooldownRemainingSeconds as passwordResetCooldownSeconds,
} from '@shared/services/emailVerificationAuth.js';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import AcceptInvitationPage from '@features/welcome/pages/AcceptInvitationPage.jsx';
import CustomerInvitationsPage from '@features/customer/pages/CustomerInvitationsPage.jsx';
import OwnerStaffPage from '@features/owner/pages/OwnerStaffPage.jsx';
import { OrderDetailPage } from '@shared/components/OrdersPages.jsx';
import CustomerOrdersPage from '@features/customer/pages/CustomerOrdersPage.jsx';
import StaffOrdersPage from '@features/staff/pages/StaffOrdersPage.jsx';
import OwnerOrdersPage from '@features/owner/pages/OwnerOrdersPage.jsx';
import CustomerOrderDetailPage from '@features/customer/pages/CustomerOrderDetailPage.jsx';
import { OwnerAddOnsPage, OwnerServicesAndAddOnsPage } from '@features/owner/pages/OwnerCatalogPages.jsx';
import { OwnerDashboardMetrics, OwnerReportsPage } from '@features/owner/pages/OwnerOperationsPages.jsx';
import { OwnerUnclaimedPage } from '@shared/components/UnclaimedOrdersPage.jsx';
import ProfilePage from '@shared/components/ProfilePage.jsx';
import AdminDashboardPage from '@features/admin/pages/AdminDashboardPage.jsx';
import StaffDashboard, { FloatingPanel, StaffCatalogPage } from '@features/staff/pages/StaffDashboard.jsx';
import PublicOrderLookupPage from '@features/welcome/pages/PublicOrderLookupPage.jsx';
import PublicShopsPage from '@features/welcome/pages/PublicShopsPage.jsx';
import { reverseGeocode } from '@shared/services/publicShopDirectory.js';
import PayPalReturnPage from '@features/payment/paypal/PayPalReturnPage.jsx';
import { postAuthDestination, rememberInvitationReturn, takeInvitationReturn } from '@shared/utils/invitationReturn.js';
import { CEBU_MUNICIPALITIES, DEFAULT_PROVINCE } from '@shared/utils/cebuMunicipalities.js';
import { PH_BOUNDS, isValidPhCoordinate, phCoordinateIssue } from '@shared/utils/philippines.js';
import { Area, AreaChart, CartesianGrid, ReferenceDot, ResponsiveContainer, Tooltip as ChartTooltip, XAxis, YAxis } from 'recharts';
import { DAY_LABELS as WEEKDAY_LABELS, hasOpenHours, normalizeSchedule } from '@shared/utils/openHours.js';

const ShopLocationPickerLazy = lazy(() => import('@shared/components/ShopLocationPicker.jsx'));
function LocationPickerWrapper(props) {
  return (
    <Suspense fallback={<div className="flex h-[340px] items-center justify-center rounded-xl bg-slate-50 text-sm text-slate-400">Loading map…</div>}>
      <ShopLocationPickerLazy {...props} />
    </Suspense>
  );
}
import { formatAdminOrderCount } from '@features/admin/utils/adminOrderCounts.js';
import { roleMayAccess } from '@app/roleAccess.js';
import { normalizePagedRows, normalizeReadyOrderLists } from '@shared/utils/orderPageData.js';
import { publicLayoutMode } from '@app/routeLayout.js';
import { formatDate, formatDateTime, formatPeso } from '@shared/utils/formatters.js';
import {
  GOOGLE_ONLY_PASSWORD_MESSAGE,
  PASSWORD_RESET_COOLDOWN_SECONDS,
  PASSWORD_RESET_MESSAGE,
  cooldownRemainingSeconds,
  friendlyPasswordError,
  isEmailPasswordUser,
  validateNewPassword,
  validatePasswordResetEmail,
} from '@shared/services/passwordAuth.js';

const ROLE_HOME = { PLATFORM_ADMIN: '/admin', OWNER: '/owner', STAFF: '/staff', CUSTOMER: '/customer/orders' };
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
function initialsOf(value) { return String(value || '').split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0].toUpperCase()).join('') || 'ST'; }

function LoadingState({ label = 'Loading…', compact = false }) {
  return <div className={`flex items-center justify-center gap-3 text-sm text-slate-500 ${compact ? 'py-8' : 'min-h-64 flex-1'}`} role="status"><LoaderCircle size={20} className="animate-spin text-brand" aria-hidden="true" />{label}</div>;
}
function ErrorBanner({ error, onRetry }) {
  if (!error) return null;
  return <div role="alert" className="flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"><span>{error}</span>{onRetry && <button type="button" onClick={onRetry} className="font-semibold underline underline-offset-2">Try again</button>}</div>;
}
function StatusPill({ status, userFacing = false }) {
  const kind = status === 'ACTIVE' ? 'badge-success' : status === 'PENDING' ? 'badge-warning' : status === 'CHANGES_REQUESTED' ? 'badge-warning' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'badge-danger' : 'badge-neutral';
  return <span className={`badge ${kind}`}>{userFacing && status === 'DEACTIVATED' ? 'Suspended' : prettyStatus(status)}</span>;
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
          required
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

const MARKETING_LINKS = [
  { id: 'active-shops', label: 'Active shops' },
  { id: 'faq', label: 'FAQ' },
];

function MarketingHeader() {
  const [scrolled, setScrolled] = useState(false);
  const [active, setActive] = useState('');
  const [open, setOpen] = useState(false);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined') return undefined;
    const nodes = MARKETING_LINKS
      .map((link) => document.getElementById(link.id))
      .filter(Boolean);
    const observer = new IntersectionObserver((entries) => {
      for (const entry of entries) {
        if (entry.isIntersecting) setActive(entry.target.id);
      }
    }, { rootMargin: '-40% 0px -50% 0px', threshold: 0 });
    nodes.forEach((node) => observer.observe(node));
    return () => observer.disconnect();
  }, []);

  const jump = (event, id) => {
    event.preventDefault();
    setOpen(false);
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    window.history.replaceState(null, '', `#${id}`);
  };

  return (
    <header className={`marketing-header ${scrolled ? 'is-scrolled' : ''}`}>
      <div className="marketing-header-inner">
        <div className="flex min-w-0 items-center gap-8">
          <Brand />
          <nav aria-label="Welcome navigation" className="marketing-nav hidden md:flex">
            {MARKETING_LINKS.map((link) => (
              <a
                key={link.id}
                href={`#${link.id}`}
                onClick={(event) => jump(event, link.id)}
                className={`marketing-nav-link ${active === link.id ? 'is-active' : ''}`}
              >
                {link.label}
              </a>
            ))}
          </nav>
        </div>
        <div className="flex items-center gap-2">
          <Link to="/create-account" className="marketing-signup">
            Sign up<ArrowRight size={16} aria-hidden="true" />
          </Link>
          <button
            type="button"
            aria-label={open ? 'Close menu' : 'Open menu'}
            aria-expanded={open}
            aria-controls="marketing-mobile-menu"
            onClick={() => setOpen((value) => !value)}
            className="marketing-burger md:hidden"
          >
            <span aria-hidden="true" />
            <span aria-hidden="true" />
            <span aria-hidden="true" />
          </button>
        </div>
      </div>
      <div id="marketing-mobile-menu" className={`marketing-mobile-panel md:hidden ${open ? 'is-open' : ''}`}>
        {MARKETING_LINKS.map((link) => (
          <a key={link.id} href={`#${link.id}`} onClick={(event) => jump(event, link.id)} className="marketing-mobile-link">
            {link.label}
          </a>
        ))}
        <Link to="/create-account" className="marketing-mobile-link is-signup" onClick={() => setOpen(false)}>
          Sign up<ArrowRight size={15} aria-hidden="true" />
        </Link>
      </div>
    </header>
  );
}

function PublicFrame({ children, marketing = false, auth = false }) {
  const { pathname } = useLocation();
  const alreadySigningIn = pathname === '/sign-in' || pathname === '/create-account';
  return (
    <div className={`flex min-h-[100dvh] flex-col ${auth ? 'auth-page' : 'bg-canvas'}`}>
      {marketing ? (
        <MarketingHeader />
      ) : (
        <header className="border-b border-[#E3EAF2] bg-white">
          <div className="mx-auto flex min-h-[68px] max-w-7xl items-center justify-between gap-4 px-5 sm:px-8">
            <Brand />
            <Link to={alreadySigningIn ? '/sign-in' : '/create-account'} className="marketing-signup">
              {alreadySigningIn ? 'Sign in' : 'Sign up'}<ArrowRight size={16} aria-hidden="true" />
            </Link>
          </div>
        </header>
      )}
      <div className="flex flex-1 flex-col">{children}</div>
      <footer className="mt-auto border-t border-slate-200 bg-white px-5 py-5 text-center text-xs text-slate-400"><div className="flex justify-center"><BrandLogo size="sm" /></div><p className="mt-2">SpindleTrack - Multi-shop laundry workspace</p></footer>
    </div>
  );
}
function HomePage() {
  const { session } = useAuth();
  if (session) return <Navigate to={homeFor(session)} replace />;
  return (
    <PublicFrame marketing>
      <div className="welcome-page flex-1">
        <WelcomeHero />
        <div className="mx-auto w-full max-w-[1180px] px-5 py-14 sm:px-8">
          <WelcomeSteps />
          <WelcomeActiveShops />
          <WelcomeFaq />
          <WelcomeOwnerBanner />
        </div>
      </div>
    </PublicFrame>
  );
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
  return <PublicFrame auth><main className="auth-shell"><section className="bento-card auth-card w-full"><div className="mx-auto grid h-14 w-14 place-items-center"><BrandLogo variant="icon" size="lg" /></div><h1 className="mt-5 text-center text-2xl font-semibold text-ink">{mode === 'create' ? 'Create your account' : 'Welcome back'}</h1><p className="mt-2 text-center text-sm leading-6 text-slate-500">Sign in to your secure shop workspace. Email/password accounts must verify their email.</p><ErrorBanner error={error || sessionError} />{needsVerification && mode === 'signin' && <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5"><span className="text-xs text-amber-900">Need another verification link?</span><button type="button" disabled={verifyBusy || busy || cooldownLeft > 0} onClick={resendVerification} className="min-h-9 rounded-lg border border-amber-300 bg-white px-3 text-xs font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-50">{verifyBusy ? 'Sending\u2026' : cooldownLeft > 0 ? `Resend verification email (${cooldownLeft}s)` : 'Resend verification email'}</button></div>}{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<button type="button" onClick={doGoogle} disabled={busy} className="mt-6 inline-flex min-h-12 w-full items-center justify-center gap-3 rounded-xl border border-slate-200 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60">{busy ? <LoaderCircle size={18} className="animate-spin" /> : <span className="font-bold text-blue-600">G</span>}Continue with Google</button><div className="my-6 flex items-center gap-3 text-[10px] uppercase tracking-widest text-slate-400"><span className="h-px flex-1 bg-slate-200" />or email and password<span className="h-px flex-1 bg-slate-200" /></div><form className="space-y-4" onSubmit={doSubmit}><TextField label="Email address" type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} /><TextField label="Password" type="password" required minLength={6} autoComplete={mode === 'create' ? 'new-password' : 'current-password'} value={password} onChange={(e) => setPassword(e.target.value)} />{mode === 'create' && <TextField label="Confirm password" type="password" required minLength={6} autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />}<button disabled={busy} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Please wait\u2026' : mode === 'create' ? 'Create account and verify email' : 'Sign in'}</button></form>{mode === 'signin' && <Link to="/forgot-password" className="mt-4 block text-center text-sm font-semibold text-brand">Forgot password?</Link>}{mode === 'create' ? <p className="mt-5 text-center text-sm text-slate-600">Already have an account? <Link to="/sign-in" className="font-semibold text-brand">Sign in</Link></p> : <p className="mt-5 text-center text-sm text-slate-600">New to SpindleTrack? <button type="button" onClick={() => { setMode('create'); setError(''); setNotice(''); setNeedsVerification(false); }} className="font-semibold text-brand">Create an account</button></p>}<p className="mt-3 text-center text-xs leading-5 text-slate-400">New accounts start as customers. A verified email is required to continue.</p></section></main></PublicFrame>;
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

  return <PublicFrame auth><main className="mx-auto flex w-full max-w-[440px] flex-1 items-center px-5 py-10"><section className="bento-card w-full"><h1 className="text-2xl font-semibold text-ink">Forgot password?</h1><p className="mt-2 text-sm leading-6 text-slate-500">Enter your email and we’ll send a password reset link.</p><div className="mt-5"><ErrorBanner error={error} /></div>{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm leading-6 text-emerald-800">{notice}</p>}<form className="mt-5 space-y-4" onSubmit={submit}><TextField label="Email address" type="email" autoComplete="email" value={email} onChange={(event) => { setEmail(event.target.value); setError(''); }} aria-invalid={Boolean(error)} /><button type="submit" disabled={busy || cooldownLeft > 0} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Sending…' : cooldownLeft > 0 ? `Send reset link (${cooldownLeft}s)` : 'Send reset link'}</button></form><button type="button" onClick={() => navigate('/sign-in')} className="mt-5 w-full text-center text-sm font-semibold text-brand">Back to sign in</button></section></main></PublicFrame>;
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
function RegistrationAccessGuard({ children }) {
  const { session, loading } = useAuth();
  if (loading) return <LoadingState label="Checking your account…" />;
  if (!session) return <Navigate to="/sign-in" replace />;
  if (session.role === 'OWNER' || (session.role === 'CUSTOMER' && session.pendingShopId)) return children;
  return <Navigate to={homeFor(session)} replace />;
}
function NewApplicationGuard({ children }) {
  const { session, loading } = useAuth();
  if (loading) return <LoadingState label="Checking your account…" />;
  if (!session) return <Navigate to="/sign-in" replace />;
  if (session.role === 'CUSTOMER' && session.pendingShopId) return <Navigate to="/shop-registration" replace />;
  return <RoleGuard roles={['CUSTOMER']}>{children}</RoleGuard>;
}
function SoonPage({ title }) {
  return <><PageHeading eyebrow="Coming soon" title={title} description="This feature is not available yet. SpindleTrack will show it here when the supporting backend workflow is ready." /><EmptyState icon={Clock3} title={`${title} is not built yet`}>No placeholder records are displayed. For now, use the available shop status and profile features.</EmptyState></>;
}
// StaffDashboard is now in StaffDashboard.jsx — imported above.
function staffInitials(name) {
  const parts = String(name || 'Staff').trim().split(/\s+/).filter(Boolean);
  if (parts.length < 2) return (parts[0] || 'ST').slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}
function OwnerStaffPresenceCard({ className = '' }) {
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
  return <Card title="Your staff" className={className} action={<button type="button" disabled={loading} onClick={() => setReload((value) => value + 1)} className="btn-secondary min-h-9 px-3 text-xs">Refresh</button>}>
    {error && <div className="mb-4"><ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} /></div>}
    {loading ? <LoadingState label="Loading staff presence…" compact /> : error ? null : !staff?.length ? <EmptyState icon={Users} title="No staff accounts yet">Staff presence will appear here after staff accounts are assigned to your shop.</EmptyState> : <div className="divide-y divide-line/70">{staff.map((person, index) => <ListRow key={`${person.name || 'staff'}-${index}`} primary={<span className="inline-flex items-center gap-2.5"><span className="grid h-8 w-8 shrink-0 place-items-center rounded-full bg-brand-50 text-[11px] font-bold text-brand-800" aria-hidden="true">{staffInitials(person.name)}</span><span className="truncate">{person.name || 'Staff member'}</span></span>} secondary={`Last seen: ${lastSeenLabel(person.lastSeen)}`} status={<span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${person.online ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'}`}><span className={`h-1.5 w-1.5 rounded-full ${person.online ? 'bg-emerald-500' : 'bg-slate-400'}`} aria-hidden="true" />{person.online ? 'Online' : 'Offline'}</span>} />)}</div>}
  </Card>;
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
    DEACTIVATED: ['Shop suspended', 'Your shop is suspended. Shop operations are blocked; contact the platform administrator for assistance.'],
    ACTIVE: ['Shop is active', 'Your shop profile is ready. Manage services, staff, and shop orders from the sidebar.'],
  }[status] || ['Shop status', 'Your current shop status is shown below.'];
  return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" description={registration.shopName} /><section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><div className="flex flex-wrap items-start justify-between gap-4"><div className="flex items-start gap-4"><span className="grid h-12 w-12 place-items-center rounded-2xl bg-brand-50 text-brand"><Store size={23} /></span><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Shop status</p><h2 className="mt-1 text-xl font-semibold">{registration.shopName}</h2></div></div><StatusPill status={status} userFacing /></div><div className={`mt-6 rounded-2xl p-5 ${status === 'PENDING' ? 'bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50' : 'bg-emerald-50'}`}><h3 className="font-semibold text-ink">{copy[0]}</h3><p className="mt-2 text-sm leading-6 text-slate-600">{copy[1]}</p></div>{status === 'REJECTED' && <div className="mt-5"><Link to="/shop-registration" className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-700">Edit and resubmit <ArrowRight size={16} /></Link></div>}{status === 'ACTIVE' && <p className="mt-5 text-sm text-slate-500">Shop profile is available in the sidebar. Services, staff, and orders are available for an active shop.</p>}</section></>;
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
    DEACTIVATED: ['Shop suspended', 'Your shop is suspended. Shop operations are blocked; contact the platform administrator for assistance.'],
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
      <div className="flex flex-wrap items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-2xl bg-brand-50 text-brand"><Store size={21} /></span><div className="min-w-0 flex-1"><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Shop status</p><h2 className="truncate text-lg font-semibold text-ink">{registration.shopName}</h2></div><StatusPill status={status} userFacing /></div>
      <div className={`mt-4 rounded-2xl px-4 py-3 ${status === 'PENDING' ? 'bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50' : 'bg-emerald-50'}`}><p className="font-semibold text-ink">{statusCopy[0]}</p><p className="mt-1 text-sm leading-5 text-slate-600">{statusCopy[1]}</p>{status === 'REJECTED' && <Link to="/shop-registration" className="mt-3 inline-flex min-h-9 items-center gap-2 rounded-lg bg-brand px-3 text-xs font-semibold text-white hover:bg-brand-700">Edit and resubmit <ArrowRight size={14} /></Link>}</div>
    </section>
    {active && <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3" role="list" aria-label="Owner workspace actions">{OWNER_DASHBOARD_TILES.map(({ id, label, icon: Icon, summary }) => <button key={id} type="button" role="listitem" onClick={() => setOpenPanel(id)} className="tile-card flex min-h-[170px] flex-col items-start gap-3 text-left" aria-haspopup="dialog"><span className="grid h-11 w-11 place-items-center rounded-xl bg-brand-50 text-brand"><Icon size={21} aria-hidden="true" /></span><div><p className="text-base font-semibold text-ink">{label}</p><p className="mt-1 max-w-xs text-xs leading-5 text-slate-500">{summary}</p></div><span className="mt-auto inline-flex items-center gap-1 text-xs font-semibold text-brand">Open <ArrowRight size={12} /></span></button>)}</div>}
    <OwnerDashboardMetrics />
    <OwnerStaffPresenceCard className="mt-5" />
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
  const byDate = new Map(source.map((row) => [String(row.date || row.day || row.period), row]));
  return Array.from({ length: days }, (_, index) => {
    const date = dashboardDay(index - days + 1);
    const row = byDate.get(date) || {};
    return { date, income: dashboardIncome(row), paidOrderCount: Number(row.paidOrderCount || 0) };
  });
}
const dashboardOrderCount = (value) => { const count = Number(value || 0); return `${count} order${count === 1 ? '' : 's'}`; };
const paidOrderCount = (value) => { const count = Number(value || 0); return `${count} paid order${count === 1 ? '' : 's'}`; };

function DashboardChartTooltip({ active, payload, label }) {
  if (!active || !payload?.length) return null;
  const row = payload[0]?.payload || {};
  return <div className="rounded-lg border border-white/15 bg-[#0A1F3C] px-3 py-2 text-white shadow-xl"><p className="text-xs font-semibold">{new Date(`${label}T12:00:00+08:00`).toLocaleDateString('en-PH', { month: 'short', day: 'numeric', year: 'numeric' })}</p><p className="mt-1 text-xs text-cyan-200">Paid income: {formatPeso(row.income || 0)}</p><p className="mt-0.5 text-[11px] text-brand-100">{Number(row.paidOrderCount || 0)} paid order{Number(row.paidOrderCount || 0) === 1 ? '' : 's'}</p></div>;
}

function DashboardIncomeChart({ rows }) {
  const last = rows[rows.length - 1];
  return <div className="mt-4 h-44 w-full">
    <ResponsiveContainer width="100%" height="100%">
      <AreaChart data={rows} margin={{ top: 10, right: 14, left: 0, bottom: 0 }}>
        <defs><linearGradient id="dashIncome" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#67E8F9" stopOpacity={0.55} /><stop offset="100%" stopColor="#67E8F9" stopOpacity={0.02} /></linearGradient></defs>
        <CartesianGrid stroke="rgba(255,255,255,0.14)" strokeDasharray="2 6" vertical={false} />
        <XAxis dataKey="date" tickFormatter={(value) => new Date(`${value}T12:00:00+08:00`).toLocaleDateString('en-PH', { month: 'short', day: 'numeric' })} tick={{ fontSize: 10, fill: '#BAE6FD' }} tickLine={false} axisLine={false} />
        <YAxis tickFormatter={(value) => `₱${Number(value).toLocaleString()}`} tick={{ fontSize: 10, fill: '#BAE6FD' }} tickLine={false} axisLine={false} width={56} />
        <ChartTooltip content={<DashboardChartTooltip />} />
        <Area type="monotone" dataKey="income" name="Paid income" stroke="#67E8F9" strokeWidth={2.5} fill="url(#dashIncome)" />
        {last && <ReferenceDot x={last.date} y={last.income} r={4} fill="#fff" stroke="#22B8CF" strokeWidth={2} />}
      </AreaChart>
    </ResponsiveContainer>
  </div>;
}

function ownerOrderChips(order) {
  return <><StageBadge stage={order.stage} /><PaymentBadge status={order.paymentStatus} /></>;
}

function OwnerBentoDashboard() {
  const [registration, setRegistration] = useState(null);
  const [profile, setProfile] = useState(null);
  const [counts, setCounts] = useState({ services: 0, addOns: 0, orders: 0, staff: 0, pickup: 0 });
  const [recentOrders, setRecentOrders] = useState([]);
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
      api.get('/api/shops/mine'),
    ]).then(([registrationResult, servicesResult, addOnsResult, ordersResult, staffResult, readyResult, reportsResult, profileResult]) => {
      if (!active) return;
      if (registrationResult.status === 'rejected') {
        setError(apiErrorMessage(registrationResult.reason)); setLoading(false); return;
      }
      const list = (result) => (result.status === 'fulfilled' && Array.isArray(result.value.data) ? result.value.data : []);
      const paged = ordersResult.status === 'fulfilled' ? normalizePagedRows(ordersResult.value.data) : null;
      const ready = readyResult.status === 'fulfilled' ? normalizeReadyOrderLists(readyResult.value.data) : null;
      setRegistration(registrationResult.value.data);
      setProfile(profileResult.status === 'fulfilled' ? profileResult.value.data : null);
      setCounts({
        services: list(servicesResult).filter((row) => row.active !== false).length,
        addOns: list(addOnsResult).filter((row) => row.active !== false).length,
        orders: paged?.totalElements ?? 0,
        staff: list(staffResult).length,
        pickup: ready?.unclaimed?.length ?? 0,
      });
      setRecentOrders((paged?.content || []).slice(0, 5));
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
  const statusCopy = {
    PENDING: ['Waiting for approval', 'Your registration has been received. Shop operations become available after platform review.'],
    REJECTED: ['Changes requested', registration.rejectionReason || 'Review the administrator’s note, update your details or documents, and resubmit.'],
    DEACTIVATED: ['Shop suspended', 'Your shop is suspended. Shop operations are blocked; contact the platform administrator for assistance.'],
    ACTIVE: ['Shop is active', 'Your shop profile is ready. Manage services, staff, and shop orders from the dashboard.'],
  }[status] || ['Shop status', 'Your current shop status is shown below.'];
  const statusAlertTone = status === 'PENDING' ? 'border-amber-200 bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'border-rose-200 bg-rose-50' : 'border-emerald-200 bg-emerald-50';
  const daily = dashboardDailySeries(metrics?.daily || metrics?.dailySales || metrics?.days, 14);
  const chartRows = daily.slice(-7);
  const hasDaily = chartRows.some((row) => row.income > 0);
  const todayIncome = Number(metrics?.today?.income ?? 0);
  const yesterdayIncome = Number(metrics?.yesterday?.income ?? 0);
  const incomeDelta = yesterdayIncome > 0 ? ((todayIncome - yesterdayIncome) / yesterdayIncome) * 100 : null;
  const refresh = () => setReload((value) => value + 1);
  const pinSet = registration.latitude != null && registration.longitude != null;
  const hoursSet = hasOpenHours(profile?.openHours);
  const onboarding = [
    { label: 'Set shop location pin', done: pinSet, to: '/owner/profile', action: 'Set location', detail: pinSet ? 'Your registration pin is already in use.' : 'Customers use the map pin to find your shop.' },
    { label: 'Set open hours', done: hoursSet, to: '/owner/profile', action: 'Set hours', detail: 'Weekly hours are shown on your public shop page.' },
    { label: 'Add at least one active service with a price', done: counts.services > 0, to: '/owner/services', action: 'Add service', detail: 'Required before your shop appears in Find a Shop.' },
    { label: 'Upload a shop image', done: Boolean(profile?.profileImageUrl), optional: true, to: '/owner/profile', action: 'Upload image', detail: 'A storefront photo helps customers recognize your shop.' },
    { label: 'Add staff', done: counts.staff > 0, optional: true, to: '/owner/staff', action: 'Manage staff', detail: 'Staff can create orders and update their status.' },
  ];
  const requiredOnboarding = onboarding.filter((step) => !step.optional);
  const requiredDone = requiredOnboarding.filter((step) => step.done).length;
  const allSet = requiredDone === requiredOnboarding.length;
  const onboardingOpen = onboarding.some((step) => !step.done);

  return <>
    <PageHeading
      eyebrow="Owner workspace"
      title="Shop dashboard"
      description="Manage your active shop's operations from one focused workspace."
      action={<Link to="/shop-registration" className="inline-flex items-center gap-2 text-xs font-semibold text-brand hover:text-brand-700"><StatusPill status={status} userFacing /><span className="hidden sm:inline">Registration status</span></Link>}
    />
    {status !== 'ACTIVE' && (
      <div role="status" className={`mb-5 rounded-2xl border px-4 py-3 ${statusAlertTone}`}>
        <p className="font-semibold text-ink">{statusCopy[0]}</p>
        <p className="mt-1 text-sm leading-5 text-slate-600">{statusCopy[1]}</p>
        {status === 'REJECTED' && <Link to="/shop-registration" className="mt-3 inline-flex min-h-9 items-center gap-2 rounded-lg bg-brand px-3 text-xs font-semibold text-white hover:bg-brand-700">Edit and resubmit <ArrowRight size={14} /></Link>}
      </div>
    )}
    {metricsError && <p role="alert" className="mb-5 rounded-2xl bg-amber-50 px-4 py-3 text-sm text-amber-800">{metricsError}</p>}
    {status === 'ACTIVE' && counts.services === 0 && (
      <div role="status" className="mb-5 flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
        <div>
          <p className="font-semibold">Your shop is approved but not visible yet</p>
          <p className="mt-1 leading-5">Add at least one service with a price so your shop appears in Find a Shop, the map, and the Welcome page.</p>
        </div>
        <Link to="/owner/services" className="btn-secondary min-h-9 shrink-0 px-3 text-xs">Add a service</Link>
      </div>
    )}
    <div className="owner-bento-grid">
      <HeroCard
        eyebrow="Income today"
        value={metrics ? <CountUp value={Number(metrics.today?.income ?? 0)} format={(value) => formatPeso(value)} fromZero /> : '—'}
        description={metrics ? `${dashboardOrderCount(metrics.today?.orderCount)} created today · ${paidOrderCount(metrics.today?.paidOrderCount)}` : 'Loading today’s income…'}
        className="owner-hero"
      >
        <span className="hero-orb -right-16 -top-20 h-48 w-48" aria-hidden="true" />
        {!metrics ? <div className="mt-4 h-44 animate-pulse rounded-2xl bg-white/10" aria-hidden="true" /> : <>
          {incomeDelta !== null && (
            <p className={`mt-3 inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-semibold ${incomeDelta >= 0 ? 'bg-emerald-400/15 text-emerald-200' : 'bg-rose-400/15 text-rose-200'}`}>
              {incomeDelta >= 0 ? '↑' : '↓'} {Math.abs(incomeDelta).toFixed(1)}% vs yesterday
            </p>
          )}
          <DashboardIncomeChart rows={chartRows} />
          {!hasDaily && <p className="mt-1 text-xs text-brand-100">No paid income yet in the last 7 days.</p>}
        </>}
        <div className="mt-5 flex flex-wrap items-end justify-between gap-4">
          <div className="rounded-2xl border border-white/15 bg-white/10 px-4 py-3 backdrop-blur-sm">
            <p className="text-[10px] font-bold uppercase tracking-[0.14em] text-cyan-100">This month</p>
            <p className="mt-1 text-xl font-bold tabular-nums">{formatPeso(metrics?.thisMonth?.income ?? 0)}</p>
            <p className="mt-0.5 text-xs text-brand-100">{paidOrderCount(metrics?.thisMonth?.paidOrderCount ?? 0)}</p>
          </div>
          <p className="max-w-[220px] text-[11px] leading-5 text-brand-100/80">Based on recorded PAID payments.</p>
        </div>
      </HeroCard>
      <StatCard className="owner-stat" label="Orders" icon={ClipboardList} value={<CountUp value={counts.orders} format={(value) => String(Math.round(value))} fromZero />} caption="Shop orders" to="/owner/orders" />
      <StatCard className="owner-stat" label="Services and Add-ons" icon={Wrench} value={<CountUp value={counts.services + counts.addOns} format={(value) => String(Math.round(value))} fromZero />} caption={`${counts.services} services \u00b7 ${counts.addOns} add-ons`} to="/owner/services" />
      <StatCard className="owner-stat" label="Staff" icon={Users} value={<CountUp value={counts.staff} format={(value) => String(Math.round(value))} fromZero />} caption="Assigned to your shop" to="/owner/staff" />
      <StatCard className="owner-stat" label="Pickup Queue" icon={Package} tone="navy" value={<CountUp value={counts.pickup} format={(value) => String(Math.round(value))} fromZero />} caption="Awaiting customer pickup" to="/owner/unclaimed" />
      {status === 'ACTIVE' && onboardingOpen && (
        <Card
          title="Getting started"
          className="owner-wide"
          action={<span className={`text-xs font-semibold ${allSet ? 'text-emerald-700' : 'text-slate-500'}`}>{allSet ? 'All set' : `${requiredDone} of ${requiredOnboarding.length} required`}</span>}
        >
          <div className="mb-4 h-1.5 overflow-hidden rounded-full bg-slate-100" aria-hidden="true">
            <div className="h-full rounded-full bg-cyan-500 transition-all" style={{ width: `${Math.round((requiredDone / requiredOnboarding.length) * 100)}%` }} />
          </div>
          <ol className="divide-y divide-line/70">
            {onboarding.map((step) => (
              <li key={step.label} className="flex flex-wrap items-start gap-3 py-3">
                <span className={`mt-0.5 grid h-6 w-6 shrink-0 place-items-center rounded-full ${step.done ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-100 text-slate-400'}`} aria-hidden="true">
                  {step.done ? <Check size={14} /> : <Clock3 size={13} />}
                </span>
                <div className="min-w-0 flex-1">
                  <p className={`text-sm font-semibold ${step.done ? 'text-ink' : 'text-slate-700'}`}>{step.label}{step.optional && <span className="ml-1.5 text-[11px] font-medium text-slate-400">Optional</span>}</p>
                  <p className="mt-0.5 text-xs leading-5 text-slate-500">{step.detail}</p>
                </div>
                {!step.done && step.to && <Link to={step.to} className="btn-secondary min-h-8 shrink-0 px-3 text-xs">{step.action}</Link>}
              </li>
            ))}
          </ol>
        </Card>
      )}
      <Card
        title="Recent orders"
        className="owner-wide"
        action={<div className="flex items-center gap-3"><button type="button" onClick={refresh} disabled={loading} className="btn-secondary min-h-9 px-3 text-xs">Refresh</button><Link to="/owner/orders" className="inline-flex items-center gap-1 text-xs font-semibold text-brand">View all <ArrowRight size={13} /></Link></div>}
      >
        {!recentOrders.length ? <EmptyState icon={ClipboardList} title="No orders yet">New shop orders will appear here.</EmptyState> : (
          <div className="divide-y divide-line/70">
            {recentOrders.map((order) => (
              <ListRow
                key={order.id}
                to={`/owner/orders/${encodeURIComponent(order.id)}`}
                primary={`${order.orderCode} \u00b7 ${order.customerName || 'Customer'}`}
                secondary={`${order.serviceName || 'Laundry service'} \u00b7 ${order.createdAt ? new Date(order.createdAt).toLocaleString() : ''}`}
                meta={<OrderQuantityBadge order={order} />}
                status={ownerOrderChips(order)}
                amount={formatPeso(order.totalPrice)}
              />
            ))}
          </div>
        )}
      </Card>
      <OwnerStaffPresenceCard className="owner-wide" />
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
const DOCUMENT_SLOTS = [
  { value: 'VALID_ID', label: 'Valid government ID', required: true, hint: 'Passport, driver’s license, UMID, or national ID.' },
  { value: 'BUSINESS_PERMIT', label: "Business permit / Mayor's permit", required: true, hint: 'Current permit for the shop’s registered address.' },
  { value: 'DTI_SEC', label: 'DTI or SEC registration', required: false, hint: 'Business name registration for sole proprietors or corporations.' },
  { value: 'BIR_2303', label: 'BIR Certificate of Registration 2303', required: false, hint: 'Current BIR Form 2303.' },
  { value: 'SHOP_PHOTO_OR_ADDRESS', label: 'Shop photo or proof of address', required: false, hint: 'A clear photo of the storefront or a document showing the address.' },
];
const REQUIRED_DOCUMENT_TYPES = DOCUMENT_SLOTS.filter((slot) => slot.required).map((slot) => slot.value);
function documentTypeLabel(value) {
  return DOCUMENT_SLOTS.find((slot) => slot.value === value)?.label || 'Unlabeled';
}
function historyActionLabel(action) {
  return {
    SUBMITTED: 'Application submitted',
    RESUBMITTED: 'Resubmitted for review',
    APPROVED: 'Approved',
    REJECTED: 'Rejected',
    CHANGES_REQUESTED: 'Changes requested',
    WITHDRAWN: 'Application withdrawn',
    REACTIVATED: 'Reactivated',
    DEACTIVATED: 'Deactivated',
    DOCUMENT_REPLACED: 'Document replaced',
    REAPPLIED: 'New application started',
  }[action] || action;
}
function ReviewHistory({ entries, showActor = false }) {
  if (!entries?.length) return <p className="py-4 text-sm text-slate-500">No review activity has been recorded yet.</p>;
  return (
    <ol className="mt-4 divide-y divide-line/70">
      {entries.map((entry) => (
        <li key={entry.id} className="flex items-start gap-3 py-3">
          <span className={`mt-1 h-2.5 w-2.5 shrink-0 rounded-full ${entry.action === 'REJECTED' ? 'bg-rose-500' : entry.action === 'CHANGES_REQUESTED' ? 'bg-amber-500' : entry.action === 'APPROVED' || entry.action === 'REACTIVATED' ? 'bg-emerald-500' : 'bg-cyan-500'}`} aria-hidden="true" />
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <p className="text-sm font-semibold text-ink">{historyActionLabel(entry.action)}</p>
              <p className="text-xs text-slate-500">{dateLabel(entry.actedAt)}</p>
            </div>
            {entry.reason && <p className="mt-1 text-xs leading-5 text-slate-600">{entry.reason}</p>}
            {showActor && entry.actedBy && <p className="mt-0.5 text-[11px] text-slate-400">By {entry.actedBy}</p>}
          </div>
        </li>
      ))}
    </ol>
  );
}
function DocumentSlots({ documents, existingDocuments = [], onSelect, onClear }) {
  const existingTypes = new Set(existingDocuments.map((doc) => doc.documentType));
  const attached = new Map(documents.map((item) => [item.type, item.file]));
  const total = existingDocuments.length + documents.length;
  return (
    <div className="space-y-3">
      {DOCUMENT_SLOTS.map((slot) => {
        const file = attached.get(slot.value);
        const onFile = existingTypes.has(slot.value);
        const inputId = `document-slot-${slot.value}`;
        return (
          <div key={slot.value} className={`rounded-2xl border px-4 py-3 ${onFile || file ? 'border-emerald-200 bg-emerald-50/40' : 'border-slate-200'}`}>
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div className="min-w-0">
                <p className="text-sm font-semibold text-ink">{slot.label}{slot.required && <span className="text-rose-600"> *</span>}</p>
                <p className="mt-0.5 text-xs leading-5 text-slate-500">{slot.hint}</p>
              </div>
              <span className={`inline-flex min-h-6 shrink-0 items-center rounded-full px-2.5 text-[11px] font-bold ${onFile ? 'bg-emerald-100 text-emerald-800' : file ? 'bg-cyan-50 text-cyan-700' : 'bg-slate-100 text-slate-500'}`}>
                {onFile ? 'On file' : file ? 'Ready' : slot.required ? 'Required' : 'Optional'}
              </span>
            </div>
            {onFile ? (
              <p className="mt-2 text-xs text-slate-500">Already attached. Use Replace in the document list to change this file.</p>
            ) : (
              <div className="mt-3 flex flex-wrap items-center gap-2">
                <label htmlFor={inputId} className="inline-flex min-h-9 cursor-pointer items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 text-xs font-semibold text-slate-700 hover:bg-slate-50">
                  <Upload size={14} className="text-brand" />{file ? 'Choose another file' : 'Choose file'}
                </label>
                <input id={inputId} type="file" accept=".jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf" className="sr-only" onChange={(event) => { const picked = event.target.files?.[0]; if (picked) onSelect(slot.value, picked); event.target.value = ''; }} />
                {file && <><span className="min-w-0 truncate text-xs text-slate-600">{file.name}</span><button type="button" onClick={() => onClear(slot.value)} className="text-xs font-semibold text-rose-700 hover:underline">Remove</button></>}
              </div>
            )}
            {(onFile || file) && <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-white"><span className="block h-full rounded-full bg-gradient-to-r from-[#22B8CF] to-[#0891B2]" style={{ width: '100%' }} /></div>}
          </div>
        );
      })}
      <p className="text-xs leading-5 text-slate-500">{total}/5 documents attached. Choose one JPG, PNG, or PDF per labeled slot, up to 5 MB each.</p>
    </div>
  );
}
const REGISTRATION_STEPS = [
  { key: 'business', label: 'Business' },
  { key: 'contact', label: 'Contact' },
  { key: 'location', label: 'Location' },
  { key: 'owner', label: 'Owner' },
  { key: 'documents', label: 'Documents' },
  { key: 'review', label: 'Review' },
];
const BUSINESS_TYPES = [
  { value: 'SELF_SERVICE', label: 'Self-service' },
  { value: 'FULL_SERVICE', label: 'Full-service' },
  { value: 'PICKUP_DELIVERY', label: 'Pickup and delivery' },
];
const TERMS_VERSION = '2026-12-08';
const REGISTRATION_DRAFT_KEY = 'spindletrack.shopRegistrationDraft.v2';
const CONTACT_NUMBER_PATTERN = /^[0-9+() .-]{7,32}$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function blankRegistrationForm(name = '', email = '') {
  return {
    shopName: '', businessType: '', description: '', contactNumber: '', businessEmail: email || '',
    address: '', municipality: '', province: DEFAULT_PROVINCE, latitude: '', longitude: '',
    ownerFullName: name || '', acceptedTerms: false,
  };
}
function loadRegistrationDraft() {
  try {
    const raw = window.localStorage.getItem(REGISTRATION_DRAFT_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' ? parsed : null;
  } catch { return null; }
}
function saveRegistrationDraft(form) {
  try {
    const { acceptedTerms, ...draft } = form;
    window.localStorage.setItem(REGISTRATION_DRAFT_KEY, JSON.stringify(draft));
  } catch { /* Storage can be unavailable in private modes; the form still works. */ }
}
function clearRegistrationDraft() {
  try { window.localStorage.removeItem(REGISTRATION_DRAFT_KEY); } catch { /* ignore */ }
}
function businessTypeLabel(value) {
  return BUSINESS_TYPES.find((option) => option.value === value)?.label || 'Not selected';
}
function SellerStepError({ children }) {
  return children ? <p role="alert" className="mt-1 text-xs font-medium text-rose-600">{children}</p> : null;
}
function ShopRegistrationWizard({ defaultName = '', defaultEmail = '', busy, error, onSubmit, existingCount = 0, resubmit = false }) {
  const [form, setForm] = useState(() => ({
    ...blankRegistrationForm(defaultName, defaultEmail),
    ...(resubmit ? {} : (loadRegistrationDraft() || {})),
    acceptedTerms: false,
  }));
  const [documents, setDocuments] = useState([]);
  const [step, setStep] = useState(0);
  const [fieldErrors, setFieldErrors] = useState({});
  const [showMap, setShowMap] = useState(false);
  const [geoStatus, setGeoStatus] = useState('');
  const [submitted, setSubmitted] = useState(null);
  const update = (key) => (event) => setForm((prev) => ({ ...prev, [key]: event.target.value }));
  const updateMunicipality = (event) => setForm((prev) => ({ ...prev, municipality: event.target.value, province: prev.province || DEFAULT_PROVINCE }));
  useEffect(() => { if (!resubmit) saveRegistrationDraft(form); }, [form, resubmit]);
  const selectDocument = (type, file) => {
    const problem = validateFiles([file]);
    if (problem) { setFieldErrors((prev) => ({ ...prev, documents: problem })); return; }
    setFieldErrors((prev) => ({ ...prev, documents: '' }));
    setDocuments((prev) => [...prev.filter((item) => item.type !== type), { type, file }]);
  };
  const clearDocument = (type) => setDocuments((prev) => prev.filter((item) => item.type !== type));
  const useMyLocation = () => {
    if (!navigator.geolocation) { setGeoStatus('Your browser does not support location access.'); return; }
    setGeoStatus('Requesting location…');
    navigator.geolocation.getCurrentPosition(
      (position) => {
        const lat = parseFloat(position.coords.latitude.toFixed(7));
        const lng = parseFloat(position.coords.longitude.toFixed(7));
        setForm((prev) => ({ ...prev, latitude: String(lat), longitude: String(lng) }));
        setShowMap(true);
        setGeoStatus('Location set from your device.');
        setFieldErrors((prev) => ({ ...prev, latitude: '', longitude: '' }));
      },
      (reason) => {
        if (reason.code === 1) setGeoStatus('Location permission was denied. Enable it in your browser settings, or pick the pin on the map.');
        else setGeoStatus('Your location could not be determined. Pick the pin on the map or enter coordinates below.');
      },
      { enableHighAccuracy: true, timeout: 10000 },
    );
  };
  const handleMapChange = (lat, lng) => {
    setForm((prev) => ({ ...prev, latitude: String(lat), longitude: String(lng) }));
    setFieldErrors((prev) => ({ ...prev, latitude: '', longitude: '' }));
  };
  const latitude = Number(form.latitude);
  const longitude = Number(form.longitude);
  const coordsValid = form.latitude !== '' && form.longitude !== ''
    && Number.isFinite(latitude) && Number.isFinite(longitude)
    && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
  const validateStep = (index) => {
    const next = {};
    if (index === 0) {
      if (!form.shopName.trim()) next.shopName = 'Enter your shop name.';
      else if (form.shopName.trim().length > 160) next.shopName = 'Shop name must be 160 characters or fewer.';
      if (!form.businessType) next.businessType = 'Choose your business type.';
      if (form.description.trim().length > 300) next.description = 'Description must be 300 characters or fewer.';
    } else if (index === 1) {
      if (!form.contactNumber.trim()) next.contactNumber = 'Enter a contact number.';
      else if (!CONTACT_NUMBER_PATTERN.test(form.contactNumber.trim())) next.contactNumber = 'Enter a valid contact number.';
      if (!form.businessEmail.trim()) next.businessEmail = 'Enter a business email.';
      else if (form.businessEmail.trim().length > 254 || !EMAIL_PATTERN.test(form.businessEmail.trim())) next.businessEmail = 'Enter a valid business email.';
    } else if (index === 2) {
      if (!form.address.trim()) next.address = 'Enter your shop address.';
      else if (form.address.trim().length > 500) next.address = 'Address must be 500 characters or fewer.';
      if (!form.municipality.trim()) next.municipality = 'Choose the municipality or city.';
      if (!form.province.trim()) next.province = 'Enter the province.';
      if (!coordsValid) next.latitude = 'Pick your shop location on the map or enter valid coordinates.';
    } else if (index === 3) {
      if (!form.ownerFullName.trim()) next.ownerFullName = "Enter the owner's full name.";
      else if (form.ownerFullName.trim().length > 160) next.ownerFullName = 'Owner name must be 160 characters or fewer.';
    } else if (index === 4) {
      const selectedTypes = new Set(documents.map((item) => item.type));
      const missing = REQUIRED_DOCUMENT_TYPES.filter((type) => !selectedTypes.has(type));
      if (missing.length) next.documents = `Attach the required document${missing.length > 1 ? 's' : ''}: ${missing.map(documentTypeLabel).join(', ')}.`;
      else if (existingCount + documents.length > 5) next.documents = 'A registration can have no more than five documents.';
    } else if (index === 5) {
      if (!form.acceptedTerms) next.acceptedTerms = 'Accept the Terms of Service and Privacy Policy to continue.';
    }
    setFieldErrors(next);
    return Object.keys(next).length === 0;
  };
  const next = () => { if (validateStep(step)) setStep((value) => Math.min(REGISTRATION_STEPS.length - 1, value + 1)); };
  const back = () => { setFieldErrors({}); setStep((value) => Math.max(0, value - 1)); };
  const editFromReview = (index) => setStep(index);
  const submit = async (event) => {
    event.preventDefault();
    for (let index = 0; index < 5; index += 1) {
      if (!validateStep(index)) { setStep(index); return; }
    }
    if (!validateStep(5)) return;
    const payload = new FormData();
    payload.append('shop', new Blob([JSON.stringify({
      shopName: form.shopName.trim(),
      address: form.address.trim(),
      contactNumber: form.contactNumber.trim(),
      municipality: form.municipality.trim(),
      province: form.province.trim(),
      businessType: form.businessType,
      description: form.description.trim() || null,
      businessEmail: form.businessEmail.trim(),
      latitude,
      longitude,
      ownerFullName: form.ownerFullName.trim(),
      acceptedTerms: true,
      termsVersion: TERMS_VERSION,
    })], { type: 'application/json' }));
    documents.forEach((item) => { payload.append('documents', item.file); payload.append('documentTypes', item.type); });
    try {
      const result = await onSubmit(payload);
      if (!resubmit) clearRegistrationDraft();
      setSubmitted(result || {});
    } catch { /* The parent renders the API error banner. */ }
  };
  if (submitted) {
    return <Card className="max-w-3xl"><div className="flex flex-col items-center py-8 text-center"><span className="grid h-14 w-14 place-items-center rounded-2xl bg-emerald-50 text-emerald-700"><Check size={26} /></span><h2 className="mt-4 text-xl font-semibold text-ink">Application submitted</h2><p className="mt-2 max-w-md text-sm leading-6 text-slate-600">Your application is pending review. The platform administrator can approve it, request changes, or reject it with a reason. You remain a customer until it is approved.</p><div className="mt-6 flex flex-wrap justify-center gap-3"><Link to="/shop-registration" className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-brand-700">View application status <ArrowRight size={16} /></Link><Link to="/customer/orders" className="inline-flex min-h-11 items-center rounded-xl border border-slate-200 px-5 text-sm font-semibold text-slate-700 hover:bg-slate-50">Back to my orders</Link></div></div></Card>;
  }
  return <>
    <PageHeading eyebrow="Customer" title="Register your shop" description="Complete the six steps, review your details, then submit for platform review." />
    {error && <div className="mb-4"><ErrorBanner error={error} /></div>}
    <Card className="max-w-3xl">
      <ol className="registration-steps" aria-label="Registration steps">
        {REGISTRATION_STEPS.map((item, index) => (
          <li key={item.key} className={`registration-step ${index === step ? 'is-current' : ''} ${index < step ? 'is-done' : ''}`}>
            <button type="button" onClick={() => index < step && editFromReview(index)} disabled={index >= step} aria-current={index === step ? 'step' : undefined}>
              <span className="registration-step-dot">{index < step ? <Check size={12} /> : index + 1}</span>
              <span className="registration-step-label">{item.label}</span>
            </button>
          </li>
        ))}
      </ol>
      <form onSubmit={submit} className="mt-6 space-y-5">
        {step === 0 && <>
          <TextField label="Shop name" required maxLength={160} autoComplete="organization" placeholder="e.g. Fresh Fold Laundry" value={form.shopName} onChange={update('shopName')} />
          <SellerStepError>{fieldErrors.shopName}</SellerStepError>
          <label className="field-label">Business type<span className="text-rose-600"> *</span>
            <select value={form.businessType} onChange={update('businessType')} className="field-input mt-1.5" required>
              <option value="">Choose a business type</option>
              {BUSINESS_TYPES.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
            </select>
          </label>
          <SellerStepError>{fieldErrors.businessType}</SellerStepError>
          <label className="field-label">Short description <span className="font-normal text-slate-400">(optional)</span>
            <textarea value={form.description} onChange={update('description')} maxLength={300} rows={3} placeholder="What makes your laundry shop a good choice?" className="field-textarea mt-1.5" />
            <span className="mt-1 block text-right text-xs font-normal text-slate-400">{form.description.length}/300</span>
          </label>
          <SellerStepError>{fieldErrors.description}</SellerStepError>
        </>}
        {step === 1 && <>
          <TextField label="Contact number" required type="tel" minLength={7} maxLength={32} autoComplete="tel" placeholder="e.g. +63 917 000 0000" value={form.contactNumber} onChange={update('contactNumber')} />
          <SellerStepError>{fieldErrors.contactNumber}</SellerStepError>
          <TextField label="Business email" required type="email" maxLength={254} autoComplete="email" placeholder="e.g. hello@freshfold.ph" value={form.businessEmail} onChange={update('businessEmail')} />
          <SellerStepError>{fieldErrors.businessEmail}</SellerStepError>
          <p className="rounded-xl bg-slate-50 p-3 text-xs leading-5 text-slate-500">This email is shown to customers when they need to reach your shop. Your sign-in email stays private.</p>
        </>}
        {step === 2 && <>
          <TextAreaField label="Shop address" required maxLength={500} rows={3} autoComplete="street-address" placeholder="Street, barangay, city, and province" value={form.address} onChange={update('address')} />
          <SellerStepError>{fieldErrors.address}</SellerStepError>
          <MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} />
          <SellerStepError>{fieldErrors.municipality || fieldErrors.province}</SellerStepError>
          <section className="rounded-2xl border border-slate-200 p-4 sm:p-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Map pin</p><p className="mt-1 text-xs text-slate-500">Customers use this pin to find your shop in the public directory.</p></div>
              <div className="flex flex-wrap gap-2">
                <button type="button" onClick={useMyLocation} className="btn-secondary min-h-9 px-3 text-xs"><MapPin size={14} className="text-brand" />Use my location</button>
                <button type="button" onClick={() => setShowMap((value) => !value)} className="min-h-9 rounded-xl border border-brand-200 px-3 text-xs font-semibold text-brand-800 hover:bg-brand-50">{showMap ? 'Hide map' : 'Pick on map'}</button>
              </div>
            </div>
            {geoStatus && <p className="mt-2 text-xs text-slate-500" role="status">{geoStatus}</p>}
            <div className="mt-4 grid gap-3 sm:grid-cols-2">
              <label className="block text-xs font-medium text-slate-700">Latitude <span className="font-normal text-slate-400">(-90 to 90)</span><input type="number" step="any" min="-90" max="90" value={form.latitude} onChange={update('latitude')} placeholder="e.g. 10.3772" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label>
              <label className="block text-xs font-medium text-slate-700">Longitude <span className="font-normal text-slate-400">(-180 to 180)</span><input type="number" step="any" min="-180" max="180" value={form.longitude} onChange={update('longitude')} placeholder="e.g. 123.9578" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label>
            </div>
            {coordsValid && <p className="mt-2 text-xs font-medium text-emerald-700">Pin set at {latitude.toFixed(5)}, {longitude.toFixed(5)}.</p>}
            <SellerStepError>{fieldErrors.latitude}</SellerStepError>
            {showMap && <div className="mt-4"><p className="mb-2 text-xs text-slate-500">Click anywhere on the map or drag the pin to set the shop location.</p><LocationPickerWrapper lat={coordsValid ? latitude : null} lng={coordsValid ? longitude : null} onChange={handleMapChange} /></div>}
          </section>
        </>}
        {step === 3 && <>
          <TextField label="Owner full name" required maxLength={160} autoComplete="name" placeholder="Full name of the shop owner" value={form.ownerFullName} onChange={update('ownerFullName')} />
          <SellerStepError>{fieldErrors.ownerFullName}</SellerStepError>
          <p className="rounded-xl bg-slate-50 p-3 text-xs leading-5 text-slate-500">Use the legal name of the person who will own and operate this shop. The platform administrator reviews it with your documents.</p>
        </>}
        {step === 4 && <>
          <DocumentSlots documents={documents} onSelect={selectDocument} onClear={clearDocument} />
          <SellerStepError>{fieldErrors.documents}</SellerStepError>
          <div className="rounded-2xl border border-sky-100 bg-sky-50 p-4 text-xs leading-5 text-sky-900">
            <p className="font-semibold">Documents are private</p>
            <p className="mt-1">Only you and the platform administrator can open them through the authenticated API. A valid government ID and business permit are required. Supported: JPG, PNG, or PDF, up to 5 MB each, five files total.</p>
          </div>
        </>}
        {step === 5 && <>
          <section className="rounded-2xl border border-slate-200">
            <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3"><h3 className="text-sm font-semibold text-ink">Business</h3><button type="button" onClick={() => editFromReview(0)} className="text-xs font-semibold text-brand hover:text-brand-700">Edit</button></div>
            <dl className="divide-y divide-slate-100 px-4 text-sm">
              <div className="py-3"><dt className="text-xs text-slate-500">Shop name</dt><dd className="mt-0.5 font-medium">{form.shopName}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Business type</dt><dd className="mt-0.5 font-medium">{businessTypeLabel(form.businessType)}</dd></div>
              {form.description.trim() && <div className="py-3"><dt className="text-xs text-slate-500">Description</dt><dd className="mt-0.5">{form.description}</dd></div>}
            </dl>
          </section>
          <section className="rounded-2xl border border-slate-200">
            <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3"><h3 className="text-sm font-semibold text-ink">Contact and location</h3><button type="button" onClick={() => editFromReview(1)} className="text-xs font-semibold text-brand hover:text-brand-700">Edit</button></div>
            <dl className="divide-y divide-slate-100 px-4 text-sm">
              <div className="py-3"><dt className="text-xs text-slate-500">Contact number</dt><dd className="mt-0.5 font-medium">{form.contactNumber}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Business email</dt><dd className="mt-0.5 font-medium">{form.businessEmail}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Address</dt><dd className="mt-0.5">{form.address}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Municipality / Province</dt><dd className="mt-0.5">{[form.municipality, form.province].filter(Boolean).join(', ')}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Map pin</dt><dd className="mt-0.5">{coordsValid ? `${latitude.toFixed(5)}, ${longitude.toFixed(5)}` : 'Not set'}</dd></div>
            </dl>
          </section>
          <section className="rounded-2xl border border-slate-200">
            <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3"><h3 className="text-sm font-semibold text-ink">Owner and documents</h3><button type="button" onClick={() => editFromReview(3)} className="text-xs font-semibold text-brand hover:text-brand-700">Edit</button></div>
            <dl className="divide-y divide-slate-100 px-4 text-sm">
              <div className="py-3"><dt className="text-xs text-slate-500">Owner full name</dt><dd className="mt-0.5 font-medium">{form.ownerFullName}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Documents</dt><dd className="mt-0.5">{[...Array(existingCount).fill('Attached document'), ...documents.map((item) => `${documentTypeLabel(item.type)}: ${item.file.name}`)].join(', ') || 'None attached'}</dd></div>
            </dl>
          </section>
          <label className="flex items-start gap-2.5 rounded-xl bg-slate-50 p-4 text-sm leading-6 text-slate-700">
            <input type="checkbox" checked={form.acceptedTerms} onChange={(event) => setForm((prev) => ({ ...prev, acceptedTerms: event.target.checked }))} className="mt-1 h-4 w-4 rounded border-slate-300 text-brand focus:ring-brand" />
            <span>I agree to the <Link to="/terms" target="_blank" rel="noreferrer" className="font-semibold text-brand underline hover:text-brand-700">Terms of Service</Link> and <Link to="/privacy" target="_blank" rel="noreferrer" className="font-semibold text-brand underline hover:text-brand-700">Privacy Policy</Link> (version {TERMS_VERSION}). My acceptance is recorded when I submit.</span>
          </label>
          <SellerStepError>{fieldErrors.acceptedTerms}</SellerStepError>
        </>}
        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-line pt-5">
          <button type="button" onClick={back} disabled={step === 0 || busy} className="btn-secondary min-h-11 px-4 text-sm disabled:opacity-50"><ArrowLeft size={16} />Back</button>
          {step < REGISTRATION_STEPS.length - 1
            ? <button type="button" onClick={next} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-brand-700">Next <ArrowRight size={16} /></button>
            : <button type="submit" disabled={busy} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? <><LoaderCircle size={17} className="animate-spin" />Submitting…</> : <>Submit for review <ArrowRight size={16} /></>}</button>}
        </div>
      </form>
    </Card>
  </>;
}
function ShopRegistrationPage() {
  const { session, firebaseUser, syncSession } = useAuth();
  const [busy, setBusy] = useState(false); const [error, setError] = useState('');
  const submit = async (payload) => {
    setBusy(true); setError('');
    try {
      const { data } = await api.post('/api/shops/register', payload);
      await syncSession(firebaseUser);
      return data;
    } catch (reason) {
      setError(apiErrorMessage(reason, 'Shop registration could not be submitted.'));
      throw reason;
    } finally { setBusy(false); }
  };
  return <ShopRegistrationWizard defaultName={session?.fullName || ''} defaultEmail={session?.email || ''} busy={busy} error={error} onSubmit={submit} />;
}
async function openPrivateDocument(document) {
  const { data } = await api.get(`/api/shops/documents/${document.id}`, { responseType: 'blob' });
  const localUrl = URL.createObjectURL(data); const link = window.document.createElement('a');
  link.href = localUrl; link.download = document.originalFilename || 'verification-document';
  window.document.body.appendChild(link); link.click(); link.remove(); window.setTimeout(() => URL.revokeObjectURL(localUrl), 1500);
}
function RegistrationStatusPage() {
  const { firebaseUser, syncSession } = useAuth(); const navigate = useNavigate();
  const [registration, setRegistration] = useState(null); const [form, setForm] = useState({ shopName: '', address: '', municipality: '', province: DEFAULT_PROVINCE, contactNumber: '', businessType: '', description: '', businessEmail: '', latitude: '', longitude: '', ownerFullName: '' });
  const [documents, setDocuments] = useState([]); const [history, setHistory] = useState([]); const [loading, setLoading] = useState(true); const [busy, setBusy] = useState(false); const [error, setError] = useState(''); const [notice, setNotice] = useState(''); const [reload, setReload] = useState(0); const [pendingRemoval, setPendingRemoval] = useState(null); const [pendingWithdraw, setPendingWithdraw] = useState(false); const [toast, setToast] = useState(null);
  useEffect(() => { let active = true; setLoading(true); setError(''); api.get('/api/shops/mine/registration').then(({ data }) => { if (active) { setRegistration(data); setForm({ shopName: data.shopName || '', address: data.address || '', municipality: data.municipality || '', province: data.province || DEFAULT_PROVINCE, contactNumber: data.contactNumber || '', businessType: data.businessType || '', description: data.description || '', businessEmail: data.businessEmail || '', latitude: data.latitude != null ? String(data.latitude) : '', longitude: data.longitude != null ? String(data.longitude) : '', ownerFullName: data.ownerFullName || '' }); } }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [reload]);
  useEffect(() => { let active = true; api.get('/api/shops/mine/registration/history').then(({ data }) => { if (active) setHistory(data || []); }).catch(() => { if (active) setHistory([]); }); return () => { active = false; }; }, [reload]);
  const lastStatusRef = useRef(null);
  useEffect(() => {
    if (!registration) return;
    const current = registration.status;
    const previous = lastStatusRef.current;
    if (previous && previous !== current) {
      const messages = {
        ACTIVE: 'Good news — your shop was approved and is now active.',
        CHANGES_REQUESTED: 'The administrator requested changes. Review the feedback below.',
        REJECTED: 'Your application was rejected. Review the feedback below.',
        DEACTIVATED: 'Your shop was suspended by the platform administrator.',
      };
      if (messages[current]) setToast({ type: current === 'ACTIVE' ? 'success' : 'error', message: messages[current] });
    }
    lastStatusRef.current = current;
  }, [registration]);
  useEffect(() => {
    const current = registration?.status;
    if (current !== 'PENDING' && current !== 'CHANGES_REQUESTED') return undefined;
    const timer = window.setInterval(() => {
      if (window.document.visibilityState === 'visible') setReload((value) => value + 1);
    }, 45000);
    return () => window.clearInterval(timer);
  }, [registration?.status]);
  const existing = registration?.documents || []; const update = (key) => (e) => setForm((prev) => ({ ...prev, [key]: e.target.value }));
  const updateMunicipality = (e) => setForm((prev) => ({ ...prev, municipality: e.target.value, province: prev.province || DEFAULT_PROVINCE }));
  const selectDocument = (type, file) => { const problem = validateFiles([file]); if (problem) { setError(problem); return; } setError(''); setDocuments((prev) => [...prev.filter((item) => item.type !== type), { type, file }]); };
  const clearDocument = (type) => setDocuments((prev) => prev.filter((item) => item.type !== type));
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
  const resubmit = async (e) => { e.preventDefault(); setBusy(true); setError(''); setNotice(''); try { const combinedTypes = new Set([...existing.map((doc) => doc.documentType).filter((type) => type !== 'OTHER'), ...documents.map((item) => item.type)]); const missing = REQUIRED_DOCUMENT_TYPES.filter((type) => !combinedTypes.has(type)); if (missing.length) throw new Error(`Attach or keep the required document${missing.length > 1 ? 's' : ''}: ${missing.map(documentTypeLabel).join(', ')}.`); if (existing.length + documents.length > 5) throw new Error('A registration can have no more than five documents total.'); const payload = new FormData(); payload.append('shop', new Blob([JSON.stringify({ ...form, latitude: Number(form.latitude), longitude: Number(form.longitude), acceptedTerms: true, termsVersion: registration.termsVersion || TERMS_VERSION })], { type: 'application/json' })); documents.forEach((item) => { payload.append('documents', item.file); payload.append('documentTypes', item.type); }); await api.put('/api/shops/mine/registration', payload); setDocuments([]); setNotice('Your updated registration has been resubmitted for review.'); setReload((v) => v + 1); } catch (e2) { setError(apiErrorMessage(e2, 'The registration could not be resubmitted.')); } finally { setBusy(false); } };
  const replaceDocument = (doc) => {
    const input = window.document.createElement('input');
    input.type = 'file';
    input.accept = '.jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf';
    input.onchange = async () => {
      const file = input.files?.[0];
      if (!file) return;
      const problem = validateFiles([file]);
      if (problem) { setError(problem); return; }
      setBusy(true); setError('');
      try {
        const payload = new FormData();
        payload.append('document', file);
        payload.append('documentType', doc.documentType);
        await api.put(`/api/shops/mine/registration/documents/${doc.id}`, payload);
        setToast({ type: 'success', message: `Replaced ${doc.originalFilename} with ${file.name}.` });
        setReload((value) => value + 1);
      } catch (reason) {
        setError(apiErrorMessage(reason, 'The document could not be replaced.'));
      } finally { setBusy(false); }
    };
    input.click();
  };
  const withdraw = async () => {
    setBusy(true); setError('');
    try {
      await api.post('/api/shops/mine/registration/withdraw');
      setPendingWithdraw(false);
      const next = await syncSession(firebaseUser);
      setToast({ type: 'success', message: 'Your shop application was withdrawn. You can start a new application.' });
      navigate(homeFor(next), { replace: true });
    } catch (reason) {
      const message = apiErrorMessage(reason, 'The application could not be withdrawn.');
      setToast({ type: 'error', message });
      setPendingWithdraw(false);
    } finally { setBusy(false); }
  };
  const startNewApplication = async () => {
    setBusy(true); setError('');
    try {
      await api.post('/api/shops/mine/registration/start-new');
      await syncSession(firebaseUser);
      setToast({ type: 'success', message: 'Previous application archived. You can start a new application.' });
      navigate('/register-shop', { replace: true });
    } catch (reason) {
      setToast({ type: 'error', message: apiErrorMessage(reason, 'A new application could not be started.') });
    } finally { setBusy(false); }
  };
  if (loading && !registration) return <LoadingState label="Loading registration status…" />;

  const status = registration?.status;
  const canEdit = status === 'REJECTED' || status === 'CHANGES_REQUESTED';
  const statusMessage = !registration ? '' : status === 'PENDING'
    ? 'Your registration is waiting for platform review.'
    : status === 'CHANGES_REQUESTED'
      ? (registration.rejectionReason || 'The administrator requested changes. Update your registration and resubmit.')
      : status === 'REJECTED'
        ? (registration.rejectionReason || 'Your application was rejected. Update your registration and resubmit, or withdraw it.')
        : status === 'WITHDRAWN'
          ? 'This application was withdrawn.'
          : status === 'DEACTIVATED'
            ? 'This shop is suspended. Shop operations are blocked; contact the platform administrator.'
            : 'Your shop registration is active.';
  const completedSteps = status === 'ACTIVE' || status === 'DEACTIVATED' ? 3 : 1;
  const steps = [
    { label: 'Registered', hint: registration ? dateLabel(registration.registeredAt) : '' },
    { label: 'Documents reviewed', hint: status === 'PENDING' ? 'Awaiting review' : status === 'CHANGES_REQUESTED' ? 'Changes requested' : status === 'REJECTED' ? 'Rejected' : status === 'ACTIVE' || status === 'DEACTIVATED' ? 'Approved' : status === 'WITHDRAWN' ? 'Withdrawn' : 'Not reviewed' },
    { label: 'Active', hint: status === 'ACTIVE' ? 'Shop is live' : status === 'DEACTIVATED' ? 'Suspended' : 'Pending review' },
  ];
  const documentProgress = Math.min(100, Math.round(((existing.length + documents.length) / 5) * 100));
  const attachedTypes = new Set([...existing.map((doc) => doc.documentType), ...documents.map((item) => item.type)]);
  const missingRequired = REQUIRED_DOCUMENT_TYPES.filter((type) => !attachedTypes.has(type));

  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <PageHeading eyebrow="Shop application" title="Shop registration" description="Review your status, documents, and any requested changes." />
    <ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />
    {notice && <p role="status" className="mb-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
    {!registration ? <EmptyState title="Registration not found" icon={Store}>No shop registration is attached to this owner account.</EmptyState> : (<>
      <div className="grid gap-6 xl:grid-cols-[1.05fr_.95fr]">
        <div className="min-w-0">
          <section className="status-hero-card">
            <span aria-hidden="true" className="status-hero-orb" />
            <div className="flex items-start justify-between gap-3">
              <span className="status-hero-icon" aria-hidden="true"><FileCheck2 size={22} /></span>
              <StatusPill status={registration.status} userFacing />
            </div>
            <p className="mt-4 text-[11px] font-bold uppercase tracking-[0.16em] text-cyan-200">Registration status</p>
            <h2 className="mt-1.5 text-2xl font-extrabold tracking-tight text-white">{registration.shopName}</h2>
            <p className="mt-2 max-w-lg text-sm leading-6 text-white/70">{statusMessage}</p>

            <ol className="status-timeline" aria-label="Registration progress">
              {steps.map((step, index) => {
                const done = index < completedSteps;
                const failed = status === 'REJECTED' && index === 1;
                const warning = status === 'CHANGES_REQUESTED' && index === 1;
                const deactivated = status === 'DEACTIVATED' && index === 2;
                const current = index === completedSteps && status !== 'ACTIVE' && status !== 'DEACTIVATED' && status !== 'WITHDRAWN' && !failed && !warning;
                return (
                  <li key={step.label} className={`status-step ${done ? 'is-done' : ''} ${current ? 'is-current' : ''} ${failed ? 'is-failed' : ''} ${warning ? 'is-warning' : ''} ${deactivated ? 'is-deactivated' : ''}`}>
                    <span className="status-step-dot" aria-hidden="true">
                      {failed ? <AlertTriangle size={11} /> : done ? <Check size={12} /> : <span />}
                    </span>
                    <span className="status-step-label">{step.label}</span>
                    <span className="status-step-hint">{step.hint}</span>
                  </li>
                );
              })}
            </ol>
          </section>

          {(status === 'CHANGES_REQUESTED' || status === 'REJECTED') && registration.rejectionReason && (
            <section className={`bento-card mt-5 ${status === 'REJECTED' ? 'border-rose-200 bg-rose-50/60' : 'border-amber-200 bg-amber-50/60'}`} aria-label="Administrator feedback">
              <h2 className={`card-title flex items-center gap-2 ${status === 'REJECTED' ? 'text-rose-800' : 'text-amber-800'}`}><AlertTriangle size={17} aria-hidden="true" />Administrator feedback{status === 'REJECTED' ? ' — application rejected' : ''}</h2>
              <p className="mt-2 text-sm leading-6 text-slate-700">{registration.rejectionReason}</p>
              <div className="mt-3 flex flex-wrap gap-2">
                <a href="#edit-registration" className={`inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-white px-3 text-xs font-semibold ring-1 ${status === 'REJECTED' ? 'text-rose-800 ring-rose-200 hover:bg-rose-100' : 'text-amber-800 ring-amber-200 hover:bg-amber-100'}`}>Fix and resubmit <ArrowRight size={13} aria-hidden="true" /></a>
                {status === 'REJECTED' && <button type="button" disabled={busy} onClick={startNewApplication} className="btn-secondary min-h-9 px-3 text-xs">Start a new application</button>}
              </div>
            </section>
          )}

          <section className="bento-card mt-5">
            <h2 className="card-title">Registration details</h2>
            <dl className="mt-3 divide-y divide-line/70">
              <div className="flex items-start gap-3 py-3">
                <span className="detail-icon" aria-hidden="true"><MapPin size={16} /></span>
                <div className="min-w-0">
                  <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Address</dt>
                  <dd className="mt-0.5 text-sm font-semibold text-ink">{registration.address}</dd>
                </div>
              </div>
              {(registration.municipality || registration.province) && (
                <div className="flex items-start gap-3 py-3">
                  <span className="detail-icon" aria-hidden="true"><Building2 size={16} /></span>
                  <div className="min-w-0">
                    <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Municipality / Province</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-ink">{[registration.municipality, registration.province].filter(Boolean).join(', ')}</dd>
                  </div>
                </div>
              )}
              <div className="flex items-start gap-3 py-3">
                <span className="detail-icon" aria-hidden="true"><Phone size={16} /></span>
                <div className="min-w-0">
                  <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Contact</dt>
                  <dd className="mt-0.5 text-sm font-semibold text-ink">{registration.contactNumber}</dd>
                </div>
              </div>
              <div className="flex items-start gap-3 py-3">
                <span className="detail-icon" aria-hidden="true"><Clock3 size={16} /></span>
                <div className="min-w-0">
                  <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Registered</dt>
                  <dd className="mt-0.5 text-sm font-semibold text-ink">{dateLabel(registration.registeredAt)}</dd>
                </div>
              </div>
            </dl>
          </section>
        </div>

        <section className="bento-card self-start">
          <div className="flex items-center justify-between gap-3">
            <div>
              <p className="text-[10px] font-bold uppercase tracking-[0.14em] text-slate-400">Private files</p>
              <h2 className="mt-1 text-lg font-semibold text-ink">Verification documents</h2>
            </div>
            <span className="inline-flex min-h-6 items-center rounded-full bg-cyan-50 px-2.5 text-xs font-bold text-cyan-700">{existing.length}/5</span>
          </div>
          <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-slate-100" role="progressbar" aria-valuemin={0} aria-valuemax={5} aria-valuenow={existing.length + documents.length} aria-label="Verification documents attached">
            <span className="doc-progress block h-full rounded-full bg-gradient-to-r from-[#22B8CF] to-[#0891B2]" style={{ width: `${documentProgress}%` }} />
          </div>
          {missingRequired.length > 0 ? (
            <p className="mt-2 rounded-xl bg-amber-50 px-3 py-2 text-xs font-medium text-amber-800" role="status">
              Missing required document types: {missingRequired.map(documentTypeLabel).join(', ')}.{canEdit ? ' Attach them when you resubmit.' : ' The administrator may request them.'}
            </p>
          ) : (
            <p className="mt-2 text-xs font-medium text-emerald-700">All required document types are attached.</p>
          )}

          {existing.length === 0 ? (
            <p className="mt-4 rounded-2xl border border-dashed border-slate-200 bg-slate-50/60 px-4 py-6 text-center text-sm text-slate-500">No documents are attached.</p>
          ) : (
            <ul className="mt-4 divide-y divide-line/70">
              {existing.map((doc) => (
                <li key={doc.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                  <div className="flex min-w-0 flex-1 items-center gap-3">
                    <span className="file-chip" aria-hidden="true"><FileText size={16} /></span>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-ink">{doc.originalFilename}</p>
                      <p className="text-xs text-slate-500">{documentTypeLabel(doc.documentType)} · {doc.contentType} · {(doc.sizeBytes / (1024 * 1024)).toFixed(2)} MB</p>
                    </div>
                  </div>
                  <div className="flex shrink-0 gap-1">
                    <button type="button" onClick={() => download(doc)} className="inline-flex min-h-9 items-center gap-1 rounded-lg px-2.5 text-xs font-semibold text-cyan-700 hover:bg-cyan-50"><Download size={14} />Open</button>
                    {canEdit && doc.documentType !== 'OTHER' && <button type="button" disabled={busy} onClick={() => replaceDocument(doc)} className="min-h-9 rounded-lg px-2 text-xs font-semibold text-cyan-700 hover:bg-cyan-50">Replace</button>}
                    {canEdit && <button type="button" disabled={busy} onClick={() => setPendingRemoval(doc)} className="min-h-9 rounded-lg px-2 text-xs font-semibold text-rose-700 hover:bg-rose-50">Remove</button>}
                  </div>
                </li>
              ))}
            </ul>
          )}

          {existing.length < 5 && (
            <div className="mt-3 rounded-2xl border border-dashed border-slate-200 px-4 py-3 text-center text-xs text-slate-400">
              Space for {5 - existing.length} more document{5 - existing.length === 1 ? '' : 's'}
            </div>
          )}
          <p className="mt-3 flex items-start gap-1.5 text-xs leading-5 text-slate-400"><ShieldCheck size={13} className="mt-0.5 shrink-0" />Documents are downloaded through the authenticated API; no public file URL is used.</p>

          {canEdit && (
            <form id="edit-registration" onSubmit={resubmit} className="mt-6 space-y-4 border-t border-line pt-5">
              <div>
                <h3 className="font-semibold text-ink">Edit and resubmit</h3>
                <p className="mt-1 text-xs leading-5 text-slate-500">Update the shop details and/or documents requested by the administrator.</p>
              </div>
              <TextField label="Shop name" required maxLength={160} value={form.shopName} onChange={update('shopName')} />
              <label className="field-label">Business type
                <select value={form.businessType} onChange={update('businessType')} className="field-input mt-1.5" required>
                  <option value="">Choose a business type</option>
                  {BUSINESS_TYPES.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
                </select>
              </label>
              <TextAreaField label="Short description" maxLength={300} rows={2} value={form.description} onChange={update('description')} />
              <TextAreaField label="Shop address" required maxLength={500} rows={3} value={form.address} onChange={update('address')} />
              <MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} />
              <TextField label="Contact number" required type="tel" minLength={7} maxLength={32} value={form.contactNumber} onChange={update('contactNumber')} />
              <TextField label="Business email" required type="email" maxLength={254} value={form.businessEmail} onChange={update('businessEmail')} />
              <TextField label="Owner full name" required maxLength={160} value={form.ownerFullName} onChange={update('ownerFullName')} />
              <div className="grid gap-3 sm:grid-cols-2">
                <TextField label="Latitude" required type="number" step="any" min="-90" max="90" value={form.latitude} onChange={update('latitude')} />
                <TextField label="Longitude" required type="number" step="any" min="-180" max="180" value={form.longitude} onChange={update('longitude')} />
              </div>
              <DocumentSlots documents={documents} existingDocuments={existing} onSelect={selectDocument} onClear={clearDocument} />
              <button disabled={busy} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-[#0A1F3C] px-4 text-sm font-semibold text-white hover:bg-[#0F2A52] disabled:opacity-60">{busy ? 'Resubmitting…' : 'Resubmit for review'}</button>
            </form>
          )}
          {status !== 'ACTIVE' && status !== 'WITHDRAWN' && (
            <button type="button" disabled={busy} onClick={() => setPendingWithdraw(true)} className="mt-4 inline-flex min-h-10 items-center gap-1.5 rounded-lg px-3 text-xs font-semibold text-rose-700 hover:bg-rose-50">Withdraw application</button>
          )}
        </section>
      </div>
      <section className="bento-card mt-5">
        <h2 className="card-title">Review history</h2>
        <p className="mt-1 text-sm text-slate-500">Every submission, request for changes, and decision recorded for this application.</p>
        <ReviewHistory entries={history} />
      </section>
    </>)}
    {pendingWithdraw && <ConfirmDialog
      title="Withdraw this application?"
      message={`Withdraw the application for ${registration.shopName}? Its documents stay on record for audit, but you can start a new application.`}
      confirmLabel="Withdraw"
      cancelLabel="Keep application"
      tone="danger"
      loading={busy}
      onConfirm={withdraw}
      onCancel={() => setPendingWithdraw(false)}
      formatError={apiErrorMessage}
    />}
    {pendingRemoval && <ConfirmDialog
      title="Remove verification document?"
      message={`Remove "${pendingRemoval.originalFilename}" from ${registration.shopName}? This cannot be undone.`}
      confirmLabel="Remove"
      cancelLabel="Cancel"
      tone="danger"
      loading={busy}
      onConfirm={() => remove(pendingRemoval)}
      onCancel={() => setPendingRemoval(null)}
      formatError={apiErrorMessage}
    />}
  </>;
}

function municipalityFromAddress(address) {
  const haystack = String(address || '').toLowerCase();
  return CEBU_MUNICIPALITIES.find((name) => haystack.includes(name.toLowerCase())) || '';
}

function ShopProfilePage({ embedded = false }) {
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({ name: '', address: '', municipality: '', province: DEFAULT_PROVINCE, contactNumber: '', latitude: '', longitude: '' });
  const [pendingImage, setPendingImage] = useState(null);
  const [cropSource, setCropSource] = useState(null);
  const imageInputRef = useRef(null);
  const [hours, setHours] = useState(() => normalizeSchedule(null));
  const [hoursConfigured, setHoursConfigured] = useState(false);
  const [showMap, setShowMap] = useState(false);
  const [geoStatus, setGeoStatus] = useState('');
  const [geoBusy, setGeoBusy] = useState(false);
  const [pinPlace, setPinPlace] = useState('');
  const [pinWarning, setPinWarning] = useState('');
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
          municipality: data.municipality || municipalityFromAddress(data.address),
          province: data.province || DEFAULT_PROVINCE,
          contactNumber: data.contactNumber || '',
          latitude: data.latitude != null ? String(data.latitude) : '',
          longitude: data.longitude != null ? String(data.longitude) : '',
        });
        setHours(normalizeSchedule(data.openHours));
        setHoursConfigured(Array.isArray(data.openHours) && data.openHours.length > 0);
        setShowMap(data.latitude != null && data.longitude != null);
      }
    }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  // Object URLs created for a pending crop belong to this page; revoke them on
  // replacement and on unmount so a cancelled edit leaves nothing behind.
  useEffect(() => () => {
    if (pendingImage?.url) URL.revokeObjectURL(pendingImage.url);
  }, [pendingImage]);

  const imagePreview = pendingImage
    ? pendingImage.url
    : profile?.profileImageUrl
      ? new URL(profile.profileImageUrl, api.defaults.baseURL || window.location.origin).toString()
      : '';

  const update = (key) => (e) => setForm((prev) => ({ ...prev, [key]: e.target.value }));
  const updateMunicipality = (e) => setForm((prev) => ({ ...prev, municipality: e.target.value, province: prev.province || DEFAULT_PROVINCE }));

  const selectProfileImage = (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    const supportedType = new Set(['image/jpeg', 'image/png', 'image/webp']);
    const supportedName = /\.(jpe?g|png|webp)$/i.test(file.name);
    if (file.size > 2 * 1024 * 1024) {
      setError('The shop image must be 2 MB or smaller.');
      return;
    }
    if (!supportedName || (file.type && !supportedType.has(file.type))) {
      setError('Choose a JPG, PNG, or WebP image.');
      return;
    }
    setError('');
    setNotice('');
    setCropSource({ src: URL.createObjectURL(file), name: file.name, owned: true });
  };

  const closeCropModal = () => {
    if (cropSource?.owned && cropSource.src?.startsWith('blob:')) URL.revokeObjectURL(cropSource.src);
    setCropSource(null);
  };

  const applyCrop = (blob) => {
    setPendingImage({ blob, url: URL.createObjectURL(blob), name: cropSource?.name || 'shop-image.webp' });
    if (cropSource?.owned && cropSource.src?.startsWith('blob:')) URL.revokeObjectURL(cropSource.src);
    setCropSource(null);
  };

  const adjustCurrentImage = () => {
    if (!imagePreview) return;
    setCropSource({ src: imagePreview, name: pendingImage?.name || 'Current shop image', owned: false });
  };

  const removeProfileImage = async () => {
    setBusy(true); setError(''); setNotice('');
    try {
      const { data } = await api.delete('/api/shops/mine/profile-image');
      setProfile(data);
      setPendingImage(null);
      if (imageInputRef.current) imageInputRef.current.value = '';
      setNotice('Shop image removed.');
      window.dispatchEvent(new Event('spindletrack:shop-image-changed'));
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
        if (!isValidPhCoordinate(lat, lng)) {
          setGeoStatus('Your current location is outside the Philippines. Pick the shop pin on the map or enter coordinates manually.');
          return;
        }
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

  // Reverse geocode the pin (debounced) so the owner sees where it landed and
  // gets a non-blocking warning when it sits in a different municipality.
  useEffect(() => {
    const lat = parseFloat(form.latitude);
    const lng = parseFloat(form.longitude);
    if (!isValidPhCoordinate(lat, lng)) { setPinPlace(''); setPinWarning(''); return undefined; }
    let active = true;
    const timer = window.setTimeout(() => {
      reverseGeocode({ lat, lng })
        .then((geo) => {
          if (!active) return;
          const detected = String(geo?.municipality || '').trim();
          setPinPlace(detected);
          const typed = String(form.municipality || '').trim();
          setPinWarning(typed && detected && typed.toLowerCase() !== detected.toLowerCase()
            ? `This pin looks far from ${typed}. Please confirm the location.`
            : '');
        })
        .catch(() => { if (active) { setPinPlace(''); setPinWarning(''); } });
    }, 700);
    return () => { active = false; window.clearTimeout(timer); };
  }, [form.latitude, form.longitude, form.municipality]);

  const findAddressOnMap = async () => {
    if (!form.municipality) { setGeoStatus('Choose a municipality or city first, then look up the address.'); return; }
    const query = [form.address, form.municipality, form.province || DEFAULT_PROVINCE, 'Philippines'].filter(Boolean).join(', ');
    setGeoBusy(true); setGeoStatus('Looking up the address on the map…');
    try {
      const { data } = await api.get('/api/shops/mine/geocode', { params: { q: query } });
      const lat = Number(data?.latitude);
      const lng = Number(data?.longitude);
      if (data?.latitude == null || data?.longitude == null || !Number.isFinite(lat) || !Number.isFinite(lng)) {
        setGeoStatus('No map match was found. Click the map or enter coordinates manually.');
        return;
      }
      if (!isValidPhCoordinate(lat, lng)) {
        setGeoStatus('The address lookup found a point outside the Philippines. Choose a Philippine municipality or place the pin manually.');
        return;
      }
      setForm((prev) => ({ ...prev, latitude: String(lat.toFixed(7)), longitude: String(lng.toFixed(7)) }));
      setShowMap(true);
      setGeoStatus('Address found on the map. Drag the pin to fine-tune the exact shop location.');
    } catch {
      setGeoStatus('Address lookup is unavailable. Click the map or enter coordinates manually.');
    } finally { setGeoBusy(false); }
  };

  const toggleHoursDay = (day) => {
    setHours((prev) => prev.map((row) => (row.day === day ? { ...row, closed: !row.closed } : row)));
    setHoursConfigured(true);
  };

  const setHoursTime = (day, key, value) => {
    setHours((prev) => prev.map((row) => (row.day === day ? { ...row, [key]: value } : row)));
    setHoursConfigured(true);
  };

  const copyHoursToAllDays = () => {
    const template = hours.find((row) => !row.closed) || hours[0];
    setHours((prev) => prev.map((row) => ({ ...row, closed: false, open: template.open, close: template.close })));
    setHoursConfigured(true);
  };

  const openAllDay = () => {
    setHours((prev) => prev.map((row) => ({ ...row, closed: false, open: '00:00', close: '23:59' })));
    setHoursConfigured(true);
  };

  const clearHours = () => {
    setHours(normalizeSchedule(null));
    setHoursConfigured(false);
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
    if (hasLat && !isValidPhCoordinate(lat, lng)) {
      const issue = phCoordinateIssue(lat, lng);
      setError(issue === 'swapped'
        ? 'Latitude and longitude look swapped. Latitude must be between 4.5 and 21.5, longitude between 116 and 127.'
        : `Shop coordinates must be inside the Philippines (latitude ${PH_BOUNDS.minLat} to ${PH_BOUNDS.maxLat}, longitude ${PH_BOUNDS.minLng} to ${PH_BOUNDS.maxLng}).`);
      setBusy(false);
      return;
    }
    if (hoursConfigured) {
      const invalid = hours.find((row) => !row.closed && (!row.open || !row.close || row.close <= row.open));
      if (invalid) {
        setError(`On ${invalid.label}, the closing time must be after the opening time.`);
        setBusy(false);
        return;
      }
    }
    try {
      const { data } = await api.put('/api/shops/mine', {
        name: form.name, address: form.address, contactNumber: form.contactNumber,
        municipality: form.municipality || null, province: form.province || null,
        latitude: lat, longitude: lng,
        openHours: hoursConfigured
          ? hours.map(({ day, closed, open, close }) => ({ day, closed, open, close }))
          : [],
      });
      let savedProfile = data;
      if (pendingImage) {
        try {
          const payload = new FormData();
          payload.append('image', pendingImage.blob, pendingImage.name || 'shop-image.webp');
          const upload = await api.post('/api/shops/mine/profile-image', payload);
          savedProfile = upload.data;
          setPendingImage(null);
          if (imageInputRef.current) imageInputRef.current.value = '';
          window.dispatchEvent(new Event('spindletrack:shop-image-changed'));
        } catch (reason) {
          setError(apiErrorMessage(reason, 'The shop profile was saved, but the shop image could not be uploaded.'));
        }
      }
      setProfile(savedProfile);
      setForm({
        name: savedProfile.name, address: savedProfile.address, contactNumber: savedProfile.contactNumber,
        municipality: savedProfile.municipality || '',
        province: savedProfile.province || DEFAULT_PROVINCE,
        latitude: savedProfile.latitude != null ? String(savedProfile.latitude) : '',
        longitude: savedProfile.longitude != null ? String(savedProfile.longitude) : '',
      });
      setHours(normalizeSchedule(savedProfile.openHours));
      setHoursConfigured(Array.isArray(savedProfile.openHours) && savedProfile.openHours.length > 0);
      setNotice('Shop profile updated.');
    } catch (e2) { setError(apiErrorMessage(e2)); } finally { setBusy(false); }
  };

  const clearCoords = () => setForm((prev) => ({ ...prev, latitude: '', longitude: '' }));

  const previewLat = parseFloat(form.latitude);
  const previewLng = parseFloat(form.longitude);
  const bothCoordsTyped = form.latitude.trim() !== '' && form.longitude.trim() !== '';
  const coordsValid = bothCoordsTyped && isValidPhCoordinate(previewLat, previewLng);
  const coordinateIssue = bothCoordsTyped && !coordsValid ? phCoordinateIssue(previewLat, previewLng) : null;
  const coordinateMessage = coordinateIssue === 'swapped'
    ? 'Latitude and longitude look swapped. Latitude must be 4.5 to 21.5 and longitude 116 to 127.'
    : coordinateIssue
      ? `These coordinates are outside the Philippines (latitude ${PH_BOUNDS.minLat} to ${PH_BOUNDS.maxLat}, longitude ${PH_BOUNDS.minLng} to ${PH_BOUNDS.maxLng}).`
      : (form.latitude.trim() === '') !== (form.longitude.trim() === '')
        ? 'Enter both latitude and longitude, or leave both empty.'
        : '';

  if (loading) return <LoadingState label="Loading shop profile…" />;
  return <>
    {!embedded && <PageHeading eyebrow="Owner workspace" title="Shop profile" description="Edit the name, address, contact number, and optional map location for your shop." />}
    {embedded && <p className="mb-5 text-sm text-slate-500">Edit the name, address, contact number, and optional map location for your shop.</p>}
    {error && <ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />}
    {!profile ? !error && <EmptyState icon={Store} title="Shop profile unavailable">No profile is available for this account.</EmptyState> : <div className="mx-auto max-w-5xl">
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-7">
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-5"><div className="flex items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-xl bg-brand-50 text-brand"><Store size={21} /></span><div><h2 className="font-semibold">Shop profile</h2><p className="text-xs text-slate-500">Changes are limited to your assigned shop.</p></div></div><StatusPill status={profile.status} /></div>
        <section aria-label="Shop image" className="mb-6 flex flex-wrap items-center gap-4 rounded-2xl border border-dashed border-cyan-300 bg-cyan-50/40 p-4">
          <ShopAvatar src={imagePreview} name={profile.name} size={96} shape="square" className="border border-cyan-200 bg-white" />
          <div className="min-w-0 flex-1">
            <h3 className="text-sm font-semibold text-slate-800">Shop image</h3>
            <p className="mt-1 text-xs leading-5 text-slate-500">Choose a JPG, PNG, or WebP image up to 2 MB, then crop, zoom, and rotate it. The square is used for both the circular avatar and the card cover.</p>
            <input ref={imageInputRef} type="file" accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp" onChange={selectProfileImage} className="sr-only" aria-label="Choose a shop image" />
            <div className="mt-3 flex flex-wrap gap-2">
              <button type="button" disabled={busy} onClick={() => imageInputRef.current?.click()} className="btn-secondary min-h-10 px-3 text-xs"><ImagePlus size={15} className="text-brand" />{imagePreview ? 'Replace image' : 'Choose image'}</button>
              {imagePreview && <button type="button" disabled={busy} onClick={adjustCurrentImage} className="btn-secondary min-h-10 px-3 text-xs">Adjust</button>}
              {profile.profileImageUrl && <button type="button" disabled={busy} onClick={removeProfileImage} className="btn-danger min-h-10 px-3 text-xs"><Trash2 size={14} />Remove image</button>}
            </div>
            {pendingImage && <p className="mt-2 truncate text-xs font-medium text-cyan-700">New image ready — it is saved with your changes.</p>}
          </div>
        </section>
        {notice && <p role="status" className="mb-5 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
        {(!form.municipality || !coordsValid) && <div role="note" className="mb-5 flex items-start gap-3 rounded-2xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900"><AlertTriangle size={18} className="mt-0.5 shrink-0" /><p>Set your shop&rsquo;s municipality and map pin below so customers can find you in &ldquo;Near me&rdquo; searches with accurate distances.</p></div>}
        <form onSubmit={save}>
          <div className="grid gap-5 lg:grid-cols-2">
            <section className="rounded-2xl border border-slate-200 p-4 sm:p-5"><div className="mb-4"><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Shop identity</p><p className="mt-1 text-xs text-slate-500">The public name and contact number customers will see.</p></div><div className="space-y-4"><TextField label="Shop name" required maxLength={160} value={form.name} onChange={update('name')} /><TextField label="Contact number" required type="tel" minLength={7} maxLength={32} value={form.contactNumber} onChange={update('contactNumber')} /></div></section>
            <section className="rounded-2xl border border-slate-200 p-4 sm:p-5"><div className="mb-4"><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Address</p><p className="mt-1 text-xs text-slate-500">Use the address and municipality where the shop operates.</p></div><div className="space-y-4"><TextAreaField label="Shop address" required maxLength={500} rows={3} value={form.address} onChange={update('address')} /><MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} /></div></section>
          </div>
          <section className="mt-5 rounded-2xl border border-slate-200 p-4 sm:p-5"><div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Map location</p><p className="mt-1 text-xs text-slate-500">Optional location used for the public directory and distance search.</p>{profile.latitude != null && <p className="mt-2 text-xs text-slate-500">Saved coordinates: {Number(profile.latitude).toFixed(5)}, {Number(profile.longitude).toFixed(5)}</p>}</div><div className="flex flex-wrap gap-2"><button type="button" onClick={useMyLocation} className="btn-secondary min-h-9 px-3 text-xs"><MapPin size={14} className="text-brand" />Use my location</button><button type="button" onClick={findAddressOnMap} disabled={geoBusy} className="btn-secondary min-h-9 px-3 text-xs">{geoBusy ? <LoaderCircle size={14} className="animate-spin" /> : <Search size={14} className="text-brand" />}{geoBusy ? 'Finding…' : 'Find on map'}</button><button type="button" onClick={() => setShowMap((v) => !v)} className="min-h-9 rounded-xl border border-brand-200 px-3 text-xs font-semibold text-brand-800 hover:bg-brand-50">{showMap ? 'Hide map' : 'Pick on map'}</button>{(form.latitude || form.longitude) && <button type="button" onClick={clearCoords} className="btn-danger min-h-9 px-3 text-xs">Clear</button>}</div></div>{geoStatus && <p className="mt-2 text-xs text-slate-500" role="status">{geoStatus}</p>}<div className="mt-4 grid gap-3 sm:grid-cols-2"><label className="block text-xs font-medium text-slate-700">Latitude <span className="font-normal text-slate-400">({PH_BOUNDS.minLat} to {PH_BOUNDS.maxLat})</span><input type="number" step="any" min={PH_BOUNDS.minLat} max={PH_BOUNDS.maxLat} value={form.latitude} onChange={update('latitude')} placeholder="e.g. 10.3772" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label><label className="block text-xs font-medium text-slate-700">Longitude <span className="font-normal text-slate-400">({PH_BOUNDS.minLng} to {PH_BOUNDS.maxLng})</span><input type="number" step="any" min={PH_BOUNDS.minLng} max={PH_BOUNDS.maxLng} value={form.longitude} onChange={update('longitude')} placeholder="e.g. 123.9578" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label></div>{coordinateMessage && <p role="alert" className="mt-2 text-xs font-medium text-rose-700">{coordinateMessage}</p>}{coordsValid && <p className="mt-2 text-xs font-medium text-emerald-700">Pin set at {previewLat.toFixed(5)}, {previewLng.toFixed(5)}.{pinPlace ? ` Pinned near ${pinPlace}.` : ''}</p>}{coordsValid && pinWarning && <p role="alert" className="mt-2 flex items-start gap-2 rounded-xl bg-amber-50 px-3 py-2 text-xs font-medium text-amber-900"><AlertTriangle size={14} className="mt-0.5 shrink-0" aria-hidden="true" />{pinWarning}</p>}{showMap && <div className="mt-4"><p className="mb-2 text-xs text-slate-500">Click anywhere on the map or drag the pin to set your shop's location.</p><LocationPickerWrapper lat={coordsValid ? previewLat : null} lng={coordsValid ? previewLng : null} onChange={handleMapChange} /></div>}</section>
          <section className="mt-5 rounded-2xl border border-slate-200 p-4 sm:p-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Open hours</p>
                <p className="mt-1 text-xs text-slate-500">Shown on your public shop page. When unset, customers see &ldquo;Hours not set&rdquo;.</p>
              </div>
              <div className="flex flex-wrap gap-2">
                {hoursConfigured && <button type="button" onClick={clearHours} className="btn-secondary min-h-9 px-3 text-xs">Clear hours</button>}
                <button type="button" onClick={copyHoursToAllDays} className="btn-secondary min-h-9 px-3 text-xs">Copy to all days</button>
                <button type="button" onClick={openAllDay} className="btn-secondary min-h-9 px-3 text-xs"><Clock3 size={13} />Open 24 hours</button>
              </div>
            </div>
            {!hoursConfigured && (
              <p role="note" className="mt-3 rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-500">Hours are not set. Turn on any day to publish a weekly schedule.</p>
            )}
            <div className="mt-3">
              {hours.map((row) => {
                const isClosed = !hoursConfigured || row.closed;
                const invalid = !isClosed && row.open && row.close && row.close <= row.open;
                return (
                  <div key={row.day} className={`hours-row ${isClosed ? 'is-closed' : ''}`}>
                    <span className="text-sm font-medium text-ink">{WEEKDAY_LABELS[row.day]}</span>
                    <button
                      type="button"
                      role="switch"
                      aria-checked={!isClosed}
                      aria-label={`${WEEKDAY_LABELS[row.day]} ${isClosed ? 'closed' : 'open'}`}
                      onClick={() => toggleHoursDay(row.day)}
                      className="hours-toggle"
                    />
                    <div className="hours-times flex flex-wrap items-center gap-2">
                      <label className="flex items-center gap-1.5 text-xs text-slate-500">
                        <span className="sr-only">{WEEKDAY_LABELS[row.day]} opening time</span>
                        <input
                          type="time"
                          value={row.open}
                          disabled={isClosed}
                          onChange={(event) => setHoursTime(row.day, 'open', event.target.value)}
                          className="min-h-9 rounded-lg border border-slate-300 bg-white px-2 text-sm outline-none focus:border-cyan-500 focus:ring-4 focus:ring-cyan-100"
                        />
                      </label>
                      <span className="text-xs text-slate-400">to</span>
                      <label className="flex items-center gap-1.5 text-xs text-slate-500">
                        <span className="sr-only">{WEEKDAY_LABELS[row.day]} closing time</span>
                        <input
                          type="time"
                          value={row.close}
                          disabled={isClosed}
                          aria-invalid={invalid || undefined}
                          onChange={(event) => setHoursTime(row.day, 'close', event.target.value)}
                          className={`min-h-9 rounded-lg border bg-white px-2 text-sm outline-none focus:ring-4 ${invalid ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-100' : 'border-slate-300 focus:border-cyan-500 focus:ring-cyan-100'}`}
                        />
                      </label>
                      <span className={`text-xs font-semibold ${isClosed ? 'text-slate-400' : 'text-cyan-700'}`}>{isClosed ? 'Closed' : 'Open'}</span>
                    </div>
                    {invalid && <p style={{ gridColumn: '1 / -1' }} className="text-xs font-medium text-rose-600">Closing time must be after opening time.</p>}
                  </div>
                );
              })}
            </div>
          </section>
          <footer className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-5"><p className="text-xs text-slate-400">Changes apply to your assigned shop.</p><button disabled={busy} className="btn-primary min-h-11 px-5">{busy ? 'Saving…' : <><Check size={16} />Save changes</>}</button></footer>
        </form>
      </section>
    </div>}
    {cropSource && (
      <ImageCropModal
        imageSrc={cropSource.src}
        fileName={cropSource.name}
        onCancel={closeCropModal}
        onApply={applyCrop}
      />
    )}
  </>;
}

function AdminKpi({ label, value, caption, icon: Icon, tone = 'cyan', navy = false, loading }) {
  return (
    <section className={`admin-kpi ${navy ? 'is-navy' : ''}`}>
      <span className={`admin-kpi-icon ${tone === 'amber' ? 'is-amber' : tone === 'emerald' ? 'is-emerald' : ''}`} aria-hidden="true"><Icon size={18} /></span>
      <div>
        <p className={`text-[11px] font-bold uppercase tracking-[0.12em] ${navy ? 'text-cyan-100' : 'text-slate-500'}`}>{label}</p>
        <p className={`mt-1 text-3xl font-extrabold tabular-nums ${navy ? 'text-white' : 'text-[#0A1F3C]'}`}>{loading ? '\u2014' : value}</p>
      </div>
      <p className={`text-xs leading-5 ${navy ? 'text-white/65' : 'text-slate-500'}`}>{caption}</p>
    </section>
  );
}

function AdminShopsPage() {
  const [searchParams] = useSearchParams();
  const [statusFilter, setStatusFilter] = useState(searchParams.get('status') || '');
  const [query, setQuery] = useState('');
  const [submittedQuery, setSubmittedQuery] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [overview, setOverview] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  useEffect(() => {
    let active = true;
    api.get('/api/admin/shops', { params: { page: 0 } })
      .then(async ({ data: first }) => {
        const firstRows = first?.content || [];
        const size = first?.size || 20;
        const total = first?.totalElements || firstRows.length;
        const pages = Math.min(25, Math.max(1, Math.ceil(total / size)));
        const rest = pages > 1
          ? await Promise.all(Array.from({ length: pages - 1 }, (_, index) => (
            api.get('/api/admin/shops', { params: { page: index + 1 } })
              .then(({ data: result }) => result?.content || [])
              .catch(() => [])
          )))
          : [];
        if (active) setOverview([...firstRows, ...rest.flat()]);
      })
      .catch(() => { if (active) setOverview([]); });
    return () => { active = false; };
  }, [reload]);
  useEffect(() => { let active = true; setLoading(true); setError(''); api.get('/api/admin/shops', { params: { ...(statusFilter ? { status: statusFilter } : {}), ...(submittedQuery ? { search: submittedQuery } : {}), page } }).then(({ data: result }) => { if (active) setData(result); }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [statusFilter, submittedQuery, page, reload]);
  const doSearch = (e) => { e.preventDefault(); setPage(0); setSubmittedQuery(query.trim()); };
  const rows = data?.content || []; const size = data?.size || 20; const total = data?.totalElements || 0; const pages = Math.max(1, Math.ceil(total / size));
  const stats = overview ? {
    total: overview.length,
    active: overview.filter((shop) => shop.status === 'ACTIVE').length,
    pending: overview.filter((shop) => shop.status === 'PENDING').length,
    orders: overview.reduce((sum, shop) => sum + (Number(shop.orderCount) || 0), 0),
  } : null;
  return <>
    <PageHeading eyebrow="Platform administration" title="Shops" description="Review shop profiles, owners, staff, documents and aggregate counts." />
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <AdminKpi navy icon={Store} label="Total shops" value={<CountUp value={stats?.total ?? 0} fromZero />} caption="All registered shop profiles." loading={!stats} />
      <AdminKpi icon={Check} tone="emerald" label="Active" value={<CountUp value={stats?.active ?? 0} fromZero />} caption="Visible in the public directory." loading={!stats} />
      <AdminKpi icon={Clock3} tone="amber" label="Pending" value={<CountUp value={stats?.pending ?? 0} fromZero />} caption="Registrations awaiting review." loading={!stats} />
      <AdminKpi icon={Package} label="Total orders" value={<CountUp value={stats?.orders ?? 0} fromZero />} caption="Aggregate count across all shops." loading={!stats} />
    </div>
    <section className="bento-card mt-4">
      <form onSubmit={doSearch} className="grid gap-3 sm:grid-cols-[minmax(220px,1fr)_200px_auto]">
        <label className="relative block">
          <span className="sr-only">Search shops</span>
          <Search size={17} className="absolute left-3 top-3.5 text-slate-400" />
          <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search shop name, owner or email" className="field-input pl-10" />
        </label>
        <label>
          <span className="sr-only">Filter by status</span>
          <select value={statusFilter} onChange={(e) => { setPage(0); setStatusFilter(e.target.value); }} className="field-input">
            <option value="">All statuses · Pending first</option>
            {['PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'REJECTED', 'WITHDRAWN', 'DEACTIVATED'].map((s) => <option key={s} value={s}>{prettyStatus(s)}</option>)}
          </select>
        </label>
        <button className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#0A1F3C] px-5 text-sm font-semibold text-white transition hover:bg-[#123A6B]"><Search size={16} aria-hidden="true" />Search</button>
      </form>
    </section>
    <div className="mt-4">
      {error && <ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />}
      {loading ? <LoadingState label="Loading shops…" /> : error ? null : !rows.length ? <div className="mt-4"><EmptyState icon={Store} title="No shops found">Try changing the search or status filter.</EmptyState></div> : <>
        <section className="mt-4 overflow-hidden rounded-[20px] border border-[#E3EAF2] bg-white shadow-soft">
          <div className="flex items-center justify-between border-b border-[#EEF3F9] px-5 py-4">
            <div><h2 className="card-title">Shop registrations</h2><p className="mt-0.5 text-xs text-slate-500">{total} total</p></div>
            <span className="text-xs text-slate-500">Page {page + 1} of {pages}</span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[900px] text-left text-sm">
              <thead className="bg-[#F8FBFD] text-[10px] uppercase tracking-[.13em] text-slate-400">
                <tr><th className="px-5 py-3 font-bold">Shop</th><th className="px-4 py-3 font-bold">Owner</th><th className="px-4 py-3 font-bold">Registered</th><th className="px-4 py-3 font-bold">Status</th><th className="px-4 py-3 text-right font-bold">Staff</th><th className="px-4 py-3 text-right font-bold">Orders</th><th className="px-5 py-3" /></tr>
              </thead>
              <tbody className="divide-y divide-[#EEF3F9]">
                {rows.map((shop, index) => <tr key={shop.id} className="admin-row transition-colors hover:bg-[#F8FBFE]" style={{ '--row-delay': `${Math.min(index, 10) * 35}ms` }}>
                  <td className="px-5 py-4">
                    <div className="flex items-center gap-3">
                      <ShopAvatar src={shop.profileImageUrl} name={shop.name} size={40} />
                      <div className="min-w-0">
                        <Link className="block max-w-[230px] truncate font-semibold text-ink hover:text-cyan-700" to={`/admin/shops/${shop.id}`}>{shop.name}</Link>
                        <p className="admin-shop-id mt-0.5 max-w-[230px] truncate">ID {shop.id}</p>
                      </div>
                    </div>
                  </td>
                  <td className="px-4 py-4">
                    <p className="text-slate-700">{shop.ownerName || '—'}</p>
                    <p className="mt-0.5 max-w-[220px] truncate text-xs text-slate-500">{shop.ownerEmail || '—'}</p>
                  </td>
                  <td className="whitespace-nowrap px-4 py-4 text-slate-500">{dateLabel(shop.registrationDate)}</td>
                  <td className="px-4 py-4"><StatusPill status={shop.status} /></td>
                  <td className="px-4 py-4 text-right tabular-nums">{shop.staffCount}</td>
                  <td className="px-4 py-4 text-right tabular-nums">{orderCountLabel(shop.orderCount)}</td>
                  <td className="px-5 py-4"><Link to={`/admin/shops/${shop.id}`} className="admin-detail-pill">Details <ArrowRight size={13} aria-hidden="true" /></Link></td>
                </tr>)}
              </tbody>
            </table>
          </div>
          <div className="flex items-center justify-between gap-3 border-t border-[#EEF3F9] px-4 py-3">
            <p className="text-xs text-slate-500">Showing {rows.length} of {total}</p>
            <div className="flex gap-2">
              <button type="button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))} className="btn-secondary min-h-9 px-3 text-xs"><ChevronLeft size={15} />Previous</button>
              <button type="button" disabled={page + 1 >= pages} onClick={() => setPage((p) => Math.min(pages - 1, p + 1))} className="btn-secondary min-h-9 px-3 text-xs">Next<ChevronRight size={15} /></button>
            </div>
          </div>
        </section>
      </>}
    </div>
  </>;
}
function AdminShopDetailPage() {
  const { id } = useParams();
  const [shop, setShop] = useState(null); const [loading, setLoading] = useState(true); const [busy, setBusy] = useState(false);
  const [error, setError] = useState(''); const [reload, setReload] = useState(0); const [confirmAction, setConfirmAction] = useState('');
  const [rejectReason, setRejectReason] = useState(''); const [toast, setToast] = useState(null); const [copied, setCopied] = useState(false); const [history, setHistory] = useState([]);
  useEffect(() => {
    let active = true; setLoading(true); setError('');
    api.get(`/api/admin/shops/${id}`).then(({ data }) => { if (active) setShop(data); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    api.get(`/api/admin/shops/${id}/history`).then(({ data }) => { if (active) setHistory(data || []); }).catch(() => { if (active) setHistory([]); });
    return () => { active = false; };
  }, [id, reload]);
  const beginAction = (action) => { setRejectReason(''); setConfirmAction(action); };
  const doAction = async (action, body) => {
    setBusy(true); setError('');
    try {
      await api.post(`/api/admin/shops/${id}/${action}`, body || undefined);
      setConfirmAction(''); setRejectReason('');
      const result = action === 'approve' ? 'approved' : action === 'reject' ? 'rejected' : action === 'request-changes' ? 'sent back for changes' : action === 'deactivate' ? 'deactivated' : 'activated';
      setToast({ type: 'success', message: `Shop "${shop.name}" ${result}.${action === 'reject' || action === 'request-changes' ? ' The applicant can now view the reason and resubmit.' : ''}` });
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
  const copyShopId = async () => {
    try {
      await navigator.clipboard.writeText(shop.id);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1600);
    } catch { setCopied(false); }
  };
  const dialog = confirmAction ? {
    approve: { title: 'Approve shop?', message: `Approve "${shop?.name}"? The owner will be able to use the shop right away.`, confirmLabel: 'Approve', tone: 'default' },
    reject: { title: 'Reject shop?', message: `Reject "${shop?.name}"? Add a reason of up to 500 characters; the applicant will see it and may resubmit or withdraw.`, confirmLabel: 'Reject', tone: 'danger', reasonRequired: true },
    'request-changes': { title: 'Request changes?', message: `Send "${shop?.name}" back to the applicant with a reason of up to 500 characters. They can update and resubmit without losing their application.`, confirmLabel: 'Request changes', tone: 'default', reasonRequired: true },
    deactivate: { title: 'Deactivate shop?', message: `Deactivate "${shop?.name}"? The owner and staff will lose access to shop operations.`, confirmLabel: 'Deactivate', tone: 'danger' },
    activate: { title: 'Activate shop?', message: `Activate "${shop?.name}"? Shop operations will be restored.`, confirmLabel: 'Activate', tone: 'default' },
  }[confirmAction] : null;
  if (loading) return <LoadingState label="Loading shop details…" />;
  if (!shop) return <><Link to="/admin/shops" className="admin-back-link mb-5"><ArrowLeft size={16} aria-hidden="true" />Back to shops</Link><ErrorBanner error={error || 'Shop details are unavailable.'} onRetry={() => setReload((value) => value + 1)} /></>;
  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <Link to="/admin/shops" className="admin-back-link mb-4"><ArrowLeft size={16} aria-hidden="true" />Back to shops</Link>

    <section className="bento-card mb-4">
      <div className="flex flex-wrap items-start gap-4">
        <ShopAvatar src={shop.profileImageUrl} name={shop.name} size={56} />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="page-title">{shop.name}</h1>
            <StatusPill status={shop.status} />
          </div>
          <div className="relative mt-2 inline-flex max-w-full">
            <span className="admin-id-chip"><span className="truncate">ID {shop.id}</span><button type="button" onClick={copyShopId} aria-label="Copy shop ID" className="admin-copy-btn"><Copy size={13} aria-hidden="true" /></button></span>
            {copied && <span className="admin-copied-tip" role="status">Copied</span>}
          </div>
          <p className="mt-2 text-sm text-slate-500">{[shop.address, `Registered ${dateLabel(shop.registrationDate)}`].filter(Boolean).join(' · ')}</p>
        </div>
      </div>
    </section>

    {shop.possibleDuplicate && <div className="mb-4 rounded-2xl border border-amber-200 bg-amber-50 p-4" role="status"><p className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-amber-700"><AlertTriangle size={15} aria-hidden="true" />Possible duplicate</p><p className="mt-1 text-sm leading-6 text-amber-900">Another registered or pending shop uses the same name at a different address. Confirm this is a distinct business before approving.</p></div>}

    {error && <div className="mb-4"><ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} /></div>}

    <section className="bento-card mb-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="card-title">Shop actions</h2>
          <p className="mt-1 text-sm text-slate-500">Approve, reject, or change this shop&apos;s platform status.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {shop.status === 'PENDING' && <>
            <button disabled={busy} onClick={() => beginAction('approve')} className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-[#0A1F3C] px-4 text-sm font-semibold text-white transition hover:bg-[#123A6B] disabled:opacity-50"><BadgeCheck size={16} aria-hidden="true" />Approve</button>
            <button disabled={busy} onClick={() => beginAction('request-changes')} className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-amber-200 px-4 text-sm font-semibold text-amber-800 hover:bg-amber-50 disabled:opacity-50"><AlertTriangle size={16} aria-hidden="true" />Request changes</button>
            <button disabled={busy} onClick={() => beginAction('reject')} className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-rose-200 px-4 text-sm font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50">Reject</button>
          </>}
          {shop.status === 'CHANGES_REQUESTED' && <>
            <button disabled={busy} onClick={() => beginAction('reject')} className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-rose-200 px-4 text-sm font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50">Reject</button>
            <p className="text-sm text-slate-500">Waiting for the applicant to resubmit.</p>
          </>}
          {shop.status === 'ACTIVE' && <button disabled={busy} onClick={() => beginAction('deactivate')} className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-rose-200 px-4 text-sm font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50"><AlertTriangle size={16} aria-hidden="true" />Deactivate</button>}
          {shop.status === 'DEACTIVATED' && <button disabled={busy} onClick={() => beginAction('activate')} className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-[#0A1F3C] px-4 text-sm font-semibold text-white transition hover:bg-[#123A6B] disabled:opacity-50"><BadgeCheck size={16} aria-hidden="true" />Activate</button>}
          {!['PENDING', 'CHANGES_REQUESTED', 'ACTIVE', 'DEACTIVATED'].includes(shop.status) && <p className="text-sm text-slate-500">No status actions available for this shop.</p>}
        </div>
      </div>
    </section>

    <div className="grid gap-4 xl:grid-cols-3">
      <Card className="xl:col-span-2">
        <div className="flex items-center gap-2"><Store size={18} className="text-cyan-700" aria-hidden="true" /><h2 className="card-title">Shop profile</h2></div>
        <dl className="mt-5 grid gap-5 sm:grid-cols-2">
          <div><dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">Name</dt><dd className="mt-1 text-sm font-medium">{shop.name}</dd></div>
          <div><dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">Registered</dt><dd className="mt-1 text-sm">{dateLabel(shop.registrationDate)}</dd></div>
          <div><dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">Address</dt><dd className="mt-1 flex items-start gap-2 text-sm text-slate-700"><MapPin size={15} className="mt-0.5 shrink-0 text-slate-400" aria-hidden="true" />{shop.address}</dd></div>
          <div><dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">Contact</dt><dd className="mt-1 flex items-center gap-2 text-sm text-slate-700"><Phone size={15} className="shrink-0 text-slate-400" aria-hidden="true" />{shop.contactNumber}</dd></div>
          <div><dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">Terms consent</dt><dd className="mt-1 text-sm text-slate-700">{shop.termsVersion ? `Accepted version ${shop.termsVersion}${shop.termsAcceptedAt ? ` on ${dateLabel(shop.termsAcceptedAt)}` : ''}` : 'Not recorded (legacy application)'}</dd></div>
        </dl>
        {shop.rejectionReason && <div className={`mt-5 rounded-2xl p-4 ${shop.status === 'CHANGES_REQUESTED' ? 'bg-amber-50' : 'bg-rose-50'}`}><p className={`text-xs font-bold uppercase tracking-wide ${shop.status === 'CHANGES_REQUESTED' ? 'text-amber-700' : 'text-rose-700'}`}>{shop.status === 'CHANGES_REQUESTED' ? 'Changes requested' : 'Rejection reason'}</p><p className={`mt-1 text-sm leading-6 ${shop.status === 'CHANGES_REQUESTED' ? 'text-amber-900' : 'text-rose-900'}`}>{shop.rejectionReason}</p></div>}
      </Card>

      <section className="admin-counts-navy flex flex-col">
        <h2 className="card-title text-white">Shop counts</h2>
        <div className="mt-4 grid grid-cols-2 gap-3">
          <div className="admin-counts-tile"><p className="text-[11px] font-bold uppercase tracking-[0.12em] text-cyan-100">Staff</p><p className="mt-1 text-3xl font-extrabold tabular-nums text-white"><CountUp value={shop.staffCount || 0} /></p></div>
          <div className="admin-counts-tile"><p className="text-[11px] font-bold uppercase tracking-[0.12em] text-cyan-100">Orders</p><p className="mt-1 text-3xl font-extrabold tabular-nums text-white">{orderCountLabel(shop.orderCount)}</p></div>
        </div>
        <p className="mt-auto pt-4 text-xs leading-5 text-white/60">Counts only; no customer or order details are displayed.</p>
      </section>
    </div>

    <div className="mt-4 grid gap-4 xl:grid-cols-3">
      <Card>
        <div className="flex items-center gap-2"><UserRound size={18} className="text-cyan-700" aria-hidden="true" /><h2 className="card-title">Owner</h2></div>
        {shop.owner ? (
          <div className="mt-4">
            <div className="flex items-center gap-3">
              <span className="admin-initials h-12 w-12 text-sm" aria-hidden="true">{initialsOf(shop.owner.name)}</span>
              <div className="min-w-0"><p className="truncate text-sm font-semibold">{shop.owner.name}</p><p className="text-xs text-slate-500">Shop owner</p></div>
            </div>
            <p className="mt-3 flex items-center gap-2 break-all text-sm text-slate-500"><Mail size={15} className="shrink-0" aria-hidden="true" />{shop.owner.email}</p>
          </div>
        ) : <p className="mt-4 text-sm text-slate-500">No owner record is attached.</p>}
      </Card>

      <Card>
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2"><Users size={18} className="text-cyan-700" aria-hidden="true" /><h2 className="card-title">Staff</h2></div>
          <span className="admin-count-bubble">{shop.staff?.length || 0}</span>
        </div>
        {!shop.staff?.length ? <p className="mt-4 text-sm text-slate-500">No staff accounts.</p> : (
          <ul className="mt-3 divide-y divide-[#EEF3F9]">
            {shop.staff.map((person) => (
              <li key={person.id} className="flex items-center gap-3 py-3">
                <span className="admin-initials h-9 w-9 text-[11px]" aria-hidden="true">{initialsOf(person.name)}</span>
                <div className="min-w-0 flex-1">
                  <div className="flex items-center justify-between gap-2"><p className="truncate text-sm font-medium">{person.name}</p><StatusPill status={person.status} /></div>
                  <p className="mt-0.5 break-all text-xs text-slate-500">{person.email}</p>
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <Card>
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2"><FileCheck2 size={18} className="text-cyan-700" aria-hidden="true" /><h2 className="card-title">Documents</h2></div>
          <span className="admin-count-bubble">{shop.documents?.length || 0}</span>
        </div>
        {!shop.documents?.length ? <p className="mt-4 text-sm text-slate-500">No verification documents attached.</p> : (
          <ul className="mt-3 divide-y divide-[#EEF3F9]">
            {shop.documents.map((doc) => (
              <li key={doc.id} className="flex items-center gap-3 py-3">
                <span className="admin-doc-icon" aria-hidden="true"><FileText size={16} /></span>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-medium" title={doc.originalFilename}>{doc.originalFilename}</p>
                  <p className="text-xs text-slate-500">{documentTypeLabel(doc.documentType)} · {doc.contentType} · {(doc.sizeBytes / (1024 * 1024)).toFixed(2)} MB</p>
                </div>
                <button type="button" onClick={() => download(doc)} aria-label={`Open ${doc.originalFilename} through authenticated API`} className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-[#E8F9FB] text-cyan-800 transition hover:bg-[#D3F3F7]"><Download size={16} aria-hidden="true" /></button>
              </li>
            ))}
          </ul>
        )}
        <p className="mt-3 text-xs leading-5 text-slate-400">Opened via authenticated API; no public URLs.</p>
      </Card>
    </div>

    <Card className="mt-4">
      <h2 className="card-title">Review history</h2>
      <ReviewHistory entries={history} showActor />
    </Card>

    {dialog && <ConfirmDialog
      title={dialog.title}
      message={dialog.message}
      confirmLabel={dialog.confirmLabel}
      cancelLabel="Cancel"
      tone={dialog.tone}
      loading={busy}
      onConfirm={() => doAction(confirmAction, confirmAction === 'reject' || confirmAction === 'request-changes' ? { reason: rejectReason.trim() } : undefined)}
      onCancel={() => setConfirmAction('')}
      formatError={apiErrorMessage}
      reasonRequired={dialog.reasonRequired || false}
      reasonValue={rejectReason}
      onReasonChange={(event) => setRejectReason(event.target.value)}
    />}
  </>;
}
const ROLE_GUIDE = [
  { role: 'PLATFORM_ADMIN', label: 'Platform admin', description: 'Full platform oversight and approvals.', color: '#94A3B8' },
  { role: 'OWNER', label: 'Shop owner', description: 'Shop profile, staff and operations.', color: '#0A1F3C' },
  { role: 'STAFF', label: 'Staff', description: 'Assigned shop order operations.', color: '#22B8CF' },
  { role: 'CUSTOMER', label: 'Customer', description: 'Order tracking and shop ratings.', color: '#2563EB' },
];
const ROLE_BADGE_CLASS = { PLATFORM_ADMIN: 'role-admin', OWNER: 'role-owner', STAFF: 'role-staff', CUSTOMER: 'role-customer' };

function AdminUsersPage() {
  const [role, setRole] = useState(''); const [page, setPage] = useState(0); const [data, setData] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0); const [overview, setOverview] = useState(null);
  useEffect(() => {
    let active = true;
    api.get('/api/admin/users', { params: { page: 0 } })
      .then(async ({ data: first }) => {
        const normalized = normalizePagedRows(first);
        const firstRows = normalized?.content || [];
        const size = normalized?.size || 20;
        const total = normalized?.totalElements || firstRows.length;
        const pagesCount = Math.min(25, Math.max(1, Math.ceil(total / size)));
        const rest = pagesCount > 1
          ? await Promise.all(Array.from({ length: pagesCount - 1 }, (_, index) => (
            api.get('/api/admin/users', { params: { page: index + 1 } })
              .then(({ data: result }) => normalizePagedRows(result)?.content || [])
              .catch(() => [])
          )))
          : [];
        if (active) setOverview([...firstRows, ...rest.flat()]);
      })
      .catch(() => { if (active) setOverview([]); });
    return () => { active = false; };
  }, [reload]);
  useEffect(() => {
    let active = true; setLoading(true); setError('');
    api.get('/api/admin/users', { params: { ...(role ? { role } : {}), page } })
      .then(({ data: result }) => { if (active) setData(normalizePagedRows(result)); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [role, page, reload]);
  const rows = Array.isArray(data?.content) ? data.content : []; const size = data?.size || 20; const total = data?.totalElements || 0; const pages = Math.max(1, Math.ceil(total / size));
  const roleCounts = overview ? ROLE_GUIDE.reduce((acc, item) => ({ ...acc, [item.role]: overview.filter((user) => user.role === item.role).length }), {}) : null;
  const onlineCount = overview ? overview.filter((user) => user.online).length : null;
  return <>
    <PageHeading
      eyebrow="Platform administration"
      title="Users"
      description="Review account roles and current presence. Customer email addresses are not included."
      action={<span className="admin-status-pill"><span className="status-dot" aria-hidden="true" />{onlineCount == null ? '\u2014' : onlineCount} online now</span>}
    />
    <div className="grid gap-4 xl:grid-cols-[minmax(0,1fr)_300px]">
      <div className="min-w-0">
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
          <button type="button" aria-pressed={role === ''} onClick={() => { setRole(''); setPage(0); }} className={`admin-role-card ${role === '' ? 'is-active' : ''}`}>
            <span className={`text-[11px] font-bold uppercase tracking-[0.1em] ${role === '' ? 'text-cyan-100' : 'text-slate-500'}`}>All roles</span>
            <span className="admin-role-count">{overview ? overview.length : '\u2014'}</span>
          </button>
          {ROLE_GUIDE.map((item) => (
            <button key={item.role} type="button" aria-pressed={role === item.role} onClick={() => { setRole(item.role); setPage(0); }} className={`admin-role-card ${role === item.role ? 'is-active' : ''}`}>
              <span className={`flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-[0.1em] ${role === item.role ? 'text-cyan-100' : 'text-slate-500'}`}>
                <span className="admin-role-guide-dot" style={{ background: item.color }} aria-hidden="true" />{item.label}
              </span>
              <span className="admin-role-count">{roleCounts ? roleCounts[item.role] : '\u2014'}</span>
            </button>
          ))}
        </div>

        <div className="mt-4">
          {error && <ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} />}
          {loading ? <LoadingState label="Loading users…" /> : error ? null : !rows.length ? <EmptyState icon={Users} title="No users found">No accounts match this role filter.</EmptyState> : (
            <section className="overflow-hidden rounded-[20px] border border-[#E3EAF2] bg-white shadow-soft">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#EEF3F9] px-5 py-4">
                <div><h2 className="card-title">Account directory</h2><p className="mt-0.5 text-xs text-slate-500">{total} total accounts · {size} per page</p></div>
                <span className="text-xs text-slate-500">Page {page + 1} of {pages}</span>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full min-w-[760px] text-left text-sm">
                  <thead className="bg-[#F8FBFD] text-[10px] uppercase tracking-[.13em] text-slate-400">
                    <tr><th className="px-5 py-3 font-bold">Name</th><th className="px-4 py-3 font-bold">Email</th><th className="px-4 py-3 font-bold">Role</th><th className="px-4 py-3 font-bold">Presence</th><th className="px-5 py-3 font-bold">Last seen</th></tr>
                  </thead>
                  <tbody className="divide-y divide-[#EEF3F9]">
                    {rows.map((user, index) => (
                      <tr key={`${user.role}-${user.name || 'user'}-${index}`} className="admin-row transition-colors hover:bg-[#F8FBFE]" style={{ '--row-delay': `${Math.min(index, 10) * 35}ms` }}>
                        <td className="px-5 py-4">
                          <div className="flex items-center gap-3">
                            <span className="admin-shop-avatar" aria-hidden="true">{initialsOf(user.name)}</span>
                            <span className="min-w-0"><span className="block max-w-[190px] truncate font-semibold text-ink">{user.name || '—'}</span></span>
                          </div>
                        </td>
                        <td className="px-4 py-4">
                          {user.email ? <span className="block max-w-[220px] truncate text-slate-500" title={user.email}>{user.email}</span> : <span className="admin-mail-label">{user.role === 'CUSTOMER' ? 'Not displayed' : '—'}</span>}
                        </td>
                        <td className="px-4 py-4"><span className={`role-badge ${ROLE_BADGE_CLASS[user.role] || 'role-customer'}`}>{humanRole(user.role)}</span></td>
                        <td className="px-4 py-4"><span className={`admin-presence ${user.online ? 'is-online' : 'is-offline'}`}><span className="admin-presence-dot" aria-hidden="true" />{user.online ? 'Online' : 'Offline'}</span></td>
                        <td className="min-w-[150px] whitespace-nowrap px-5 py-4 text-xs text-slate-500">{lastSeenLabel(user.lastSeen)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="flex items-center justify-between gap-3 border-t border-[#EEF3F9] px-4 py-3">
                <p className="text-xs text-slate-500">Showing {rows.length} of {total}</p>
                <div className="flex gap-2">
                  <button type="button" disabled={page === 0} onClick={() => setPage((value) => Math.max(0, value - 1))} className="btn-secondary min-h-9 px-3 text-xs"><ChevronLeft size={15} />Previous</button>
                  <button type="button" disabled={page + 1 >= pages} onClick={() => setPage((value) => Math.min(pages - 1, value + 1))} className="btn-secondary min-h-9 px-3 text-xs">Next<ChevronRight size={15} /></button>
                </div>
              </div>
            </section>
          )}
        </div>
      </div>

      <aside className="space-y-4">
        <section className="bento-card border-cyan-100 bg-[#F0FBFD]">
          <p className="flex items-center gap-2 text-[11px] font-bold uppercase tracking-[0.14em] text-cyan-800"><ShieldCheck size={15} aria-hidden="true" />Privacy note</p>
          <p className="mt-2 text-sm leading-6 text-cyan-900/80">Customer email addresses are not included in this directory. Presence reflects account activity within the last few minutes.</p>
        </section>
        <section className="bento-card">
          <h2 className="card-title">Role guide</h2>
          <ul className="mt-3 space-y-3">
            {ROLE_GUIDE.map((item) => (
              <li key={item.role} className="flex items-start gap-2.5">
                <span className="admin-role-guide-dot mt-1.5" style={{ background: item.color }} aria-hidden="true" />
                <span><span className="block text-sm font-semibold text-ink">{item.label}</span><span className="block text-xs leading-5 text-slate-500">{item.description}</span></span>
              </li>
            ))}
          </ul>
        </section>
      </aside>
    </div>
  </>;
}

function LegalPage({ kind }) {
  const isTerms = kind === 'terms';
  return <>
    <PageHeading eyebrow="Legal" title={isTerms ? 'Terms of Service' : 'Privacy Policy'} description={isTerms ? `Version ${TERMS_VERSION}. These terms apply when you create an account, order, or register a shop.` : `Version ${TERMS_VERSION}. How SpindleTrack collects, uses, and protects your information.`} />
    <Card className="max-w-4xl">
      <div className="prose-spindletrack space-y-5 text-sm leading-7 text-slate-700">
        {(isTerms ? [
          ['Accounts', 'You are responsible for the accuracy of your account details and for keeping your sign-in credentials secure. One person may hold only the role assigned to their account.'],
          ['Shop applications', 'A customer who applies to become a shop owner remains a customer until a platform administrator approves the application. Applications may be approved, rejected, or returned for changes with a reason. Verification documents must be genuine and belong to the applicant or business.'],
          ['Orders and payments', 'Order totals, pickup or delivery arrangements, and payment methods are shown before you confirm. Online payments are processed by PayPal; cash payments are settled directly with the shop at claim.'],
          ['Acceptable use', 'Do not misuse the service, submit false information, attempt to access another person’s documents or orders, or interfere with the platform.'],
          ['Verification documents', 'Documents you upload are private. Only you and platform administrators can open them through the authenticated API.'],
          ['Suspension and closure', 'Shops that violate these terms or submit invalid documents may be deactivated. You may withdraw a pending application at any time.'],
          ['Changes', 'We may update these terms and record the version you accepted when you submit an application. Continued use after an update means you accept the revised terms.'],
        ] : [
          ['Information we collect', 'Account details (name, email, mobile number), shop application details, verification documents, order history, ratings, and technical logs needed to operate the service.'],
          ['How we use it', 'To create and secure accounts, review shop applications, process orders, calculate reports, respond to support requests, and prevent fraud or abuse.'],
          ['Who can see it', 'Customers see their own orders. Shop owners and staff see orders and reports for their shop. Platform administrators see shop applications, attached documents, and aggregate counts. Verification files are never served from a public URL.'],
          ['Service providers', 'We use Firebase for authentication and data storage, PayPal for online payments, Brevo for transactional email, and OpenStreetMap/Nominatim for map search. Each provider processes only what is needed for its function.'],
          ['Retention', 'Application and review records and their documents are retained for audit purposes, including after withdrawal, unless a shorter period is required by law.'],
          ['Security', 'Access is enforced server-side by role. Private documents are stored outside the public web root and opened only through authenticated endpoints.'],
          ['Your choices', 'You may update your profile, withdraw a pending shop application, and contact the platform administrator to request correction of your information.'],
        ]).map(([title, body]) => (
          <section key={title}>
            <h2 className="text-base font-bold text-ink">{title}</h2>
            <p className="mt-1">{body}</p>
          </section>
        ))}
        <p className="rounded-xl bg-slate-50 p-4 text-xs leading-6 text-slate-500">This page is provided for transparency and does not replace legal advice. For questions, contact the platform administrator through your account.</p>
      </div>
    </Card>
  </>;
}

function AppCrashScreen({ onReset }) {
  const { session, loading } = useAuth();
  const location = useLocation();
  const initialLocation = useRef(`${location.pathname}${location.search}`);
  useEffect(() => {
    if (initialLocation.current !== `${location.pathname}${location.search}`) onReset();
  }, [location.pathname, location.search, onReset]);

  const card = (
    <section className="mx-auto w-full max-w-lg rounded-3xl border border-slate-100 bg-white p-7 text-center shadow-soft">
      <span className="mx-auto grid h-12 w-12 place-items-center rounded-2xl bg-amber-50 text-amber-600"><AlertTriangle size={22} /></span>
      <h1 className="mt-4 text-xl font-semibold text-ink">This page could not be displayed</h1>
      <p className="mt-2 text-sm leading-6 text-slate-600">The rest of the app is still available. Try again, or choose another page from the menu.</p>
      <div className="mt-5 flex flex-wrap justify-center gap-2">
        <button type="button" onClick={onReset} className="min-h-11 rounded-xl bg-brand px-5 text-sm font-semibold text-white">Try again</button>
        <a href={window.location.href} className="btn-secondary min-h-11 px-4 text-sm">Reload page</a>
      </div>
    </section>
  );
  if (!loading && session) return <AppShell><div className="grid min-h-[60vh] place-items-center px-4 py-10">{card}</div></AppShell>;
  return <main className="grid min-h-[100dvh] place-items-center bg-canvas px-5">{card}</main>;
}

class AppErrorBoundary extends Component {
  state = { hasError: false, attempt: 0 };

  static getDerivedStateFromError() { return { hasError: true }; }

  componentDidCatch(error, info) {
    console.error('SpindleTrack UI rendering error', error, info?.componentStack);
  }

  reset = () => this.setState((state) => ({ hasError: false, attempt: state.attempt + 1 }));

  render() {
    if (this.state.hasError) return <AppCrashScreen onReset={this.reset} />;
    return <Fragment key={this.state.attempt}>{this.props.children}</Fragment>;
  }
}

function AppRoutes() {
  const { session, loading } = useAuth();
  const location = useLocation();
  useEffect(() => { if (!session) rememberInvitationReturn(location); }, [location.pathname, location.search, session]);
  if (loading) return <LoadingState label="Checking your account…" />;
  if (publicLayoutMode(session) === 'public') return <Routes><Route path="/accept-invitation" element={<PublicFrame><AcceptInvitationPage /></PublicFrame>} /><Route path="/track-order" element={<PublicFrame><PublicOrderLookupPage /></PublicFrame>} /><Route path="/terms" element={<PublicFrame><LegalPage kind="terms" /></PublicFrame>} /><Route path="/privacy" element={<PublicFrame><LegalPage kind="privacy" /></PublicFrame>} /><Route path="/paypal/return" element={<PublicFrame><PayPalReturnPage mode="return" /></PublicFrame>} /><Route path="/paypal/cancel" element={<PublicFrame><PayPalReturnPage mode="cancel" /></PublicFrame>} /><Route path="/shops/*" element={<PublicFrame><PublicShopsPage /></PublicFrame>} /><Route path="/sign-in" element={<SignInPage />} /><Route path="/create-account" element={<SignInPage />} /><Route path="/forgot-password" element={<ForgotPasswordPage />} /><Route path="*" element={<HomePage />} /></Routes>;
  return <AppShell><Routes>
    <Route path="/" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="/track-order" element={<PublicOrderLookupPage />} />
    <Route path="/terms" element={<LegalPage kind="terms" />} />
    <Route path="/privacy" element={<LegalPage kind="privacy" />} />
    <Route path="/shops/*" element={<PublicShopsPage />} />
    <Route path="/customer/orders" element={<RoleGuard roles={['CUSTOMER']}><CustomerOrdersPage customerName={session?.fullName || ''} /></RoleGuard>} />
    <Route path="/customer/orders/:orderId" element={<RoleGuard roles={['CUSTOMER']}><CustomerOrderDetailPage /></RoleGuard>} />
    <Route path="/customer/profile" element={<RoleGuard roles={['CUSTOMER']}><ProfilePage /></RoleGuard>} />
    <Route path="/customer/invitations" element={<RoleGuard roles={['CUSTOMER']}><CustomerInvitationsPage /></RoleGuard>} />
    <Route path="/profile" element={<RoleGuard roles={['CUSTOMER', 'OWNER', 'STAFF', 'PLATFORM_ADMIN']}><ProfilePage /></RoleGuard>} />
    <Route path="/account/security" element={<Navigate to="/profile?changePassword=1" replace />} />
    <Route path="/register-shop" element={<NewApplicationGuard><ShopRegistrationPage /></NewApplicationGuard>} />
    <Route path="/owner" element={<RoleGuard roles={['OWNER']}><OwnerBentoDashboard /></RoleGuard>} />
    <Route path="/shop-status" element={<Navigate to="/owner" replace />} />
    <Route path="/owner/profile" element={<RoleGuard roles={['OWNER']}><ShopProfilePage /></RoleGuard>} />
    <Route path="/shop-registration" element={<RegistrationAccessGuard><RegistrationStatusPage /></RegistrationAccessGuard>} />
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
    <Route path="/admin" element={<RoleGuard roles={['PLATFORM_ADMIN']}><AdminDashboardPage /></RoleGuard>} />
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
