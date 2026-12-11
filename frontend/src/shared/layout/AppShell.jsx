import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import {
  Building2, ChevronRight, ClipboardList, FileCheck2, LayoutDashboard, Lock, Mail, Menu, PackageCheck,
  Plus, Store, Users, UserX, Wrench,
} from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { refreshAccountFeed, subscribeToAccountFeed } from '@shared/services/accountPoller.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import CheckoutDraftPrompt from '@features/payment/components/CheckoutDraftPrompt.jsx';
import { customerMenuForInvitations, dismissInvitationPrompt, undismissedInvitations } from '@shared/utils/invitationInbox.js';
import { initialsFor } from '@shared/utils/initialsAvatar.js';
import { invitationIdsRemoved, roleRefreshNotificationIds } from '@shared/utils/roleRefresh.js';
import Brand from '@shared/layout/Brand.jsx';
import BrandLogo from '@shared/layout/BrandLogo.jsx';
import Sidebar from '@shared/layout/Sidebar.jsx';
import MobileDrawer from '@shared/layout/MobileDrawer.jsx';
import Navbar from '@shared/layout/Navbar.jsx';
import NotificationBell from '@shared/layout/NotificationBell.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';

const ROLE_LABEL = { PLATFORM_ADMIN: 'Platform admin', OWNER: 'Owner', STAFF: 'Staff', CUSTOMER: 'Customer' };

const NAV = {
  CUSTOMER: [
    { label: 'Home', to: '/customer/orders', path: '/customer/orders', icon: LayoutDashboard },
    { label: 'Find a shop', to: '/shops', path: '/shops', icon: Store },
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
    { label: 'Account requests', to: '/admin/account-requests', path: '/admin/account-requests', icon: UserX },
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
  '/admin/account-requests': 'Account requests',
  '/profile': 'Profile',
};
function adminPageName(pathname) {
  if (ADMIN_PAGE_NAMES[pathname]) return ADMIN_PAGE_NAMES[pathname];
  if (pathname.startsWith('/admin/shops/')) return 'Shop details';
  return 'Workspace';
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
  const seenInvitationIds = useRef(null);
  const handledRoleNotificationIds = useRef(new Set());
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
  const refreshRole = useCallback(async () => {
    if (!firebaseUser) return;
    try {
      await firebaseUser.getIdToken(true);
      await syncSession(firebaseUser);
    } catch { /* Keep the current session if the refresh fails. */ }
  }, [firebaseUser, syncSession]);

  useEffect(() => { setMobileOpen(false); }, [location.pathname, location.search, location.hash]);

  useEffect(() => {
    if (role !== 'CUSTOMER' || !firebaseUser?.emailVerified) { setPendingInvitations([]); return undefined; }
    const onInvitations = (data) => {
      setPendingInvitations(data);
      const ids = (Array.isArray(data) ? data : []).map((row) => row.invitationId).filter(Boolean);
      const removed = invitationIdsRemoved(seenInvitationIds.current, ids);
      seenInvitationIds.current = ids;
      if (removed) void refreshRole();
    };
    const unsubscribe = subscribeToAccountFeed('invitations', onInvitations);
    const refreshAfterAction = () => { void refreshAccountFeed('invitations'); };
    window.addEventListener('spindletrack:invitations-changed', refreshAfterAction);
    return () => {
      unsubscribe();
      window.removeEventListener('spindletrack:invitations-changed', refreshAfterAction);
    };
  }, [role, firebaseUser, refreshRole]);

  useEffect(() => {
    if (role !== 'CUSTOMER' || !firebaseUser?.emailVerified) return undefined;
    return subscribeToAccountFeed('notifications', (items) => {
      const pending = roleRefreshNotificationIds(items, role)
        .filter((id) => !handledRoleNotificationIds.current.has(id));
      if (!pending.length) return;
      pending.forEach((id) => handledRoleNotificationIds.current.add(id));
      void refreshRole();
    });
  }, [role, firebaseUser, refreshRole]);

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
  const shopImageUrl = session?.shop?.profileImageUrl || session?.shopImageUrl || null;
  const readOnlyCatalog = variant === 'staff' && location.pathname === '/staff/services';

  useEffect(() => {
    if (!firebaseUser) return undefined;
    const refreshSession = () => { void firebaseUser.getIdToken()
      .then(() => syncSession(firebaseUser))
      .catch(() => { /* Keep the last known session if the refresh fails. */ }); };
    window.addEventListener('spindletrack:shop-image-changed', refreshSession);
    return () => window.removeEventListener('spindletrack:shop-image-changed', refreshSession);
  }, [firebaseUser, syncSession]);

  return (
    <div className={`app-shell ${variant === 'customer' ? 'customer-shell' : ''}`}>
      <Toast type={inviteToast?.type} message={inviteToast?.message} onDismiss={() => setInviteToast(null)} />
      {variant === 'customer'
        ? <Navbar menu={menu} pendingInvitations={pendingInvitations} user={user} onSignOut={leave} />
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
                <span className="topbar-pill shrink-0"><span className="topbar-pill-dot" aria-hidden="true" /> <ShopAvatar src={shopImageUrl} name={shopName} size={24} /> <span className="max-w-[220px] truncate">{shopName}</span></span>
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
              <span className="topbar-pill shrink-0"><span className="topbar-pill-dot" aria-hidden="true" /> <ShopAvatar src={shopImageUrl} name={shopName} size="sm" /> <span className="max-w-[220px] truncate">{shopName}</span></span>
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
          <div className="mx-auto flex max-w-[1280px] flex-wrap items-center gap-x-3 gap-y-2"><BrandLogo size="sm" /><span>SpindleTrack · Multi-shop laundry workspace</span></div>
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
      {variant === 'customer' && firebaseUser?.emailVerified && <CheckoutDraftPrompt />}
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
      {variant === 'customer' && firebaseUser?.emailVerified && <CheckoutDraftPrompt />}
    </div>
  );
}
