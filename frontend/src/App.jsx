import { Component, lazy, Suspense, useEffect, useMemo, useRef, useState } from 'react';
import { Link, NavLink, Navigate, Route, Routes, useLocation, useNavigate, useParams } from 'react-router-dom';
import {
  Activity, ArrowDown, ArrowLeft, ArrowRight, BadgeCheck, Check, ChevronDown, ChevronLeft,
  ChevronRight, CircleHelp, ClipboardList, Download, Droplets, FileCheck2, FileText,
  LayoutDashboard, LoaderCircle, LogOut, Menu, Navigation, Package, Search, ShieldCheck,
  ShoppingBag, Store, Upload, UserRound, Users, AlertTriangle, Clock3, MapPin, Phone, Mail,
  Building2, Plus, ImagePlus, Trash2,
} from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import {
  RESEND_COOLDOWN_SECONDS,
  VERIFICATION_SENT_MESSAGE,
  VERIFY_BEFORE_SIGNIN_MESSAGE,
  cooldownRemainingSeconds as passwordResetCooldownSeconds,
} from './emailVerificationAuth.js';
import ConfirmDialog from './ConfirmDialog.jsx';
import Toast from './Toast.jsx';
import { AcceptInvitationPage, CustomerInvitationsPage, OwnerStaffPage } from './Step5BPages.jsx';
import { CustomerOrdersPage, NewOrderPage, OrderDetailPage, OrdersListPage } from './OrdersPages.jsx';
import CustomerOrderDetailPage from './CustomerOrderDetailPage.jsx';
import { OwnerServicesAndAddOnsPage } from './OwnerCatalogPages.jsx';
import { OwnerDashboardMetrics, OwnerReportsPage, OwnerUnclaimedPage } from './OwnerOperationsPages.jsx';
import ProfilePage from './ProfilePage.jsx';
import StaffDashboard, { FloatingPanel } from './StaffDashboard.jsx';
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
import { customerMenuForInvitations, dismissInvitationPrompt, undismissedInvitations } from './invitationInbox.js';
import { formatAdminOrderCount } from './adminOrderCounts.js';
import { roleMayAccess } from './roleAccess.js';
import { normalizePagedRows } from './orderPageData.js';
import { publicLayoutMode } from './routeLayout.js';
import { formatDate, formatDateTime } from './formatters.js';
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
function EmptyState({ icon: Icon = ClipboardList, title, children, action }) {
  return <div className="rounded-2xl border border-dashed border-slate-200 bg-white px-6 py-12 text-center"><span className="mx-auto grid h-12 w-12 place-items-center rounded-2xl bg-teal-50 text-brand"><Icon size={23} aria-hidden="true" /></span><h3 className="mt-4 text-base font-semibold text-ink">{title}</h3>{children && <p className="mx-auto mt-2 max-w-md text-sm leading-6 text-slate-500">{children}</p>}{action && <div className="mt-5">{action}</div>}</div>;
}
function PageHeading({ eyebrow, title, description, action }) {
  return <div className="mb-7 flex flex-wrap items-end justify-between gap-4"><div><p className="text-xs font-bold uppercase tracking-[0.16em] text-brand">{eyebrow}</p><h1 className="mt-2 text-2xl font-semibold tracking-tight text-ink sm:text-3xl">{title}</h1>{description && <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">{description}</p>}</div>{action}</div>;
}
function StatusPill({ status }) {
  const kind = status === 'ACTIVE' ? 'bg-emerald-50 text-emerald-800 ring-emerald-200' : status === 'PENDING' ? 'bg-amber-50 text-amber-800 ring-amber-200' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50 text-rose-800 ring-rose-200' : 'bg-slate-100 text-slate-700 ring-slate-200';
  return <span className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-semibold ring-1 ring-inset ${kind}`}>{prettyStatus(status)}</span>;
}
function TextField({ label, value, onChange, ...props }) {
  return <label className="block text-sm font-medium text-slate-700">{label}<input value={value} onChange={onChange} {...props} className="mt-1.5 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 text-sm outline-none transition placeholder:text-slate-400 focus:border-brand focus:ring-4 focus:ring-teal-50" /></label>;
}
function TextAreaField({ label, value, onChange, ...props }) {
  return <label className="block text-sm font-medium text-slate-700">{label}<textarea value={value} onChange={onChange} {...props} className="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-3 text-sm outline-none transition placeholder:text-slate-400 focus:border-brand focus:ring-4 focus:ring-teal-50" /></label>;
}
function MunicipalityFields({ municipality, province, onMunicipalityChange, onProvinceChange }) {
  const options = municipality && !CEBU_MUNICIPALITIES.includes(municipality)
    ? [municipality, ...CEBU_MUNICIPALITIES]
    : CEBU_MUNICIPALITIES;
  return (
    <div className="grid gap-4 sm:grid-cols-2">
      <label className="block text-sm font-medium text-slate-700">
        Municipality / City
        <select
          value={municipality}
          onChange={onMunicipalityChange}
          className="mt-1.5 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 text-sm outline-none transition focus:border-brand focus:ring-4 focus:ring-teal-50"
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

const MENU = {
  CUSTOMER: [
    { label: 'My orders', to: '/customer/orders', icon: ClipboardList },
    { label: 'Invitations', to: '/customer/invitations', icon: Mail, invitationBadge: true },
    { label: 'Find a shop', to: '/shops', icon: Store },
    { label: 'Register your shop', to: '/register-shop', icon: Store },
    { label: 'Profile', to: '/profile', icon: UserRound },
  ],
  OWNER: [
    { label: 'Dashboard', to: '/owner', icon: LayoutDashboard },
    { label: 'Registration status', to: '/shop-registration', icon: FileCheck2 },
    { label: 'Reports', to: '/owner/reports', icon: FileCheck2 },
    { label: 'Profile', to: '/profile', icon: UserRound },
  ],
  STAFF: [
    { label: 'Dashboard', to: '/staff', icon: LayoutDashboard },
    { label: 'Profile', to: '/profile', icon: UserRound },
  ],
  PLATFORM_ADMIN: [
    { label: 'Shops', to: '/admin/shops', icon: Building2 },
    { label: 'Users', to: '/admin/users', icon: Users },
    { label: 'Profile', to: '/profile', icon: UserRound },
  ],
};

function Brand({ compact = false }) {
  return <Link to="/" className={`inline-flex items-center gap-3 rounded-xl text-ink focus:outline-none focus:ring-4 focus:ring-teal-100 ${compact ? '' : 'px-1'}`} aria-label="SpindleTrack home"><span className="grid h-10 w-10 place-items-center rounded-2xl bg-brand text-white shadow-sm"><Droplets size={22} aria-hidden="true" /></span><span><span className="block text-base font-bold tracking-tight">SpindleTrack</span>{!compact && <span className="block text-[10px] font-semibold uppercase tracking-[0.18em] text-slate-400">Laundry operations</span>}</span></Link>;
}
function AppShell({ children }) {
  const { session, signOut, firebaseUser, syncSession } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [pendingInvitations, setPendingInvitations] = useState([]);
  const [confirmDecline, setConfirmDecline] = useState(null);
  const [inviteBusy, setInviteBusy] = useState(false);
  const [inviteToast, setInviteToast] = useState(null);
  const [promptDismissals, setPromptDismissals] = useState(0);
  const role = session?.role || 'CUSTOMER';
  const menu = role === 'CUSTOMER' ? customerMenuForInvitations(MENU.CUSTOMER, pendingInvitations) : MENU[role] || [];
  const currentPrompt = useMemo(() => role === 'CUSTOMER' ? undismissedInvitations(pendingInvitations)[0] : null,
    [role, pendingInvitations, promptDismissals]);
  useEffect(() => setMobileOpen(false), [location.pathname]);
  useEffect(() => {
    if (role !== 'CUSTOMER' || !firebaseUser?.emailVerified) { setPendingInvitations([]); return undefined; }
    let active = true;
    const refresh = () => api.get('/api/me/invitations')
      .then(({ data }) => { if (active) setPendingInvitations(Array.isArray(data) ? data : []); })
      .catch(() => { /* Keep last-known invitations visible during transient fetch failures. */ });
    const refreshOnFocus = () => { void refresh(); };
    const refreshAfterAction = () => { void refresh(); };
    void refresh();
    window.addEventListener('focus', refreshOnFocus);
    window.addEventListener('spindletrack:invitations-changed', refreshAfterAction);
    return () => {
      active = false;
      window.removeEventListener('focus', refreshOnFocus);
      window.removeEventListener('spindletrack:invitations-changed', refreshAfterAction);
    };
  }, [role, session?.email, firebaseUser]);
  const leave = async () => { await signOut(); navigate('/sign-in', { replace: true }); };
  const dismissPrompt = (invitation) => {
    dismissInvitationPrompt(invitation.invitationId);
    setPromptDismissals((value) => value + 1);
  };
  const acceptPrompt = async (invitation) => {
    setInviteBusy(true);
    try {
      const { data } = await api.post(`/api/me/invitations/${encodeURIComponent(invitation.invitationId)}/accept`);
      await firebaseUser.getIdToken(true);
      await syncSession(firebaseUser);
      setPendingInvitations([]);
      window.dispatchEvent(new Event('spindletrack:invitations-changed'));
      navigate('/staff', { replace: true, state: { toast: `Welcome to ${data?.shopName || invitation.shopName} as staff.` } });
    } catch (reason) {
      setInviteToast({ type: 'error', message: apiErrorMessage(reason, 'The invitation could not be accepted.') });
    } finally { setInviteBusy(false); }
  };
  const declinePrompt = async () => {
    const invitation = confirmDecline;
    if (!invitation) return;
    setInviteBusy(true);
    try {
      await api.post(`/api/me/invitations/${encodeURIComponent(invitation.invitationId)}/decline`);
      setPendingInvitations((current) => current.filter((row) => row.invitationId !== invitation.invitationId));
      dismissPrompt(invitation);
      setConfirmDecline(null);
      setInviteToast({ type: 'success', message: `Invitation to ${invitation.shopName} declined.` });
      window.dispatchEvent(new Event('spindletrack:invitations-changed'));
    } catch (reason) {
      setInviteToast({ type: 'error', message: apiErrorMessage(reason, 'The invitation could not be declined.') });
      throw new Error(apiErrorMessage(reason, 'The invitation could not be declined.'));
    } finally { setInviteBusy(false); }
  };
  const shopLabel = session?.shop?.name || (role === 'PLATFORM_ADMIN' ? 'Platform workspace' : 'Shop workspace');
  return <div className="flex min-h-[100dvh] bg-canvas text-ink">
    <Toast type={inviteToast?.type} message={inviteToast?.message} onDismiss={() => setInviteToast(null)} />
    {mobileOpen && <button type="button" aria-label="Close navigation" className="fixed inset-0 z-30 bg-slate-950/40 lg:hidden" onClick={() => setMobileOpen(false)} />}
    <aside className={`fixed inset-y-0 left-0 z-40 flex w-[268px] flex-col border-r border-slate-200 bg-white px-4 py-5 transition-transform lg:translate-x-0 ${mobileOpen ? 'translate-x-0' : '-translate-x-full'}`}>
      <div className="px-2"><Brand /></div>
      <Link to="/profile" className="interactive-base mt-8 block rounded-2xl bg-slate-50 p-3 hover:bg-teal-50"><div className="flex items-center gap-3"><span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-white text-brand shadow-sm"><UserRound size={19} /></span><div className="min-w-0"><p className="truncate text-sm font-semibold text-ink">{session?.fullName || 'Signed-in user'}</p><p className="truncate text-xs text-slate-500">{humanRole(role)}</p></div></div><p className="mt-3 truncate border-t border-slate-200 pt-3 text-xs text-slate-500">{shopLabel}</p><span className="mt-2 block text-xs font-semibold text-brand">View profile</span></Link>
      <p className="mb-2 mt-8 px-3 text-[10px] font-bold uppercase tracking-[0.18em] text-slate-400">Workspace</p>
      <nav aria-label="Main navigation" className="space-y-1">{menu.map((item) => { const Icon = item.icon; return <NavLink key={item.to} to={item.to} end={item.to === '/owner' || item.to === '/staff'} className={({ isActive }) => `interactive-base flex min-h-11 items-center gap-3 rounded-xl px-3 text-sm font-medium ${isActive ? 'bg-teal-50 text-teal-800' : 'text-slate-600 hover:bg-slate-50 hover:text-ink'}`}><Icon size={18} aria-hidden="true" /><span className="flex-1">{item.label}</span>{item.invitationBadge && pendingInvitations.length > 0 && <span aria-label={`${pendingInvitations.length} pending invitations`} className="grid min-h-5 min-w-5 place-items-center rounded-full bg-rose-600 px-1.5 text-[10px] font-bold text-white">{pendingInvitations.length > 9 ? '9+' : pendingInvitations.length}</span>}{item.soon && <span className="rounded-md bg-slate-100 px-1.5 py-0.5 text-[9px] font-bold uppercase tracking-wide text-slate-500">Soon</span>}</NavLink>; })}</nav>
      <div className="mt-auto rounded-2xl border border-teal-100 bg-teal-50/70 p-3 text-xs leading-5 text-teal-900"><div className="flex items-center gap-2 font-semibold"><ShieldCheck size={16} />Private by design</div><p className="mt-1 text-teal-800/80">Your access is limited to the role and shop assigned to your account.</p></div>
      <button type="button" onClick={leave} className="interactive-base mt-3 flex min-h-11 items-center gap-3 rounded-xl px-3 text-sm font-semibold text-slate-600 hover:bg-red-50 hover:text-red-700"><LogOut size={18} />Sign out</button>
    </aside>
    <div className="flex min-h-[100dvh] flex-1 flex-col lg:pl-[268px]">
      <header className="sticky top-0 z-20 flex min-h-[68px] items-center justify-between border-b border-slate-200 bg-white/95 px-4 backdrop-blur sm:px-7"><div className="flex items-center gap-3"><button type="button" aria-label="Open navigation" className="grid h-10 w-10 place-items-center rounded-xl text-slate-600 hover:bg-slate-100 lg:hidden" onClick={() => setMobileOpen(true)}><Menu size={21} /></button><div><p className="text-xs text-slate-400">{humanRole(role)} workspace</p><p className="max-w-[55vw] truncate text-sm font-semibold text-ink">{shopLabel}</p></div></div><div className="flex items-center gap-2"><span className="hidden rounded-full bg-teal-50 px-3 py-1.5 text-xs font-semibold text-teal-800 sm:inline-flex">{humanRole(role)}</span><button type="button" onClick={leave} className="grid h-10 w-10 place-items-center rounded-xl text-slate-500 hover:bg-slate-100 lg:hidden" aria-label="Sign out"><LogOut size={18} /></button></div></header>
      <main className="mx-auto w-full max-w-[1440px] flex-1 px-4 py-7 sm:px-7 sm:py-9">{children}</main>
      <footer className="mt-auto border-t border-slate-200 bg-white px-5 py-4 text-xs text-slate-400 sm:px-7">SpindleTrack - Multi-shop laundry workspace</footer>
    </div>
    {currentPrompt && <div role="dialog" aria-modal="true" aria-labelledby="invitation-prompt-title" className="fixed inset-0 z-50 grid place-items-center bg-slate-950/45 p-4"><section className="w-full max-w-lg rounded-3xl bg-white p-6 shadow-2xl"><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Staff invitation</p><h2 id="invitation-prompt-title" className="mt-2 text-xl font-semibold text-ink">{currentPrompt.shopName} invited you to join as staff</h2><p className="mt-2 text-sm leading-6 text-slate-600">Accept to join this shop, or decline to remove this invitation from your pending inbox.</p><div className="mt-5 flex flex-wrap gap-2"><button type="button" disabled={inviteBusy} onClick={() => acceptPrompt(currentPrompt)} className="min-h-10 rounded-xl bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50">{inviteBusy ? 'Please wait…' : 'Accept'}</button><button type="button" disabled={inviteBusy} onClick={() => setConfirmDecline(currentPrompt)} className="min-h-10 rounded-xl border border-rose-200 px-4 text-sm font-semibold text-rose-700 disabled:opacity-50">Decline</button><button type="button" disabled={inviteBusy} onClick={() => dismissPrompt(currentPrompt)} className="min-h-10 rounded-xl border border-slate-200 px-4 text-sm font-semibold text-slate-600 disabled:opacity-50">Not now</button></div></section></div>}
    {confirmDecline && <ConfirmDialog title="Decline shop invitation?" message={`Decline the invitation to “${confirmDecline.shopName}”? It will be removed from your pending inbox.`} confirmLabel="Decline invitation" cancelLabel="Cancel" tone="danger" loading={inviteBusy} onConfirm={declinePrompt} onCancel={() => setConfirmDecline(null)} formatError={apiErrorMessage} />}
  </div>;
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
    <div aria-hidden="true" className="pointer-events-none absolute inset-0 bg-gradient-to-b from-teal-50 via-teal-50/50 to-canvas" />
    <div aria-hidden="true" className="pointer-events-none absolute inset-x-0 top-0 flex justify-center overflow-hidden">
      <svg className="h-[420px] w-[820px] max-w-none text-teal-200/60" viewBox="0 0 820 420" fill="none"><circle cx="410" cy="60" r="300" stroke="currentColor" strokeWidth="1.5" /><circle cx="410" cy="60" r="220" stroke="currentColor" strokeWidth="1.5" strokeDasharray="4 10" /><circle cx="410" cy="60" r="140" stroke="currentColor" strokeWidth="1.5" /></svg>
    </div>
    <div className="relative mx-auto w-full max-w-4xl px-5 py-14 text-center sm:px-8 sm:py-20 lg:py-24">
      <span className="welcome-rise inline-flex items-center gap-2 rounded-full border border-teal-100 bg-white/80 px-3.5 py-1.5 text-xs font-semibold text-teal-800 shadow-sm backdrop-blur"><Droplets size={15} aria-hidden="true" />Laundry tracking, made simple</span>
      <h1 className="welcome-rise welcome-delay-1 mx-auto mt-6 max-w-3xl text-4xl font-semibold leading-[1.08] tracking-tight text-ink sm:text-5xl lg:text-6xl">Spin it. Track it. <span className="text-brand">Wear it.</span></h1>
      <p className="welcome-rise welcome-delay-2 mx-auto mt-5 max-w-xl text-base leading-7 text-slate-600 sm:text-lg">Find a laundry shop near you and follow your order from drop-off to pickup.</p>
      <form onSubmit={search} className="welcome-rise welcome-delay-3 mx-auto mt-9 flex w-full max-w-2xl flex-col gap-3 sm:flex-row">
        <label htmlFor="welcome-municipality" className="sr-only">Municipality or city</label>
        <select id="welcome-municipality" value={municipality} onChange={(event) => setMunicipality(event.target.value)} className="min-h-12 flex-1 rounded-xl border border-slate-200 bg-white px-4 text-sm text-slate-900 outline-none transition placeholder:text-slate-400 focus:border-brand focus:ring-4 focus:ring-teal-50">
          <option value="">Select your municipality / city</option>
          {CEBU_MUNICIPALITIES.map((name) => <option key={name} value={name}>{name}</option>)}
        </select>
        <button type="button" onClick={() => navigate(nearMeShopTarget())} className="btn-secondary min-h-12 shrink-0 px-4"><Navigation size={17} aria-hidden="true" />Use my location</button>
      </form>
      <div className="welcome-rise welcome-delay-4 mx-auto mt-4 flex w-full max-w-2xl flex-col justify-center gap-3 sm:flex-row">
        <button type="button" onClick={findShop} className="btn-primary min-h-12 px-6"><Search size={17} aria-hidden="true" />Find a shop</button>
        <Link to="/track-order" className="btn-secondary min-h-12 px-6"><Package size={17} aria-hidden="true" />Track my order</Link>
      </div>
      <p className="welcome-rise welcome-delay-4 mt-3 text-xs leading-5 text-slate-500">Track with your order code, no account needed.</p>
    </div>
    <section aria-label="How SpindleTrack works" className="relative mx-auto w-full max-w-5xl px-5 pb-14 sm:px-8 sm:pb-20">
      <div className="grid gap-3 sm:grid-cols-3 sm:gap-4">
        {steps.map((step, index) => {
          const Icon = step.icon;
          return <div key={step.title} className={`tile-card welcome-rise welcome-delay-${index + 5} flex cursor-default items-start gap-3 p-4 text-left sm:flex-col sm:p-5`}>
            <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-teal-50 text-brand"><Icon size={19} aria-hidden="true" /></span>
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
  return <PublicFrame><main className="mx-auto flex w-full max-w-xl flex-1 items-center px-5 py-10"><section className="w-full rounded-3xl border border-slate-100 bg-white p-7 shadow-soft sm:p-10"><div className="mx-auto grid h-14 w-14 place-items-center rounded-2xl bg-teal-50 text-brand"><Droplets size={28} /></div><h1 className="mt-5 text-center text-2xl font-semibold text-ink">{mode === 'create' ? 'Create your account' : 'Welcome back'}</h1><p className="mt-2 text-center text-sm leading-6 text-slate-500">Sign in to your secure shop workspace. Email/password accounts must verify their email.</p><ErrorBanner error={error || sessionError} />{needsVerification && mode === 'signin' && <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5"><span className="text-xs text-amber-900">Need another verification link?</span><button type="button" disabled={verifyBusy || busy || cooldownLeft > 0} onClick={resendVerification} className="min-h-9 rounded-lg border border-amber-300 bg-white px-3 text-xs font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-50">{verifyBusy ? 'Sending\u2026' : cooldownLeft > 0 ? `Resend verification email (${cooldownLeft}s)` : 'Resend verification email'}</button></div>}{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<button type="button" onClick={doGoogle} disabled={busy} className="mt-6 inline-flex min-h-12 w-full items-center justify-center gap-3 rounded-xl border border-slate-200 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60">{busy ? <LoaderCircle size={18} className="animate-spin" /> : <span className="font-bold text-blue-600">G</span>}Continue with Google</button><div className="my-6 flex items-center gap-3 text-[10px] uppercase tracking-widest text-slate-400"><span className="h-px flex-1 bg-slate-200" />or email and password<span className="h-px flex-1 bg-slate-200" /></div><form className="space-y-4" onSubmit={doSubmit}><TextField label="Email address" type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} /><TextField label="Password" type="password" required minLength={6} autoComplete={mode === 'create' ? 'new-password' : 'current-password'} value={password} onChange={(e) => setPassword(e.target.value)} />{mode === 'create' && <TextField label="Confirm password" type="password" required minLength={6} autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />}<button disabled={busy} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-teal-700 disabled:opacity-60">{busy ? 'Please wait\u2026' : mode === 'create' ? 'Create account and verify email' : 'Sign in'}</button></form>{mode === 'signin' && <Link to="/forgot-password" className="mt-4 block text-center text-sm font-semibold text-brand">Forgot password?</Link>}<p className="mt-5 text-center text-sm text-slate-600">{mode === 'create' ? 'Already have an account?' : 'New to SpindleTrack?'} <button type="button" onClick={() => { setMode(mode === 'create' ? 'signin' : 'create'); setError(''); setNotice(''); setNeedsVerification(false); }} className="font-semibold text-brand">{mode === 'create' ? 'Sign in' : 'Create an account'}</button></p><p className="mt-3 text-center text-xs leading-5 text-slate-400">New accounts start as customers. A verified email is required to continue.</p></section></main></PublicFrame>;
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

  return <PublicFrame><main className="mx-auto flex w-full max-w-xl flex-1 items-center px-5 py-10"><section className="w-full rounded-3xl border border-slate-100 bg-white p-7 shadow-soft sm:p-10"><h1 className="text-2xl font-semibold text-ink">Forgot password?</h1><p className="mt-2 text-sm leading-6 text-slate-500">Enter your email and we’ll send a password reset link.</p><div className="mt-5"><ErrorBanner error={error} /></div>{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm leading-6 text-emerald-800">{notice}</p>}<form className="mt-5 space-y-4" onSubmit={submit}><TextField label="Email address" type="email" autoComplete="email" value={email} onChange={(event) => { setEmail(event.target.value); setError(''); }} aria-invalid={Boolean(error)} /><button type="submit" disabled={busy || cooldownLeft > 0} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-teal-700 disabled:opacity-60">{busy ? 'Sending…' : cooldownLeft > 0 ? `Send reset link (${cooldownLeft}s)` : 'Send reset link'}</button></form><button type="button" onClick={() => navigate('/sign-in')} className="mt-5 w-full text-center text-sm font-semibold text-brand">Back to sign in</button></section></main></PublicFrame>;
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

  return <><PageHeading eyebrow="Account" title="Account security" description="Update the password used to sign in to SpindleTrack." />{!passwordUser ? <section className="max-w-2xl rounded-3xl border border-sky-100 bg-sky-50 p-6 text-sm leading-6 text-sky-900"><p className="font-semibold">Password sign-in is not enabled</p><p className="mt-2">{GOOGLE_ONLY_PASSWORD_MESSAGE}</p></section> : <section className="max-w-2xl rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><ErrorBanner error={error} />{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<form className="mt-5 space-y-4" onSubmit={submit}><TextField label="Current password" type="password" autoComplete="current-password" value={currentPassword} onChange={(event) => setCurrentPassword(event.target.value)} /><TextField label="New password" type="password" autoComplete="new-password" value={newPassword} onChange={(event) => setNewPassword(event.target.value)} /><p className="-mt-2 text-xs text-slate-500">At least 8 characters with one letter and one number.</p><TextField label="Confirm new password" type="password" autoComplete="new-password" value={confirmPassword} onChange={(event) => setConfirmPassword(event.target.value)} /><button type="submit" disabled={busy} className="min-h-11 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-teal-700 disabled:opacity-60">{busy ? 'Updating…' : 'Change password'}</button></form></section>}</>;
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
  return <><PageHeading eyebrow="Owner workspace" title="Shop dashboard" description={registration.shopName} /><section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><div className="flex flex-wrap items-start justify-between gap-4"><div className="flex items-start gap-4"><span className="grid h-12 w-12 place-items-center rounded-2xl bg-teal-50 text-brand"><Store size={23} /></span><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Shop status</p><h2 className="mt-1 text-xl font-semibold">{registration.shopName}</h2></div></div><StatusPill status={status} /></div><div className={`mt-6 rounded-2xl p-5 ${status === 'PENDING' ? 'bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50' : 'bg-emerald-50'}`}><h3 className="font-semibold text-ink">{copy[0]}</h3><p className="mt-2 text-sm leading-6 text-slate-600">{copy[1]}</p></div>{status === 'REJECTED' && <div className="mt-5"><Link to="/shop-registration" className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-teal-700">Edit and resubmit <ArrowRight size={16} /></Link></div>}{status === 'ACTIVE' && <p className="mt-5 text-sm text-slate-500">Shop profile is available in the sidebar. Services, staff, and orders are available for an active shop.</p>}</section></>;
}

const OWNER_DASHBOARD_TILES = [
  { id: 'orders', label: 'Orders', icon: ClipboardList, summary: 'Review and manage shop orders.' },
  { id: 'services', label: 'Services', icon: Activity, summary: 'Manage services and pricing.' },
  { id: 'staff', label: 'Staff', icon: Users, summary: 'Invite and manage shop staff.' },
  { id: 'pickup', label: 'Pickup Queue', icon: CircleHelp, summary: 'Track finished orders awaiting pickup.' },
  { id: 'profile', label: 'Shop Profile', icon: Store, summary: 'Edit shop details and location.' },
];

function OwnerWorkspaceDashboard() {
  const { session } = useAuth();
  const location = useLocation();
  const [registration, setRegistration] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [openPanel, setOpenPanel] = useState(location.state?.openPanel || null);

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
      <div className="flex flex-wrap items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-2xl bg-teal-50 text-brand"><Store size={21} /></span><div className="min-w-0 flex-1"><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Shop status</p><h2 className="truncate text-lg font-semibold text-ink">{registration.shopName}</h2></div><StatusPill status={status} /></div>
      <div className={`mt-4 rounded-2xl px-4 py-3 ${status === 'PENDING' ? 'bg-amber-50' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'bg-rose-50' : 'bg-emerald-50'}`}><p className="font-semibold text-ink">{statusCopy[0]}</p><p className="mt-1 text-sm leading-5 text-slate-600">{statusCopy[1]}</p>{status === 'REJECTED' && <Link to="/shop-registration" className="mt-3 inline-flex min-h-9 items-center gap-2 rounded-lg bg-brand px-3 text-xs font-semibold text-white hover:bg-teal-700">Edit and resubmit <ArrowRight size={14} /></Link>}</div>
    </section>
    {active && <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3" role="list" aria-label="Owner workspace actions">{OWNER_DASHBOARD_TILES.map(({ id, label, icon: Icon, summary }) => <button key={id} type="button" role="listitem" onClick={() => setOpenPanel(id)} className="tile-card flex min-h-[170px] flex-col items-start gap-3 text-left" aria-haspopup="dialog"><span className="grid h-11 w-11 place-items-center rounded-xl bg-teal-50 text-brand"><Icon size={21} aria-hidden="true" /></span><div><p className="text-base font-semibold text-ink">{label}</p><p className="mt-1 max-w-xs text-xs leading-5 text-slate-500">{summary}</p></div><span className="mt-auto inline-flex items-center gap-1 text-xs font-semibold text-brand">Open <ArrowRight size={12} /></span></button>)}</div>}
    <OwnerDashboardMetrics />
    <OwnerStaffPresenceCard />
    {active && openPanel && <FloatingPanel id={openPanel} title={panelTitles[openPanel]} description={panelDescriptions[openPanel]} onClose={() => setOpenPanel(null)}>{renderPanel()}</FloatingPanel>}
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
  return <><PageHeading eyebrow="Customer" title="Register your shop" description="Submit your shop profile and verification documents for platform review." /><section className="max-w-3xl rounded-3xl border border-slate-100 bg-white p-6 shadow-soft sm:p-8"><div className="mb-6 flex items-start gap-3 rounded-2xl bg-teal-50 p-4 text-sm leading-6 text-teal-900"><ShieldCheck size={19} className="mt-0.5 shrink-0" /><p>One registration per eligible customer account. Once submitted, your account becomes the shop owner account.</p></div><ErrorBanner error={error} />{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<form onSubmit={submit} className="mt-6 space-y-5"><TextField label="Shop name" required maxLength={160} autoComplete="organization" placeholder="e.g. Fresh Fold Laundry" value={form.shopName} onChange={update('shopName')} /><TextAreaField label="Shop address" required maxLength={500} rows={3} autoComplete="street-address" placeholder="Street, barangay, city, and province" value={form.address} onChange={update('address')} /><MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} /><TextField label="Contact number" required type="tel" minLength={7} maxLength={32} autoComplete="tel" placeholder="e.g. +63 917 000 0000" value={form.contactNumber} onChange={update('contactNumber')} /><DocumentUploader files={files} onChange={selectFiles} /><button disabled={busy} className="inline-flex min-h-12 items-center gap-2 rounded-xl bg-brand px-5 font-semibold text-white hover:bg-teal-700 disabled:opacity-60">{busy ? <><LoaderCircle size={18} className="animate-spin" />Submitting…</> : <>Submit for review <ArrowRight size={17} /></>}</button></form></section></>;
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
  return <><Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} /><PageHeading eyebrow="Owner workspace" title="Shop registration" description="Review your status, documents, and any requested changes." /><ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />{notice && <p role="status" className="mb-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}{!registration ? <EmptyState title="Registration not found" icon={Store}>No shop registration is attached to this owner account.</EmptyState> : <div className="grid gap-6 xl:grid-cols-[.9fr_1.1fr]"><section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft"><div className="flex items-start justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Current status</p><h2 className="mt-2 text-xl font-semibold">{registration.shopName}</h2></div><StatusPill status={registration.status} /></div><div className={`mt-5 rounded-2xl p-4 text-sm leading-6 ${registration.status === 'PENDING' ? 'bg-amber-50 text-amber-900' : registration.status === 'REJECTED' || registration.status === 'DEACTIVATED' ? 'bg-rose-50 text-rose-900' : 'bg-emerald-50 text-emerald-900'}`}>{registration.status === 'PENDING' ? 'Your registration is waiting for platform review.' : registration.status === 'REJECTED' ? registration.rejectionReason || 'Please update your registration and resubmit.' : registration.status === 'DEACTIVATED' ? 'This shop is deactivated. Shop operations are blocked; contact the platform administrator.' : 'Your shop registration is active.'}</div><dl className="mt-5 space-y-4 text-sm"><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Address</dt><dd className="mt-1 text-slate-700">{registration.address}</dd></div>{(registration.municipality || registration.province) && <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Municipality / Province</dt><dd className="mt-1 text-slate-700">{[registration.municipality, registration.province].filter(Boolean).join(', ')}</dd></div>}<div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Contact</dt><dd className="mt-1 text-slate-700">{registration.contactNumber}</dd></div><div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Registered</dt><dd className="mt-1 text-slate-700">{dateLabel(registration.registeredAt)}</dd></div></dl></section><section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-soft"><div className="flex items-center justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Private files</p><h2 className="mt-1 text-lg font-semibold">Verification documents</h2></div><span className="rounded-lg bg-slate-100 px-2 py-1 text-xs font-semibold text-slate-600">{existing.length}/5</span></div>{existing.length === 0 ? <p className="mt-4 rounded-xl bg-slate-50 p-4 text-sm text-slate-500">No documents are attached.</p> : <ul className="mt-4 divide-y divide-slate-100 rounded-2xl border border-slate-100">{existing.map((doc) => <li key={doc.id} className="flex flex-wrap items-center justify-between gap-2 p-3"><div className="flex min-w-0 items-center gap-3"><FileText size={18} className="shrink-0 text-brand" /><div className="min-w-0"><p className="truncate text-sm font-medium">{doc.originalFilename}</p><p className="text-xs text-slate-500">{doc.contentType} · {(doc.sizeBytes / (1024 * 1024)).toFixed(2)} MB</p></div></div><div className="flex gap-1"><button type="button" onClick={() => download(doc)} className="inline-flex min-h-9 items-center gap-1 rounded-lg px-2 text-xs font-semibold text-brand hover:bg-teal-50"><Download size={14} />Open</button>{registration.status === 'REJECTED' && <button type="button" disabled={busy} onClick={() => setPendingRemoval(doc)} className="min-h-9 rounded-lg px-2 text-xs font-semibold text-rose-700 hover:bg-rose-50">Remove</button>}</div></li>)}</ul>}
    <p className="mt-3 text-xs leading-5 text-slate-400">Documents are downloaded through the authenticated API; no public file URL is used.</p>
    {registration.status === 'REJECTED' && <form onSubmit={resubmit} className="mt-6 space-y-4 border-t border-slate-100 pt-5"><div><h3 className="font-semibold">Edit and resubmit</h3><p className="mt-1 text-xs leading-5 text-slate-500">Update the shop details and/or documents requested by the administrator.</p></div><TextField label="Shop name" required maxLength={160} value={form.shopName} onChange={update('shopName')} /><TextAreaField label="Shop address" required maxLength={500} rows={3} value={form.address} onChange={update('address')} /><MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} /><TextField label="Contact number" required type="tel" minLength={7} maxLength={32} value={form.contactNumber} onChange={update('contactNumber')} /><DocumentUploader files={files} onChange={selectFiles} existingCount={existing.length} title="Add verification documents" /><button disabled={busy} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-teal-700 disabled:opacity-60">{busy ? 'Resubmitting…' : 'Resubmit for review'}</button></form>}</section></div>}{pendingRemoval && <ConfirmDialog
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
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-5"><div className="flex items-center gap-3"><span className="grid h-11 w-11 place-items-center rounded-xl bg-teal-50 text-brand"><Store size={21} /></span><div><h2 className="font-semibold">Shop profile</h2><p className="text-xs text-slate-500">Changes are limited to your assigned shop.</p></div></div><StatusPill status={profile.status} /></div>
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
          <section className="mt-5 rounded-2xl border border-slate-200 p-4 sm:p-5"><div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Map location</p><p className="mt-1 text-xs text-slate-500">Optional location used for the public directory and distance search.</p>{profile.latitude != null && <p className="mt-2 text-xs text-slate-500">Saved coordinates: {Number(profile.latitude).toFixed(5)}, {Number(profile.longitude).toFixed(5)}</p>}</div><div className="flex flex-wrap gap-2"><button type="button" onClick={useMyLocation} className="btn-secondary min-h-9 px-3 text-xs"><MapPin size={14} className="text-brand" />Use my location</button><button type="button" onClick={() => setShowMap((v) => !v)} className="min-h-9 rounded-xl border border-teal-200 px-3 text-xs font-semibold text-teal-800 hover:bg-teal-50">{showMap ? 'Hide map' : 'Pick on map'}</button>{(form.latitude || form.longitude) && <button type="button" onClick={clearCoords} className="btn-danger min-h-9 px-3 text-xs">Clear</button>}</div></div>{geoStatus && <p className="mt-2 text-xs text-slate-500" role="status">{geoStatus}</p>}<div className="mt-4 grid gap-3 sm:grid-cols-2"><label className="block text-xs font-medium text-slate-700">Latitude <span className="font-normal text-slate-400">(-90 to 90)</span><input type="number" step="any" min="-90" max="90" value={form.latitude} onChange={update('latitude')} placeholder="e.g. 10.3772" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-teal-50" /></label><label className="block text-xs font-medium text-slate-700">Longitude <span className="font-normal text-slate-400">(-180 to 180)</span><input type="number" step="any" min="-180" max="180" value={form.longitude} onChange={update('longitude')} placeholder="e.g. 123.9578" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-teal-50" /></label></div>{showMap && <div className="mt-4"><p className="mb-2 text-xs text-slate-500">Click anywhere on the map or drag the pin to set your shop's location.</p><LocationPickerWrapper lat={coordsValid ? previewLat : null} lng={coordsValid ? previewLng : null} onChange={handleMapChange} /></div>}</section>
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
  return <><PageHeading eyebrow="Platform administration" title="Shops" description="Review shop profiles, owners, staff, documents, and aggregate counts." /><section className="rounded-3xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5"><form onSubmit={doSearch} className="grid gap-3 sm:grid-cols-[minmax(220px,1fr)_190px_auto]"><label className="relative block"><span className="sr-only">Search shops</span><Search size={17} className="absolute left-3 top-3.5 text-slate-400" /><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search shop, owner, or email" className="min-h-11 w-full rounded-xl border border-slate-200 pl-10 pr-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-teal-50" /></label><label><span className="sr-only">Filter by status</span><select value={statusFilter} onChange={(e) => { setPage(0); setStatusFilter(e.target.value); }} className="min-h-11 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm text-slate-700 outline-none focus:border-brand focus:ring-4 focus:ring-teal-50"><option value="">All statuses · Pending first</option>{['PENDING', 'ACTIVE', 'REJECTED', 'DEACTIVATED'].map((s) => <option key={s} value={s}>{prettyStatus(s)}</option>)}</select></label><button className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-teal-700"><Search size={16} />Search</button></form></section><div className="mt-5">{error && <ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />}{loading ? <LoadingState label="Loading shops…" /> : !rows.length ? <div className="mt-4"><EmptyState icon={Store} title="No shops found">Try changing the search or status filter.</EmptyState></div> : <><div className="mt-4 overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-soft"><div className="flex items-center justify-between border-b border-slate-100 px-5 py-4"><div><h2 className="font-semibold">Shop registrations</h2><p className="mt-0.5 text-xs text-slate-500">{total} total</p></div><span className="text-xs text-slate-500">Page {page + 1} of {pages}</span></div><div className="overflow-x-auto"><table className="w-full min-w-[850px] text-left text-sm"><thead className="bg-slate-50 text-[10px] uppercase tracking-[.13em] text-slate-400"><tr><th className="px-5 py-3 font-bold">Shop</th><th className="px-4 py-3 font-bold">Owner</th><th className="px-4 py-3 font-bold">Email</th><th className="px-4 py-3 font-bold">Registered</th><th className="px-4 py-3 font-bold">Status</th><th className="px-4 py-3 text-right font-bold">Staff</th><th className="px-4 py-3 text-right font-bold">Orders</th><th className="px-5 py-3" /></tr></thead><tbody className="divide-y divide-slate-100">{rows.map((shop) => <tr key={shop.id} className="hover:bg-slate-50/70"><td className="px-5 py-4"><Link className="font-semibold text-ink hover:text-brand" to={`/admin/shops/${shop.id}`}>{shop.name}</Link><p className="mt-1 text-xs text-slate-400">ID {shop.id}</p></td><td className="px-4 py-4 text-slate-700">{shop.ownerName || '—'}</td><td className="px-4 py-4 text-slate-500">{shop.ownerEmail || '—'}</td><td className="px-4 py-4 whitespace-nowrap text-slate-500">{dateLabel(shop.registrationDate)}</td><td className="px-4 py-4"><StatusPill status={shop.status} /></td><td className="px-4 py-4 text-right tabular-nums">{shop.staffCount}</td><td className="px-4 py-4 text-right tabular-nums">{orderCountLabel(shop.orderCount)}</td><td className="px-5 py-4"><Link to={`/admin/shops/${shop.id}`} className="inline-flex items-center gap-1 whitespace-nowrap text-xs font-semibold text-brand">Details <ArrowRight size={14} /></Link></td></tr>)}</tbody></table></div><div className="flex items-center justify-between gap-3 border-t border-slate-100 px-4 py-3"><p className="text-xs text-slate-500">Showing {rows.length} of {total}</p><div className="flex gap-2"><button type="button" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40"><ChevronLeft size={15} />Previous</button><button type="button" disabled={page + 1 >= pages} onClick={() => setPage((p) => Math.min(pages - 1, p + 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40">Next<ChevronRight size={15} /></button></div></div></div></>}</div></>;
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
    <Link to="/admin/shops" className="mb-5 inline-flex items-center gap-2 text-sm font-semibold text-brand hover:text-teal-800"><ArrowLeft size={16} />Back to shops</Link>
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
      <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft xl:col-span-1"><div className="flex items-center gap-2"><FileCheck2 size={18} className="text-brand" /><h2 className="font-semibold">Documents</h2></div>{!shop.documents?.length ? <p className="mt-4 text-sm text-slate-500">No verification documents attached.</p> : <ul className="mt-3 divide-y divide-slate-100">{shop.documents.map((doc) => <li key={doc.id} className="flex items-center justify-between gap-2 py-3"><div className="min-w-0"><p className="truncate text-sm font-medium">{doc.originalFilename}</p><p className="text-xs text-slate-500">{doc.contentType} · {(doc.sizeBytes / (1024 * 1024)).toFixed(2)} MB</p></div><button type="button" onClick={() => download(doc)} aria-label={`Open ${doc.originalFilename} through authenticated API`} className="grid h-9 w-9 shrink-0 place-items-center rounded-lg text-brand hover:bg-teal-50"><Download size={16} /></button></li>)}</ul>}<p className="mt-3 text-xs leading-5 text-slate-400">Opened via authenticated API; no public URLs.</p></section>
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
  return <><PageHeading eyebrow="Platform administration" title="Users" description="Review account roles and current presence. Customer email addresses are not included." /><section className="rounded-3xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5"><label className="block max-w-sm text-sm font-medium text-slate-700">Filter by role<select value={role} onChange={(event) => { setRole(event.target.value); setPage(0); }} className="mt-1.5 min-h-11 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-teal-50"><option value="">All roles</option>{['PLATFORM_ADMIN', 'OWNER', 'STAFF', 'CUSTOMER'].map((value) => <option key={value} value={value}>{humanRole(value)}</option>)}</select></label></section><div className="mt-5">{error && <ErrorBanner error={error} onRetry={() => setReload((value) => value + 1)} />}{loading ? <LoadingState label="Loading users…" /> : error ? null : !rows.length ? <EmptyState icon={Users} title="No users found">No accounts match this role filter.</EmptyState> : <div className="overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-soft"><div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-4"><div><h2 className="font-semibold">Account directory</h2><p className="mt-0.5 text-xs text-slate-500">{total} total accounts · {size} per page</p></div><span className="text-xs text-slate-500">Page {page + 1} of {pages}</span></div><div className="overflow-x-auto"><table className="w-full min-w-[760px] text-left text-sm"><thead className="bg-slate-50 text-[10px] uppercase tracking-[.13em] text-slate-400"><tr><th className="px-5 py-3 font-bold">Name</th><th className="px-4 py-3 font-bold">Email</th><th className="px-4 py-3 font-bold">Role</th><th className="px-4 py-3 font-bold">Presence</th><th className="px-5 py-3 font-bold">Last seen</th></tr></thead><tbody className="divide-y divide-slate-100">{rows.map((user, index) => <tr key={`${user.role}-${user.name || 'user'}-${index}`}><td className="px-5 py-4 font-medium text-ink">{user.name || '—'}</td><td className="px-4 py-4 text-slate-500">{user.email || (user.role === 'CUSTOMER' ? 'Not displayed' : '—')}</td><td className="px-4 py-4"><span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-700">{humanRole(user.role)}</span></td><td className="px-4 py-4"><span className={`inline-flex items-center gap-2 rounded-full px-2.5 py-1 text-xs font-semibold ${user.online ? 'bg-emerald-50 text-emerald-800' : 'bg-slate-100 text-slate-600'}`}><span className={`h-2 w-2 rounded-full ${user.online ? 'bg-emerald-500' : 'bg-slate-400'}`} aria-hidden="true" />{user.online ? 'Online' : 'Offline'}</span></td><td className="px-5 py-4 text-xs text-slate-500">{lastSeenLabel(user.lastSeen)}</td></tr>)}</tbody></table></div><div className="flex items-center justify-between gap-3 border-t border-slate-100 px-4 py-3"><p className="text-xs text-slate-500">Showing {rows.length} of {total}</p><div className="flex gap-2"><button type="button" disabled={page === 0} onClick={() => setPage((value) => Math.max(0, value - 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40"><ChevronLeft size={15} />Previous</button><button type="button" disabled={page + 1 >= pages} onClick={() => setPage((value) => Math.min(pages - 1, value + 1))} className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-40">Next<ChevronRight size={15} /></button></div></div></div>}</div></>;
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
    <Route path="/owner" element={<RoleGuard roles={['OWNER']}><OwnerWorkspaceDashboard /></RoleGuard>} />
    <Route path="/shop-status" element={<Navigate to="/owner" replace />} />
    <Route path="/owner/profile" element={<RoleGuard roles={['OWNER']}><Navigate to="/owner" state={{ openPanel: 'profile' }} replace /></RoleGuard>} />
    <Route path="/shop-registration" element={<RoleGuard roles={['OWNER']}><RegistrationStatusPage /></RoleGuard>} />
    <Route path="/owner/orders" element={<RoleGuard roles={['OWNER']}><Navigate to="/owner" state={{ openPanel: 'orders' }} replace /></RoleGuard>} />
    <Route path="/owner/orders/:orderId" element={<RoleGuard roles={['OWNER']}><OrderDetailPage readOnly /></RoleGuard>} />
    <Route path="/owner/services" element={<RoleGuard roles={['OWNER']}><Navigate to="/owner" state={{ openPanel: 'services' }} replace /></RoleGuard>} />
    <Route path="/owner/add-ons" element={<RoleGuard roles={['OWNER']}><Navigate to="/owner" state={{ openPanel: 'services' }} replace /></RoleGuard>} />
    <Route path="/owner/staff" element={<RoleGuard roles={['OWNER']}><Navigate to="/owner" state={{ openPanel: 'staff' }} replace /></RoleGuard>} />
    <Route path="/owner/unclaimed" element={<RoleGuard roles={['OWNER']}><Navigate to="/owner" state={{ openPanel: 'pickup' }} replace /></RoleGuard>} />
    <Route path="/owner/reports" element={<RoleGuard roles={['OWNER']}><OwnerReportsPage /></RoleGuard>} />
    <Route path="/staff" element={<RoleGuard roles={['STAFF']}><StaffDashboard /></RoleGuard>} />
    <Route path="/staff/new-order" element={<RoleGuard roles={['STAFF']}><Navigate to="/staff" state={{ openPanel: 'new-order' }} replace /></RoleGuard>} />
    <Route path="/staff/orders" element={<RoleGuard roles={['STAFF']}><Navigate to="/staff" state={{ openPanel: 'orders' }} replace /></RoleGuard>} />
    <Route path="/staff/orders/:orderId" element={<RoleGuard roles={['STAFF']}><OrderDetailPage /></RoleGuard>} />
    <Route path="/staff/unclaimed" element={<RoleGuard roles={['STAFF']}><Navigate to="/staff" state={{ openPanel: 'pickup' }} replace /></RoleGuard>} />
    <Route path="/paypal/return" element={<RoleGuard roles={['CUSTOMER', 'STAFF']}><PayPalReturnPage mode="return" /></RoleGuard>} />
    <Route path="/paypal/cancel" element={<RoleGuard roles={['CUSTOMER', 'STAFF']}><PayPalReturnPage mode="cancel" /></RoleGuard>} />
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
