import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Building2, LoaderCircle } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { Card, EmptyState, HeroCard, PageHeader, StatCard } from './components/BentoUI.jsx';
import { formatDate } from './formatters.js';

const ROLE_ORDER = [
  { role: 'CUSTOMER', label: 'Customers' },
  { role: 'STAFF', label: 'Staff' },
  { role: 'OWNER', label: 'Shop owners' },
  { role: 'PLATFORM_ADMIN', label: 'Platform admins' },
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

  return (
    <>
      <PageHeader
        eyebrow="Platform administration"
        title="Platform overview"
        description="Review shop approvals, account roles, and platform-wide activity."
      />
      {error && (
        <div role="alert" className="mb-5 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
          {error}
        </div>
      )}
      <div className="bento-grid">
        <HeroCard
          eyebrow="Active shops"
          value={loading && !counts ? '\u2014' : counts?.active ?? 0}
          description="Shop profiles currently active and visible in the public directory."
          action={<Link to="/admin/shops?status=ACTIVE" className="btn-ghost-on-dark min-h-10 px-4 text-sm">View active shops <ArrowRight size={15} /></Link>}
          className="bento-col-2 bento-row-2"
        />
        <StatCard
          label="Pending registrations"
          value={loading && !counts ? '\u2014' : counts?.pending ?? 0}
          caption="Shop registrations awaiting review."
          to="/admin/shops?status=PENDING"
          actionLabel="Review"
        />
        <StatCard
          label="Users"
          value={loading && !counts ? '\u2014' : counts?.users ?? 0}
          caption="Linked platform accounts across all roles."
          to="/admin/users"
          actionLabel="Open directory"
        />
        <Card className="bento-col-2" title="Accounts by role">
          <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {ROLE_ORDER.map(({ role, label }) => (
              <div key={role} className="rounded-xl bg-slate-50 p-3">
                <dt className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</dt>
                <dd className="mt-1 text-2xl font-semibold text-ink">{loading && !counts ? '\u2014' : roleCounts[role] ?? 0}</dd>
              </div>
            ))}
          </dl>
        </Card>
      </div>

      <Card
        className="mt-5"
        title="Pending shop approvals"
        action={<Link to="/admin/shops?status=PENDING" className="text-xs font-semibold text-brand hover:text-brand-800">View all</Link>}
      >
        {loading ? (
          <div role="status" className="flex min-h-32 items-center justify-center gap-3 text-sm text-slate-500">
            <LoaderCircle size={18} className="animate-spin text-brand" />Loading pending shops…
          </div>
        ) : !pendingShops.length ? (
          <EmptyState icon={Building2} title="No pending approvals">New shop registrations that need review will appear here.</EmptyState>
        ) : (
          <div className="divide-y divide-line/70">
            {pendingShops.map((shop) => (
              <div key={shop.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold text-ink">{shop.name}</p>
                  <p className="mt-0.5 truncate text-xs text-slate-500">
                    {[shop.ownerName || shop.owner?.name, shopLocation(shop)].filter(Boolean).join(' \u00b7 ') || 'Owner details unavailable'}
                  </p>
                  <p className="mt-1 text-xs text-slate-400">Registered {formatDate(shop.registrationDate)}</p>
                </div>
                <Link to={`/admin/shops/${shop.id}`} className="btn-secondary min-h-9 shrink-0 px-3 text-xs">Review</Link>
              </div>
            ))}
          </div>
        )}
      </Card>
    </>
  );
}
