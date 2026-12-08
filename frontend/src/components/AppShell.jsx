import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import {
  Building2, ChevronRight, ClipboardList, FileCheck2, LayoutDashboard, Lock, Mail, Menu, PackageCheck,
  Plus, Store, Users, Wrench,
} from 'lucide-react';
import api, { apiErrorMessage } from '../api.js';
import { useAuth } from '../AuthContext.jsx';
import ConfirmDialog from '../ConfirmDialog.jsx';
import Toast from '../Toast.jsx';
import { customerMenuForInvitations, dismissInvitationPrompt, undismissedInvitations } from '../invitationInbox.js';
import Brand from './Brand.jsx';
import Sidebar from './Sidebar.jsx';
import MobileDrawer from './MobileDrawer.jsx';
import UserMenu from './UserMenu.jsx';
import NotificationBell from './NotificationBell.jsx';

const ROLE_LABEL = { PLATFORM_ADMIN: 'Platform admin', OWNER: 'Owner', STAFF: 'Staff', CUSTOMER: 'Customer' };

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

const STAFF_PAGE_NAMES = {
  '/staff': 'Dashboard',
  '/staff/new-order': 'New order',
  '/staff/orders': 'Orders',
  '/staff/unclaimed': 'Pickup Queue',
  '/staff/services': 'Services and Add-ons',
  '/profile': 'Profile',
};
function staffPageName(pathname) {
  if (STAFF_PAGE_NAMES[pathname]) return STAFF_PAGE_NAMES[pathname];
  if (pathname.startsWith('/staff/orders/')) return 'Order details';
  return 'Workspace';
}

const OWNER_PAGE_NAMES = {
  '/owner': 'Dashboard',
  '/owner/orders': 'Orders',
  '/owner/services': 'Services and Add-ons',
  '/owner/add-ons': 'Services and Add-ons',
  '/owner/staff': 'Staff',
  '/owner/unclaimed': 'Pickup Queue',
  '/owner/reports': 'Reports',
  '/owner/profile': 'Shop Profile',
  '/shop-registration': 'Registration status',
  '/profile': 'Profile',
};
function ownerPageName(pathname) {
  if (OWNER_PAGE_NAMES[pathname]) return OWNER_PAGE_NAMES[pathname];
  if (pathname.startsWith('/owner/orders/')) return 'Order details';
  return 'Workspace';
}

const ADMIN_PAGE_NAMES = {
  '/admin': 'Platform overview',
  '/admin/shops': 'Shops',
  '/admin/users': 'Users',
  '/profile': 'Profile',
};
function adminPageName(pathname) {
  if (ADMIN_PAGE_NAMES[pathname]) return ADMIN_PAGE_NAMES[pathname];
  if (pathname.startsWith('/admin/shops/')) return 'Shop details';
  return 'Workspace';
}

