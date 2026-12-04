import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import {
  Building2, ClipboardList, FileCheck2, LayoutDashboard, Mail, Menu, PackageCheck,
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

function initialsFor(name, email) {
  const source = (name || email || 'Account').trim();
  const parts = source.split(/\s+/).filter(Boolean);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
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
  const menu = role === 'CUSTOMER' ? customerMenuForInvitations(NAV.CUSTOMER, pendingInvitations) : NAV[role] || [];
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

  return (
    <div className="app-shell">
      <Toast type={inviteToast?.type} message={inviteToast?.message} onDismiss={() => setInviteToast(null)} />
      <Sidebar menu={menu} pendingInvitations={pendingInvitations} {...user} onSignOut={leave} />
      <div className="app-shell-main-area">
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
        <main className="app-shell-main page-enter">{children}</main>
        <footer className="mt-auto border-t border-line bg-white px-4 py-4 text-xs text-slate-500 sm:px-6">
          <div className="mx-auto max-w-[1280px]">SpindleTrack - Multi-shop laundry workspace</div>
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
