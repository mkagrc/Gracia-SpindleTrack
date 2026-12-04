import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import {
  Building2, ChevronDown, ClipboardList, Droplets, FileCheck2, LayoutDashboard,
  LogOut, Mail, Menu, PackageCheck, Plus, ShieldCheck, Store, UserRound, Users, Wrench, X,
} from 'lucide-react';
import api, { apiErrorMessage } from '../api.js';
import { useAuth } from '../AuthContext.jsx';
import ConfirmDialog from '../ConfirmDialog.jsx';
import Toast from '../Toast.jsx';
import { customerMenuForInvitations, dismissInvitationPrompt, undismissedInvitations } from '../invitationInbox.js';

const ROLE_LABEL = { PLATFORM_ADMIN: 'Platform Admin', OWNER: 'Owner', STAFF: 'Staff', CUSTOMER: 'Customer' };
const ROLE_CHIP = {
  OWNER: 'role-owner',
  STAFF: 'role-staff',
  CUSTOMER: 'role-customer',
  PLATFORM_ADMIN: 'role-admin',
};

const NAV = {
  CUSTOMER: [
    { label: 'Home', to: '/customer/orders', path: '/customer/orders', icon: LayoutDashboard },
    { label: 'Find a shop', to: '/shops', path: '/shops', icon: Store },
    { label: 'My orders', to: '/customer/orders#orders', path: '/customer/orders', hash: '#orders', icon: ClipboardList },
    { label: 'Register your shop', to: '/register-shop', path: '/register-shop', icon: Building2 },
    { label: 'Invitations', to: '/customer/invitations', path: '/customer/invitations', icon: Mail, invitationBadge: true },
  ],
  STAFF: [
    { label: 'Dashboard', to: '/staff', path: '/staff', end: true, icon: LayoutDashboard },
    { label: 'New order', to: '/staff/new-order', path: '/staff/new-order', icon: Plus },
    { label: 'Orders', to: '/staff/orders', path: '/staff/orders', icon: ClipboardList },
    { label: 'Pickup Queue', to: '/staff/unclaimed', path: '/staff/unclaimed', icon: PackageCheck },
    { label: 'Services and Add-ons', to: '/staff/services', path: '/staff/services', icon: Wrench },
  ],
  OWNER: [
    { label: 'Dashboard', to: '/owner', path: '/owner', end: true, icon: LayoutDashboard },
    { label: 'Orders', to: '/owner/orders', path: '/owner/orders', icon: ClipboardList },
    { label: 'Services and Add-ons', to: '/owner/services', path: '/owner/services', altPaths: ['/owner/add-ons'], icon: Wrench },
    { label: 'Staff', to: '/owner/staff', path: '/owner/staff', icon: Users },
    { label: 'Pickup Queue', to: '/owner/unclaimed', path: '/owner/unclaimed', icon: PackageCheck },
    { label: 'Reports', to: '/owner/reports', path: '/owner/reports', icon: FileCheck2 },
    { label: 'Shop Profile', to: '/owner/profile', path: '/owner/profile', icon: Store },
    { label: 'Registration status', to: '/shop-registration', path: '/shop-registration', icon: FileCheck2 },
  ],
  PLATFORM_ADMIN: [
    { label: 'Dashboard', to: '/admin', path: '/admin', end: true, icon: LayoutDashboard },
    { label: 'Shops', to: '/admin/shops', path: '/admin/shops', icon: Building2 },
    { label: 'Users', to: '/admin/users', path: '/admin/users', icon: Users },
  ],
};

function humanRole(role) { return ROLE_LABEL[role] || role?.replaceAll('_', ' ') || 'Account'; }