function initialsFor(name, email) {
  const source = (name || email || 'Account').trim();
  const parts = source.split(/\s+/).filter(Boolean);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function customerItemActive(item, location) {
  if (item.hash) return location.pathname === item.path && location.hash === item.hash;
  if (item.path === '/customer/orders') return location.pathname === item.path && !location.hash;
  return location.pathname === item.path || location.pathname.startsWith(`${item.path}/`);
}

function CustomerHeader({ menu, pendingInvitations, user, onSignOut }) {
  const location = useLocation();
  const navRef = useRef(null);
  const [pill, setPill] = useState({ left: 0, width: 0, ready: false });

  useLayoutEffect(() => {
    const measure = () => {
      const active = navRef.current?.querySelector('[aria-current="page"]');
      setPill(active
        ? { left: active.offsetLeft, width: active.offsetWidth, ready: true }
        : { left: 0, width: 0, ready: false });
    };
    measure();
    window.addEventListener('resize', measure);
    return () => window.removeEventListener('resize', measure);
  }, [location.pathname, location.hash, menu.length]);

  return (
    <header className="customer-topbar">
      <div className="customer-topbar-inner">
        <Brand />
        <nav ref={navRef} aria-label="Customer navigation" className="customer-nav">
          <span
            aria-hidden="true"
            className={`customer-nav-pill ${pill.ready ? 'is-ready' : ''}`}
            style={{ width: pill.width, transform: `translateX(${pill.left}px)` }}
          />
          {menu.map((item) => {
            const Icon = item.icon;
            const active = customerItemActive(item, location);
            const badge = item.invitationBadge ? pendingInvitations.length : 0;
            return (
              <Link
                key={item.label}
                to={item.to}
                aria-current={active ? 'page' : undefined}
                className={`customer-nav-link ${active ? 'is-active' : ''}`}
              >
                <Icon size={16} aria-hidden="true" />
                <span className="customer-nav-label">{item.label}</span>
                {badge > 0 && <span className="sidebar-badge ml-0">{badge > 9 ? '9+' : badge}</span>}
              </Link>
            );
          })}
        </nav>
        <div className="customer-topbar-user gap-1">
          <NotificationBell />
          <UserMenu variant="topbar" {...user} onSignOut={onSignOut} />
        </div>
      </div>
    </header>
  );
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
  const menuButtonRef = useRef(null);
  const role = session?.role || 'CUSTOMER';
  const baseMenu = role === 'CUSTOMER' ? customerMenuForInvitations(NAV.CUSTOMER, pendingInvitations) : NAV[role] || [];
  const menu = role === 'CUSTOMER' && session?.pendingShopId
    ? baseMenu.map((item) => item.path === '/register-shop'
      ? { ...item, label: 'Registration status', to: '/shop-registration', path: '/shop-registration', icon: FileCheck2 }
      : item)
    : baseMenu;
  const currentPrompt = useMemo(() => role === 'CUSTOMER' ? undismissedInvitations(pendingInvitations)[0] : null,
    [role, pendingInvitations, promptDismissals]);
  const name = session?.fullName || session?.name || firebaseUser?.displayName || 'Account';
  const email = session?.email || firebaseUser?.email || 'Email unavailable';
  const initials = initialsFor(name, email);
  const closeMobile = useCallback(() => setMobileOpen(false), []);

  useEffect(() => { setMobileOpen(false); }, [location.pathname, location.search, location.hash]);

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

  const user = { name, email, initials, roleLabel: humanRole(role) };
  const variant = role === 'STAFF' ? 'staff' : role === 'OWNER' ? 'owner' : role === 'PLATFORM_ADMIN' ? 'admin' : 'customer';
  const shopName = session?.shop?.name || session?.shopName || 'Your shop';
  const readOnlyCatalog = variant === 'staff' && location.pathname === '/staff/services';

  return (
    <div className={`app-shell ${variant === 'customer' ? 'customer-shell' : ''}`}>
      <Toast type={inviteToast?.type} message={inviteToast?.message} onDismiss={() => setInviteToast(null)} />
      {variant === 'customer'
        ? <CustomerHeader menu={menu} pendingInvitations={pendingInvitations} user={user} onSignOut={leave} />
        : <Sidebar menu={menu} pendingInvitations={pendingInvitations} {...user} onSignOut={leave} variant={variant} />}
      <div className={`app-shell-main-area ${variant === 'owner' ? 'owner-canvas' : ''}`} data-variant={variant}>
        <header className="mobile-strip">
          <button
            ref={menuButtonRef}
            type="button"
            aria-label="Open navigation"
            aria-expanded={mobileOpen}
            aria-controls="mobile-navigation"
            onClick={() => setMobileOpen(true)}
            className="grid h-11 w-11 place-items-center rounded-xl text-slate-600 hover:bg-slate-100"
          >
            <Menu size={21} aria-hidden="true" />
          </button>
          <Brand compact />
        </header>
        {variant === 'staff' && (
          <div className="workspace-topbar">
            <p className="topbar-crumb flex min-w-0 items-center gap-1.5">
              <span>Staff workspace</span>
              <ChevronRight size={14} aria-hidden="true" />
              <b className="truncate">{staffPageName(location.pathname)}</b>
            </p>
            <div className="flex shrink-0 items-center gap-2">
              {readOnlyCatalog ? (
                <span className="topbar-pill topbar-pill-muted shrink-0"><Lock size={14} aria-hidden="true" /> Read-only</span>
              ) : (
                <span className="topbar-pill shrink-0"><span className="topbar-pill-dot" aria-hidden="true" /> <Store size={14} aria-hidden="true" /> <span className="max-w-[220px] truncate">{shopName}</span></span>
              )}
              <NotificationBell />
            </div>
          </div>
        )}
        {variant === 'owner' && (
          <div className="workspace-topbar">
            <p className="topbar-crumb flex min-w-0 items-center gap-1.5">
              <span>Owner workspace</span>
              <ChevronRight size={14} aria-hidden="true" />
              <b className="truncate">{ownerPageName(location.pathname)}</b>
            </p>
            <div className="flex shrink-0 items-center gap-2">
              <span className="topbar-pill shrink-0"><span className="topbar-pill-dot" aria-hidden="true" /> <Store size={14} aria-hidden="true" /> <span className="max-w-[220px] truncate">{shopName}</span></span>
              <NotificationBell />
            </div>
          </div>
        )}
        {variant === 'admin' && (
          <div className="workspace-topbar">
            <p className="topbar-crumb flex min-w-0 items-center gap-1.5">
              <span>Platform administration</span>
              <ChevronRight size={14} aria-hidden="true" />
              <b className="truncate">{adminPageName(location.pathname)}</b>
            </p>
            <div className="flex shrink-0 items-center gap-2">
              <span className="topbar-pill shrink-0"><span className="topbar-pill-dot" aria-hidden="true" /> Platform admin</span>
              <NotificationBell />
            </div>
          </div>
        )}
        <main className="app-shell-main page-enter">{children}</main>
        <footer className="mt-auto border-t border-line bg-white px-4 py-4 text-xs text-slate-500 sm:px-6">
          <div className="mx-auto max-w-[1280px]">SpindleTrack · Multi-shop laundry workspace</div>
        </footer>
      </div>
      <MobileDrawer
        open={mobileOpen}
        onClose={closeMobile}
        returnFocusRef={menuButtonRef}
        menu={menu}
        pendingInvitations={pendingInvitations}
        {...user}
        onSignOut={leave}
      />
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
