import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Building2, Check, CircleAlert, Hourglass, LoaderCircle, Users } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { Card, CountUp, EmptyState, PageHeader } from '@shared/components/BentoUI.jsx';
import { formatDate } from '@shared/utils/formatters.js';

const ROLE_ORDER = [
  { role: 'CUSTOMER', label: 'Customers', color: '#2563EB' },
  { role: 'STAFF', label: 'Staff', color: '#22B8CF' },
  { role: 'OWNER', label: 'Shop owners', color: '#0A1F3C' },
  { role: 'PLATFORM_ADMIN', label: 'Platform admins', color: '#94A3B8' },
];

function shopLocation(shop) {
  return [shop?.address, shop?.municipality, shop?.province].filter(Boolean).join(', ');
}

export default function AdminDashboardPage() {
  const [counts, setCounts] = useState(null);
  const [pendingShops, setPendingShops] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    const load = async () => {
      try {
        const [activeShops, pending, users, ...rolePages] = await Promise.all([
          api.get('/api/admin/shops', { params: { status: 'ACTIVE', page: 0 } }),
          api.get('/api/admin/shops', { params: { status: 'PENDING', page: 0 } }),
          api.get('/api/admin/users', { params: { page: 0 } }),
          ...ROLE_ORDER.map(({ role }) => api.get('/api/admin/users', { params: { role, page: 0 } })),
        ]);
        if (!active) return;
        setCounts({
          active: Number(activeShops.data?.totalElements || 0),
          pending: Number(pending.data?.totalElements || 0),
          users: Number(users.data?.totalElements || 0),
          roles: ROLE_ORDER.reduce((acc, item, index) => ({
            ...acc,
            [item.role]: Number(rolePages[index]?.data?.totalElements || 0),
          }), {}),
        });
        const firstPending = (pending.data?.content || []).slice(0, 5);
        const details = await Promise.all(firstPending.map((shop) => (
          api.get(`/api/admin/shops/${encodeURIComponent(shop.id)}`)
            .then(({ data }) => data)
            .catch(() => shop)
        )));
        if (active) setPendingShops(details);
      } catch (reason) {
        if (active) setError(apiErrorMessage(reason, 'The platform overview could not be loaded.'));
      } finally {
        if (active) setLoading(false);
      }
    };
    void load();
    return () => { active = false; };
  }, []);

  const roleCounts = counts?.roles || {};
  const totalUsers = counts?.users || 0;
  const activeShare = counts && counts.active + counts.pending > 0
    ? Math.round((counts.active / (counts.active + counts.pending)) * 100)
    : 0;
  const number = (value) => (loading && !counts ? '\u2014' : value);

  return (
    <>
      <PageHeader
        eyebrow="Platform administration"
        title="Platform overview"
        description="Review shop approvals, account roles, and platform-wide activity."
        action={<span className="admin-status-pill"><span className="status-dot" aria-hidden="true" />All systems operational</span>}
      />
      {error && (
        <div role="alert" className="mb-5 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
          {error}
        </div>
      )}

      <div className="grid gap-4 lg:grid-cols-3">
        <section className="admin-hero-card relative overflow-hidden">
          <span aria-hidden="true" className="admin-hero-orb" />
          <p className="text-[11px] font-bold uppercase tracking-[0.16em] text-cyan-200">Active shops</p>
          <p className="mt-2 text-4xl font-extrabold tabular-nums text-white">
            {loading && !counts ? '\u2014' : <CountUp value={counts?.active ?? 0} fromZero />}
          </p>
          <span className="mt-3 inline-flex items-center gap-1.5 rounded-full bg-white/10 px-3 py-1 text-[11px] font-semibold text-cyan-100">
            {loading && !counts ? '\u2014' : `${activeShare}%`} of registered shops
          </span>
          <p className="mt-3 text-xs leading-5 text-white/65">Shop profiles currently active and visible in the public directory.</p>
          <Link to="/admin/shops?status=ACTIVE" className="admin-hero-button mt-5">
            View active shops<ArrowRight size={15} aria-hidden="true" />
          </Link>
        </section>

        <section className="admin-stat-card">
          <span className="admin-stat-icon is-amber"><Hourglass size={19} aria-hidden="true" /></span>
          <p className="mt-4 text-[11px] font-bold uppercase tracking-[0.14em] text-slate-500">Pending registrations</p>
          <p className="mt-1 text-4xl font-extrabold tabular-nums text-[#0A1F3C]">
            {loading && !counts ? '\u2014' : <CountUp value={counts?.pending ?? 0} fromZero />}
          </p>
          <p className="mt-2 text-xs leading-5 text-slate-500">Shop registrations awaiting review.</p>
          <Link to="/admin/shops?status=PENDING" className="admin-card-link mt-4">Review<ArrowRight size={14} aria-hidden="true" /></Link>
        </section>

        <section className="admin-stat-card">
          <span className="admin-stat-icon is-cyan"><Users size={19} aria-hidden="true" /></span>
          <p className="mt-4 text-[11px] font-bold uppercase tracking-[0.14em] text-slate-500">Users</p>
          <p className="mt-1 text-4xl font-extrabold tabular-nums text-[#0A1F3C]">
            {loading && !counts ? '\u2014' : <CountUp value={counts?.users ?? 0} fromZero />}
          </p>
          <p className="mt-2 text-xs leading-5 text-slate-500">Linked platform accounts across all roles.</p>
          <Link to="/admin/users" className="admin-card-link mt-4">Open directory<ArrowRight size={14} aria-hidden="true" /></Link>
        </section>
      </div>

      <div className="mt-5 grid gap-4 lg:grid-cols-[minmax(0,1.5fr)_minmax(0,1fr)]">
        <Card
          title="Accounts by role"
          action={<span className="admin-count-pill">{number(totalUsers)} total</span>}
        >
          <div className="role-segment-bar" role="img" aria-label="Share of accounts by role">
            {ROLE_ORDER.map(({ role, color }) => (
              <span
                key={role}
                className="role-segment"
                style={{ background: color, width: `${totalUsers ? (roleCounts[role] || 0) / totalUsers * 100 : 0}%` }}
              />
            ))}
          </div>
          <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
            {ROLE_ORDER.map(({ role, label, color }) => (
              <div key={role} className="role-mini-card">
                <dt className="flex items-center gap-1.5 text-[10.5px] font-bold uppercase tracking-[0.08em] text-slate-500">
                  <span className="role-legend-dot" style={{ background: color }} aria-hidden="true" />
                  {label}
                </dt>
                <dd className="mt-1.5 text-xl font-extrabold tabular-nums text-[#0A1F3C]">{number(roleCounts[role] ?? 0)}</dd>
              </div>
            ))}
          </dl>
        </Card>

        <Card title="Oversight checklist">
          <ul className="divide-y divide-[#EEF3F9]">
            <li className="flex items-center gap-3 py-3">
              <span className="admin-check-dot is-done"><Check size={13} aria-hidden="true" /></span>
              <span className="flex-1 text-sm font-semibold text-[#0A1F3C]">Active shop profiles</span>
              <span className="admin-count-pill">{number(counts?.active ?? 0)}</span>
            </li>
            <li className="flex items-center gap-3 py-3">
              <span className={`admin-check-dot ${counts?.pending ? 'is-warn' : 'is-done'}`}>
                {counts?.pending ? <CircleAlert size={13} aria-hidden="true" /> : <Check size={13} aria-hidden="true" />}
              </span>
              <span className="flex-1 text-sm font-semibold text-[#0A1F3C]">Approvals waiting</span>
              <span className="admin-count-pill">{number(counts?.pending ?? 0)}</span>
            </li>
            <li className="flex items-center gap-3 py-3">
              <span className="admin-check-dot is-done"><Check size={13} aria-hidden="true" /></span>
              <span className="flex-1 text-sm font-semibold text-[#0A1F3C]">Linked accounts</span>
              <span className="admin-count-pill">{number(totalUsers)}</span>
            </li>
          </ul>
        </Card>
      </div>

      <Card
        className="mt-5"
        title="Pending shop approvals"
        action={<Link to="/admin/shops?status=PENDING" className="text-xs font-bold text-cyan-800 hover:text-cyan-900">View all<ArrowRight size={13} className="ml-1 inline" aria-hidden="true" /></Link>}
      >
        {loading ? (
          <div role="status" className="flex min-h-32 items-center justify-center gap-3 text-sm text-slate-500">
            <LoaderCircle size={18} className="animate-spin text-cyan-600" />Loading pending shops…
          </div>
        ) : !pendingShops.length ? (
          <EmptyState icon={Building2} title="No pending approvals">New shop registrations that need review will appear here.</EmptyState>
        ) : (
          <div className="divide-y divide-[#EEF3F9]">
            {pendingShops.map((shop) => (
              <div key={shop.id} className="flex flex-wrap items-center justify-between gap-3 py-3.5 transition-colors hover:bg-[#F8FBFE]">
                <div className="min-w-0">
                  <p className="truncate text-sm font-bold text-[#0A1F3C]">{shop.name}</p>
                  <p className="mt-0.5 truncate text-xs text-slate-500">
                    {[shop.ownerName || shop.owner?.name, shopLocation(shop)].filter(Boolean).join(' · ') || 'Owner details unavailable'}
                  </p>
                  <p className="mt-1 text-xs text-slate-400">Registered {formatDate(shop.registrationDate)}</p>
                </div>
                <Link to={`/admin/shops/${shop.id}`} className="admin-review-button">Review</Link>
              </div>
            ))}
          </div>
        )}
      </Card>
    </>
  );
}