function initialsFor(name, email) {
  const source = (name || email || 'Account').trim();
  const parts = source.split(/\s+/).filter(Boolean);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function itemIsActive(item, location) {
  const onPath = location.pathname === item.path || (item.altPaths || []).includes(location.pathname);
  if (item.hash) return location.pathname === item.path && location.hash === item.hash;
  if (item.path === '/customer/orders') return location.pathname === item.path && !location.hash;
  if (item.end) return location.pathname === item.path;
  return onPath || location.pathname.startsWith(`${item.path}/`);
}

export function Brand({ compact = false, onDark = false }) {
  const linkTone = onDark ? 'text-white focus:ring-gold' : 'text-ink focus:ring-brand-light';
  const markTone = onDark ? 'bg-white text-brand-950 ring-1 ring-gold/70' : 'brand-mark text-white';
  return (
    <Link to="/" className={`inline-flex items-center gap-3 rounded-xl focus:outline-none focus:ring-4 ${linkTone}`} aria-label="SpindleTrack home">
      <span className={`grid h-10 w-10 place-items-center rounded-2xl shadow-sm ${markTone}`}>
        <Droplets size={22} aria-hidden="true" />
      </span>
      <span>
        <span className="block text-base font-bold tracking-tight">SpindleTrack</span>
        {!compact && <span className={`block text-[10px] font-semibold uppercase tracking-[0.18em] ${onDark ? 'text-slate-300' : 'text-slate-400'}`}>Laundry operations</span>}
      </span>
    </Link>
  );
}

function AvatarMenu({ session, firebaseUser, role, onSignOut }) {
  const location = useLocation();
  const [open, setOpen] = useState(false);
  const wrapRef = useRef(null);
  const buttonRef = useRef(null);
  const menuRef = useRef(null);
  const name = session?.fullName || session?.name || firebaseUser?.displayName || 'Account';
  const email = session?.email || firebaseUser?.email || 'Email unavailable';
  const initials = initialsFor(name, email);

  const close = (focusButton = true) => {
    setOpen(false);
    if (focusButton) window.setTimeout(() => buttonRef.current?.focus(), 0);
  };

  useEffect(() => {
    if (!open) return undefined;
    const onPointerDown = (event) => {
      if (!wrapRef.current?.contains(event.target)) close();
    };
    const onKeyDown = (event) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        close();
      }
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    const firstItem = menuRef.current?.querySelector('[role="menuitem"]');
    firstItem?.focus();
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  useEffect(() => { setOpen(false); }, [location.pathname, location.search, location.hash]);

  return (
    <div ref={wrapRef} className="relative">
      <button
        ref={buttonRef}
        type="button"
        aria-label="Account menu"
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => setOpen((value) => !value)}
        onKeyDown={(event) => { if (event.key === 'ArrowDown') { event.preventDefault(); setOpen(true); } }}
        className="avatar-button"
      >
        <span className="grid h-8 w-8 place-items-center rounded-full bg-brand text-xs font-bold text-white">{initials}</span>
        <ChevronDown size={15} aria-hidden="true" className={`text-slate-400 transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>
      {open && (
        <div ref={menuRef} role="menu" aria-label="Account menu" className="avatar-menu dropdown-in">
          <div className="border-b border-slate-100 px-4 py-3">
            <p className="truncate text-sm font-semibold text-ink">{name}</p>
            <p className="mt-0.5 truncate text-xs text-slate-500">{email}</p>
            <span className={`role-badge mt-2 ${ROLE_CHIP[role] || 'role-customer'}`}>{humanRole(role)}</span>
          </div>
          <div className="p-2">
            <Link role="menuitem" to="/profile" onClick={() => close(false)} className="flex min-h-10 items-center gap-2 rounded-xl px-3 text-sm font-medium text-slate-700 hover:bg-slate-50">
              <UserRound size={16} aria-hidden="true" /> View profile
            </Link>
            <Link role="menuitem" to="/profile?changePassword=1" onClick={() => close(false)} className="flex min-h-10 items-center gap-2 rounded-xl px-3 text-sm font-medium text-slate-700 hover:bg-slate-50">
              <ShieldCheck size={16} aria-hidden="true" /> Change password
            </Link>
            <div className="mx-3 my-2 rounded-xl bg-brand-50 p-3 text-xs leading-5 text-brand-900">
              <span className="flex items-center gap-1.5 font-semibold"><ShieldCheck size={14} /> Private by design</span>
              <p className="mt-1 text-brand-800/80">Your access is limited to the role and shop assigned to your account.</p>
            </div>
            <button
              type="button"
              role="menuitem"
              onClick={async () => { setOpen(false); await onSignOut(); }}
              className="flex min-h-10 w-full items-center gap-2 rounded-xl px-3 text-left text-sm font-semibold text-rose-700 hover:bg-rose-50"
            >
              <LogOut size={16} aria-hidden="true" /> Sign out
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

function NavItems({ menu, location, pendingInvitations, onNavigate, block = false }) {
  return menu.map((item) => {
    const Icon = item.icon;
    const active = itemIsActive(item, location);
    return (
      <Link
        key={item.label}
        to={item.to}
        onClick={onNavigate}
        className={`nav-pill ${block ? 'min-h-11 w-full justify-start' : ''} ${active ? 'is-active' : ''}`}
        aria-current={active ? 'page' : undefined}
      >
        {block && <Icon size={17} aria-hidden="true" />}
        <span>{item.label}</span>
        {item.invitationBadge && pendingInvitations.length > 0 && (
          <span aria-label={`${pendingInvitations.length} pending invitations`} className="grid min-h-5 min-w-5 place-items-center rounded-full bg-rose-600 px-1.5 text-[10px] font-bold text-white">
            {pendingInvitations.length > 9 ? '9+' : pendingInvitations.length}
          </span>
        )}
      </Link>
    );
  });
}

export default function AppShell({ children }) {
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
  const menu = role === 'CUSTOMER' ? customerMenuForInvitations(NAV.CUSTOMER, pendingInvitations) : NAV[role] || [];
  const currentPrompt = useMemo(() => role === 'CUSTOMER' ? undismissedInvitations(pendingInvitations)[0] : null,
    [role, pendingInvitations, promptDismissals]);

  useEffect(() => setMobileOpen(false), [location.pathname, location.search, location.hash]);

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

  return (
    <div className="flex min-h-[100dvh] flex-col bg-canvas text-ink">
      <Toast type={inviteToast?.type} message={inviteToast?.message} onDismiss={() => setInviteToast(null)} />
      <header className="top-nav">
        <div className="top-nav-inner">
          <Brand />
          <nav aria-label="Main navigation" className="top-nav-desktop mx-auto items-center gap-1">
            <NavItems menu={menu} location={location} pendingInvitations={pendingInvitations} />
          </nav>
          <div className="ml-auto flex items-center gap-2">
            <span className={`role-badge hidden sm:inline-flex ${ROLE_CHIP[role] || 'role-customer'}`}>{humanRole(role)}</span>
            <AvatarMenu session={session} firebaseUser={firebaseUser} role={role} onSignOut={leave} />
            <button
              type="button"
              aria-label={mobileOpen ? 'Close navigation' : 'Open navigation'}
              aria-expanded={mobileOpen}
              aria-controls="mobile-navigation"
              onClick={() => setMobileOpen((value) => !value)}
              className="top-nav-burger grid h-11 w-11 place-items-center rounded-xl text-slate-600 hover:bg-slate-100"
            >
              {mobileOpen ? <X size={21} /> : <Menu size={21} />}
            </button>
          </div>
        </div>
        {mobileOpen && (
          <div id="mobile-navigation" className="top-nav-mobile">
            <div className="mb-3 flex items-center justify-between gap-3 px-1">
              <div className="min-w-0">
                <p className="truncate text-sm font-semibold text-ink">{session?.fullName || 'Signed-in user'}</p>
                <p className="truncate text-xs text-slate-500">{humanRole(role)}</p>
              </div>
              <span className={`role-badge ${ROLE_CHIP[role] || 'role-customer'}`}>{humanRole(role)}</span>
            </div>
            <nav aria-label="Mobile navigation" className="flex flex-col gap-1">
              <NavItems menu={menu} location={location} pendingInvitations={pendingInvitations} onNavigate={() => setMobileOpen(false)} block />
            </nav>
            <div className="mt-3 flex flex-col gap-1 border-t border-slate-100 pt-3">
              <Link to="/profile" onClick={() => setMobileOpen(false)} className="flex min-h-11 items-center gap-2 rounded-xl px-3 text-sm font-medium text-slate-700 hover:bg-slate-50">
                <UserRound size={17} /> View profile
              </Link>
              <Link to="/profile?changePassword=1" onClick={() => setMobileOpen(false)} className="flex min-h-11 items-center gap-2 rounded-xl px-3 text-sm font-medium text-slate-700 hover:bg-slate-50">
                <ShieldCheck size={17} /> Change password
              </Link>
              <button type="button" onClick={leave} className="flex min-h-11 items-center gap-2 rounded-xl px-3 text-left text-sm font-semibold text-rose-700 hover:bg-rose-50">
                <LogOut size={17} /> Sign out
              </button>
              <p className="px-3 pt-2 text-xs leading-5 text-slate-500">Private by design: your access is limited to your role and shop.</p>
            </div>
          </div>
        )}
      </header>
      <main className="app-shell-main page-enter">{children}</main>
      <footer className="mt-auto border-t border-slate-200 bg-white px-4 py-4 text-xs text-slate-500 sm:px-6">
        <div className="mx-auto flex max-w-[1280px] flex-wrap items-center justify-between gap-2">
          <span>SpindleTrack - Multi-shop laundry workspace</span>
          <span className="inline-flex items-center gap-1.5 text-slate-400"><ShieldCheck size={13} /> Private by design</span>
        </div>
      </footer>
      {currentPrompt && (
        <div role="dialog" aria-modal="true" aria-labelledby="invitation-prompt-title" className="fixed inset-0 z-50 grid place-items-center bg-slate-950/45 p-4">
          <section className="w-full max-w-lg rounded-[20px] bg-white p-6 shadow-2xl">
            <p className="page-eyebrow">Staff invitation</p>
            <h2 id="invitation-prompt-title" className="mt-2 text-xl font-semibold text-ink">{currentPrompt.shopName} invited you to join as staff</h2>
            <p className="mt-2 text-sm leading-6 text-slate-600">Accept to join this shop, or decline to remove this invitation from your pending inbox.</p>
            <div className="mt-5 flex flex-wrap gap-2">
              <button type="button" disabled={inviteBusy} onClick={() => acceptPrompt(currentPrompt)} className="btn-primary">{inviteBusy ? 'Please wait…' : 'Accept'}</button>
              <button type="button" disabled={inviteBusy} onClick={() => setConfirmDecline(currentPrompt)} className="btn-danger">Decline</button>
              <button type="button" disabled={inviteBusy} onClick={() => dismissPrompt(currentPrompt)} className="btn-secondary">Not now</button>
            </div>
          </section>
        </div>
      )}
      {confirmDecline && <ConfirmDialog title="Decline shop invitation?" message={`Decline the invitation to “${confirmDecline.shopName}”? It will be removed from your pending inbox.`} confirmLabel="Decline invitation" cancelLabel="Cancel" tone="danger" loading={inviteBusy} onConfirm={declinePrompt} onCancel={() => setConfirmDecline(null)} formatError={apiErrorMessage} />}
    </div>
  );
}
