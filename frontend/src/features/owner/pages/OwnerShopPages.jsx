import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle, ArrowRight, Check, ClipboardList, Clock3, ImagePlus,
  LoaderCircle, MapPin, Package, Search, Store, Trash2, Users, Wrench,
} from 'lucide-react';
import { Area, AreaChart, CartesianGrid, ReferenceDot, ResponsiveContainer, Tooltip as ChartTooltip, XAxis, YAxis } from 'recharts';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import { Card, CountUp, EmptyState, HeroCard, ListRow, PageHeader as PageHeading, PaymentBadge, StageBadge, StatCard } from '@shared/components/BentoUI.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import ImageCropModal from '@shared/components/ImageCropModal.jsx';
import { reverseGeocode } from '@shared/services/publicShopDirectory.js';
import { CEBU_MUNICIPALITIES, DEFAULT_PROVINCE } from '@shared/utils/cebuMunicipalities.js';
import { PH_BOUNDS, isValidPhCoordinate, phCoordinateIssue } from '@shared/utils/philippines.js';
import { DAY_LABELS as WEEKDAY_LABELS, hasOpenHours, normalizeSchedule } from '@shared/utils/openHours.js';
import { normalizePagedRows, normalizeReadyOrderLists } from '@shared/utils/orderPageData.js';
import { formatPeso } from '@shared/utils/formatters.js';
import useLiveOrderStatus from '@shared/hooks/useLiveOrderStatus.js';
import { applyLiveStages } from '@shared/services/orderStatusRealtime.js';
import {
  ErrorBanner, lastSeenLabel, LoadingState, LocationPickerWrapper,
  MunicipalityFields, StatusPill, TextAreaField, TextField,
} from '@shared/components/AppPrimitives.jsx';

function staffInitials(name) {
  const parts = String(name || 'Staff').trim().split(/\s+/).filter(Boolean);
  if (parts.length < 2) return (parts[0] || 'ST').slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export function OwnerStaffPresenceCard({ className = '' }) {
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

export function OwnerBentoDashboard() {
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

  const liveStages = useLiveOrderStatus(recentOrders.map((order) => order.id), {
    enabled: recentOrders.length > 0,
    onChange: () => setReload((value) => value + 1),
  });
  const displayRecentOrders = applyLiveStages(recentOrders, liveStages);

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
        {!displayRecentOrders.length ? <EmptyState icon={ClipboardList} title="No orders yet">New shop orders will appear here.</EmptyState> : (
          <div className="divide-y divide-line/70">
            {displayRecentOrders.map((order) => (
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

function municipalityFromAddress(address) {
  const haystack = String(address || '').toLowerCase();
  return CEBU_MUNICIPALITIES.find((name) => haystack.includes(name.toLowerCase())) || '';
}

export function ShopProfilePage({ embedded = false }) {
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
