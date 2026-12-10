import { Component, Fragment, useEffect, useRef } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { AlertTriangle } from 'lucide-react';
import { useAuth } from '@shared/services/AuthContext.jsx';
import AppShell from '@shared/layout/AppShell.jsx';
import { homeFor, LoadingState } from '@shared/components/AppPrimitives.jsx';
import { roleMayAccess } from '@app/roleAccess.js';
import { publicLayoutMode } from '@app/routeLayout.js';
import { postAuthDestination, rememberInvitationReturn } from '@shared/utils/invitationReturn.js';

import { ForgotPasswordPage, HomePage, LegalPage, PublicFrame, SignInPage } from '@features/welcome/pages/WelcomeAuthPages.jsx';
import { RegistrationStatusPage, ShopRegistrationPage } from '@features/welcome/pages/ShopRegistrationPages.jsx';
import PublicOrderLookupPage from '@features/welcome/pages/PublicOrderLookupPage.jsx';
import PublicShopsPage from '@features/welcome/pages/PublicShopsPage.jsx';
import AcceptInvitationPage from '@features/welcome/pages/AcceptInvitationPage.jsx';

import CustomerOrdersPage from '@features/customer/pages/CustomerOrdersPage.jsx';
import CustomerOrderDetailPage from '@features/customer/pages/CustomerOrderDetailPage.jsx';
import CustomerInvitationsPage from '@features/customer/pages/CustomerInvitationsPage.jsx';

import StaffDashboard, { StaffCatalogPage } from '@features/staff/pages/StaffDashboard.jsx';
import StaffOrdersPage from '@features/staff/pages/StaffOrdersPage.jsx';

import { OwnerBentoDashboard, ShopProfilePage } from '@features/owner/pages/OwnerShopPages.jsx';
import OwnerOrdersPage from '@features/owner/pages/OwnerOrdersPage.jsx';
import { OwnerAddOnsPage, OwnerServicesAndAddOnsPage } from '@features/owner/pages/OwnerCatalogPages.jsx';
import { OwnerReportsPage } from '@features/owner/pages/OwnerOperationsPages.jsx';
import OwnerStaffPage from '@features/owner/pages/OwnerStaffPage.jsx';

import AdminDashboardPage from '@features/admin/pages/AdminDashboardPage.jsx';
import AdminAccountRequestsPage from '@features/admin/pages/AdminAccountRequestsPage.jsx';
import { AdminShopDetailPage, AdminShopsPage, AdminUsersPage } from '@features/admin/pages/AdminManagementPages.jsx';

import PayPalReturnPage from '@features/payment/paypal/PayPalReturnPage.jsx';

import ProfilePage from '@shared/components/ProfilePage.jsx';
import { OrderDetailPage } from '@shared/components/OrdersPages.jsx';
import { OwnerUnclaimedPage } from '@shared/components/UnclaimedOrdersPage.jsx';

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
    <Route path="/admin/account-requests" element={<RoleGuard roles={['PLATFORM_ADMIN']}><AdminAccountRequestsPage /></RoleGuard>} />
    <Route path="/accept-invitation" element={<AcceptInvitationPage />} />
    <Route path="/sign-in" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="/create-account" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="/forgot-password" element={<Navigate to={postAuthDestination(session, '')} replace />} />
    <Route path="*" element={<Navigate to={homeFor(session)} replace />} />
  </Routes></AppShell>;
}
export default function App() { return <AppErrorBoundary><AppRoutes /></AppErrorBoundary>; }
