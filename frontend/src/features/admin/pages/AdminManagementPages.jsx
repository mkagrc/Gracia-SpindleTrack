import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import {
  AlertTriangle, ArrowLeft, ArrowRight, BadgeCheck, Check, ChevronLeft, ChevronRight,
  Clock3, Copy, Download, FileCheck2, FileText, Mail, MapPin, Package, Phone,
  Search, ShieldCheck, Store, UserRound, Users, UserX,
} from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { listAccountRequests } from '@shared/services/accountRequests.js';
import { Card, CountUp, EmptyState, PageHeader as PageHeading } from '@shared/components/BentoUI.jsx';
import ClickableOrderRow from '@shared/components/ClickableOrderRow.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import { formatAdminOrderCount } from '@features/admin/utils/adminOrderCounts.js';
import { ROLE_BADGE_CLASS } from '@features/admin/utils/adminUserRoles.js';
import AdminUserDetail from '@features/admin/pages/AdminUserDetail.jsx';
import {
  dateLabel, documentTypeLabel, ErrorBanner, humanRole, initialsOf, lastSeenLabel,
  LoadingState, openPrivateDocument, prettyStatus, ReviewHistory, StatusPill,
} from '@shared/components/AppPrimitives.jsx';

function orderCountLabel(value) { return formatAdminOrderCount(value); }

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

export function AdminShopsPage() {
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

export function AdminShopDetailPage() {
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

export function AdminUsersPage() {
  const [role, setRole] = useState(''); const [page, setPage] = useState(0); const [data, setData] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0); const [overview, setOverview] = useState(null);
  const [pendingUserIds, setPendingUserIds] = useState(() => new Set());
  const [selectedUserId, setSelectedUserId] = useState(null);
  useEffect(() => {
    let active = true;
    api.get('/api/admin/users', { params: { page: 0 } })
      .then(async ({ data: first }) => {
        const firstRows = first?.content || [];
        const size = first?.size || 20;
        const total = first?.totalElements || firstRows.length;
        const pagesCount = Math.min(25, Math.max(1, Math.ceil(total / size)));
        const rest = pagesCount > 1
          ? await Promise.all(Array.from({ length: pagesCount - 1 }, (_, index) => (
            api.get('/api/admin/users', { params: { page: index + 1 } })
              .then(({ data: result }) => result?.content || [])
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
      .then(({ data: result }) => { if (active) setData(result); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [role, page, reload]);
  useEffect(() => {
    let active = true;
    listAccountRequests()
      .then((requests) => {
        if (active) setPendingUserIds(new Set(requests.map((request) => request.userId).filter(Boolean)));
      })
      .catch(() => { if (active) setPendingUserIds(new Set()); });
    return () => { active = false; };
  }, [reload]);
  if (selectedUserId) return <AdminUserDetail userId={selectedUserId} onBack={() => setSelectedUserId(null)} />;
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
                      <ClickableOrderRow
                        as="tr"
                        key={user.id || `${user.role}-${user.name || 'user'}-${index}`}
                        onOpen={() => setSelectedUserId(user.id)}
                        aria-label={`Open details for ${user.name || 'this account'}`}
                        className="admin-row cursor-pointer transition-colors hover:bg-[#F8FBFE]"
                        style={{ '--row-delay': `${Math.min(index, 10) * 35}ms` }}
                      >
                        <td className="px-5 py-4">
                          <div className="flex items-center gap-3">
                            <span className="admin-shop-avatar" aria-hidden="true">{initialsOf(user.name)}</span>
                            <span className="min-w-0">
                              <span className="block max-w-[190px] truncate font-semibold text-ink">{user.name || '—'}</span>
                              {pendingUserIds.has(user.id) && (
                                <Link to="/admin/account-requests" className="badge badge-warning mt-1">
                                  <UserX size={12} aria-hidden="true" />Deletion requested
                                </Link>
                              )}
                            </span>
                          </div>
                        </td>
                        <td className="px-4 py-4">
                          {user.email ? <span className="block max-w-[220px] truncate text-slate-500" title={user.email}>{user.email}</span> : <span className="admin-mail-label">{user.role === 'CUSTOMER' ? 'Not displayed' : '—'}</span>}
                        </td>
                        <td className="px-4 py-4"><span className={`role-badge ${ROLE_BADGE_CLASS[user.role] || 'role-customer'}`}>{humanRole(user.role)}</span></td>
                        <td className="px-4 py-4"><span className={`admin-presence ${user.online ? 'is-online' : 'is-offline'}`}><span className="admin-presence-dot" aria-hidden="true" />{user.online ? 'Online' : 'Offline'}</span></td>
                        <td className="min-w-[150px] whitespace-nowrap px-5 py-4 text-xs text-slate-500">{lastSeenLabel(user.lastSeen)}</td>
                      </ClickableOrderRow>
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
