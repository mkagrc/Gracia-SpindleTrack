import { useCallback, useEffect, useMemo, useState } from 'react';
import { AlertTriangle, BarChart3, ClipboardList, RefreshCw } from 'lucide-react';
import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import OrderQuantityBadge from './components/OrderQuantityBadge.jsx';
import { normalizeReadyOrderLists } from './orderPageData.js';
import { formatDateTime, formatPeso } from './formatters.js';

function PageHeader({ title, detail, reload, busy, staff = false }) {
  return <div className="mb-7 flex flex-wrap items-end justify-between gap-3"><div><p className="page-eyebrow">{staff ? 'Staff workspace' : 'Owner workspace'}</p><h1 className="page-title mt-2">{title}</h1><p className="page-desc mt-2">{detail}</p></div><button type="button" onClick={reload} disabled={busy} className="btn-secondary btn-sm"><RefreshCw size={16} className={busy ? 'animate-spin' : ''} />Refresh</button></div>;
}
function LoadError({ message, retry }) { return <div role="alert" className="alert alert-error"><div className="flex items-start gap-2"><AlertTriangle size={18} className="mt-0.5 shrink-0" />{message}</div><button type="button" onClick={retry} className="font-semibold underline">Try again</button></div>; }
function MetricCard({ label, value, description }) { return <article className="rounded-2xl border border-slate-200/80 border-t-2 border-t-gold/70 bg-white p-5 shadow-soft"><p className="text-sm text-slate-500">{label}</p><p className="mt-2 text-2xl font-bold tabular-nums text-brand-950">{value}</p><p className="mt-1 text-xs text-slate-400">{description}</p></article>; }
function MetricSkeleton({ count = 2, asStatus = true }) {
  return <div role={asStatus ? 'status' : undefined} className="grid gap-3 sm:grid-cols-2">
    {asStatus && <span className="sr-only">Loading shop metrics…</span>}
    {Array.from({ length: count }, (_, index) => <div key={index} className="rounded-2xl border border-slate-100 bg-white p-5 shadow-soft">
      <div className="skeleton h-4 w-28" /><div className="skeleton mt-3 h-7 w-32" /><div className="skeleton mt-2 h-3 w-24" />
    </div>)}
  </div>;
}
function PickupSkeleton() {
  return <div role="status" className="overflow-hidden rounded-2xl border border-slate-100 bg-white">
    <span className="sr-only">Loading pickup queue…</span>
    <div className="hidden sm:block">
      {Array.from({ length: 5 }, (_, index) => <div key={index} className="flex flex-wrap items-center gap-4 border-b border-slate-100 px-4 py-4 last:border-b-0">
        <div className="skeleton h-4 w-24" /><div className="skeleton h-4 w-32" /><div className="skeleton h-4 w-20" /><div className="skeleton h-6 w-16 rounded-full" /><div className="skeleton ml-auto h-4 w-20" />
      </div>)}
    </div>
    <div className="space-y-3 p-3 sm:hidden">
      {Array.from({ length: 3 }, (_, index) => <div key={index} className="rounded-2xl border border-slate-100 p-4">
        <div className="flex justify-between gap-3"><div className="space-y-2"><div className="skeleton h-4 w-24" /><div className="skeleton h-3 w-32" /></div><div className="skeleton h-6 w-16 rounded-full" /></div>
        <div className="mt-3 grid grid-cols-2 gap-3"><div className="skeleton h-8 w-full" /><div className="skeleton h-8 w-full" /></div>
      </div>)}
    </div>
  </div>;
}
function ReportsSkeleton() {
  return <div role="status" className="space-y-5">
    <span className="sr-only">Loading reports…</span>
    <MetricSkeleton asStatus={false} />
    <div className="grid gap-5 xl:grid-cols-2">
      {Array.from({ length: 2 }, (_, index) => <div key={index} className="panel p-5">
        <div className="skeleton h-5 w-40" /><div className="skeleton mt-4 h-72 w-full" />
      </div>)}
    </div>
  </div>;
}
const money = formatPeso;
const date = formatDateTime;
const orderCountText = (value, suffix = '') => { const count = Number(value || 0); return `${count} order${count === 1 ? '' : 's'}${suffix}`; };

export function OwnerDashboardMetrics() {
  const { session } = useAuth();
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const load = useCallback(async () => { setBusy(true); setError(''); try { const response = await api.get('/api/shops/mine/reports'); setData(response.data); } catch (reason) { setError(apiErrorMessage(reason, 'Dashboard metrics could not be loaded.')); } finally { setBusy(false); } }, []);
  useEffect(() => { if (session?.shop?.status === 'ACTIVE') void load(); }, [load, session?.shop?.status]);
  if (session?.shop?.status !== 'ACTIVE') return null;
  return <section aria-label="Shop dashboard metrics" className="mt-6"><div className="mb-3 flex items-center justify-between"><h2 className="font-semibold text-ink">Recent performance</h2><button type="button" disabled={busy} onClick={load} className="btn-secondary btn-sm"><RefreshCw size={15} className={busy ? 'animate-spin' : ''} />Refresh</button></div>{error ? <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-800">{error}</p> : !data ? <MetricSkeleton /> : <div className="grid gap-3 sm:grid-cols-2"><MetricCard label="Income today" value={money(data.today?.income)} description={orderCountText(data.today?.orderCount, ' today')} /><MetricCard label="Income this month" value={money(data.thisMonth?.income)} description={orderCountText(data.thisMonth?.orderCount, ' this month')} /></div>}</section>;
}

const MANILA = 'Asia/Manila';
const localDate = (value = new Date()) => new Intl.DateTimeFormat('en-CA', { timeZone: MANILA }).format(value);
const addDays = (value, amount) => { const date = new Date(`${value}T12:00:00+08:00`); date.setDate(date.getDate() + amount); return localDate(date); };
const isoMonth = (year, month) => `${year}-${String(month).padStart(2, '0')}`;
const pesoTooltip = (value) => `₱${Number(value || 0).toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

function IncomeTooltip({ active, payload, label }) {
  if (!active || !payload?.length) return null;
  return <div className="rounded-lg border border-slate-200 bg-white px-3 py-2 shadow-lg"><p className="text-xs font-semibold text-slate-700">{label}</p><p className="mt-1 text-xs font-medium text-emerald-700">Paid Income: {pesoTooltip(payload[0]?.value)}</p></div>;
}

function rangeRows(rows, from, to) {
  const source = Array.isArray(rows) ? rows : [];
  const byDate = new Map(source.map((row) => [String(row.date || row.day || row.period), row]));
  const output = [];
  for (let cursor = from; cursor <= to; cursor = addDays(cursor, 1)) {
    const row = byDate.get(cursor) || {};
    output.push({ date: cursor, income: Number(row.income ?? row.sales ?? row.amount ?? 0), orderCount: Number(row.orderCount ?? row.orders ?? 0) });
  }
  return output;
}

export function OwnerReportsPage() {
  const today = localDate();
  const [preset, setPreset] = useState('30');
  const [from, setFrom] = useState(addDays(today, -29)); const [to, setTo] = useState(today);
  const [year, setYear] = useState(Number(today.slice(0, 4)));
  const [data, setData] = useState(null); const [busy, setBusy] = useState(true); const [error, setError] = useState('');
  const load = useCallback(async () => { setBusy(true); setError(''); try { const response = await api.get('/api/shops/mine/reports', { params: { from, to, year, timezone: MANILA } }); setData(response.data || {}); } catch (reason) { setError(apiErrorMessage(reason, 'Reports could not be loaded.')); } finally { setBusy(false); } }, [from, to, year]);
  useEffect(() => { void load(); }, [load]);
  const daily = useMemo(() => rangeRows(data?.daily || data?.dailySales || data?.days, from, to), [data, from, to]);
  const monthly = useMemo(() => { const source = data?.monthly || data?.monthlySales || data?.months || []; const byMonth = new Map(source.map((row) => [String(row.month || row.period), row])); return Array.from({ length: 12 }, (_, index) => { const month = isoMonth(year, index + 1); const row = byMonth.get(month) || {}; return { month, income: Number(row.income ?? row.sales ?? row.amount ?? 0), orderCount: Number(row.orderCount ?? row.orders ?? 0) }; }); }, [data, year]);
  const applyPreset = (value) => { setPreset(value); const end = localDate(); const start = value === 'today' ? end : value === 'month' ? `${end.slice(0, 7)}-01` : addDays(end, -(Number(value) - 1)); setFrom(start); setTo(end); };
  const hasChartData = daily.some((row) => row.income) || monthly.some((row) => row.income);
  return <section><PageHeader title="Shop reports" detail="Paid income uses recorded PAID payments grouped by payment date in Asia/Manila. Order counts use orders created in your shop." reload={load} busy={busy} />
    <div className="mb-5 rounded-2xl border border-slate-100 bg-white p-4 shadow-sm"><div className="tab-group flex-wrap">{[['today', 'Today'], ['7', 'Last 7 days'], ['month', 'This month'], ['30', 'Last 30 days']].map(([value, label]) => <button key={value} type="button" onClick={() => applyPreset(value)} className={`tab-pill ${preset === value ? 'is-active' : ''}`}>{label}</button>)}</div><div className="mt-4 grid gap-3 sm:grid-cols-3"><label className="field-label text-xs">From<input type="date" value={from} onChange={(e) => { setPreset('custom'); setFrom(e.target.value); }} className="field-input mt-1 min-h-10" /></label><label className="field-label text-xs">To<input type="date" value={to} onChange={(e) => { setPreset('custom'); setTo(e.target.value); }} className="field-input mt-1 min-h-10" /></label><label className="field-label text-xs">Monthly view year<input type="number" min="2020" max="2100" value={year} onChange={(e) => setYear(Number(e.target.value))} className="field-input mt-1 min-h-10" /></label></div></div>
    {error && <LoadError message={error} retry={load} />}{busy && !data ? <ReportsSkeleton /> : data && <>{!hasChartData && <div className="empty-state mb-5"><p className="text-sm text-slate-500">No paid income was recorded in the selected periods.</p></div>}<div className="grid gap-4 sm:grid-cols-2"><MetricCard label={`Today · ${data.today?.date || today}`} value={money(data.today?.income)} description={orderCountText(data.today?.orderCount, ' created today')} /><MetricCard label={`This month · ${data.thisMonth?.month || today.slice(0, 7)}`} value={money(data.thisMonth?.income)} description={orderCountText(data.thisMonth?.orderCount, ' created this month')} /></div><div className="mt-6 grid gap-5 xl:grid-cols-2"><section className="panel p-5"><h2 className="card-title">Daily Paid Income</h2><div className="mt-4 h-72"><ResponsiveContainer width="100%" height="100%"><LineChart data={daily}><CartesianGrid strokeDasharray="3 3" stroke="var(--border)" /><XAxis dataKey="date" tick={{ fontSize: 10 }} /><YAxis tickFormatter={(value) => `₱${value}`} tick={{ fontSize: 10 }} /><Tooltip content={<IncomeTooltip />} /><Legend /><Line type="linear" dataKey="income" stroke="var(--brand)" strokeWidth={2} dot={false} name="Paid Income" /></LineChart></ResponsiveContainer></div></section><section className="panel p-5"><h2 className="card-title">Monthly Paid Income · {year}</h2><div className="mt-4 h-72"><ResponsiveContainer width="100%" height="100%"><BarChart data={monthly}><CartesianGrid strokeDasharray="3 3" stroke="var(--border)" /><XAxis dataKey="month" tick={{ fontSize: 10 }} /><YAxis tickFormatter={(value) => `₱${value}`} tick={{ fontSize: 10 }} /><Tooltip content={<IncomeTooltip />} /><Legend /><Bar dataKey="income" fill="var(--brand)" name="Paid Income" radius={[4, 4, 0, 0]} /></BarChart></ResponsiveContainer></div></section></div><div className="panel mt-6 p-5"><div className="flex items-center gap-2"><BarChart3 size={18} className="text-brand" /><h2 className="card-title">Busiest days · last 30 days</h2></div>{data.busiestDays?.length ? <div className="mt-4 divide-y divide-slate-100">{data.busiestDays.map((row) => <div key={row.date} className="flex items-center justify-between gap-3 py-3 text-sm"><span className="font-medium text-slate-700">{new Intl.DateTimeFormat('en-PH', { dateStyle: 'medium', timeZone: MANILA }).format(new Date(`${row.date}T12:00:00+08:00`))}</span><span className="text-slate-500">{row.orderCount} orders</span></div>)}</div> : <p className="mt-4 text-sm text-slate-500">No orders in the last 30 days.</p>}</div></>}</section>;
}

export function OwnerUnclaimedPage({ staff = false, embedded = false }) {
  const [tab, setTab] = useState('unclaimed');
  const [data, setData] = useState(null);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const load = useCallback(async () => {
    setBusy(true); setError('');
    try {
      const response = await api.get('/api/shops/mine/ready-orders');
      setData(normalizeReadyOrderLists(response.data));
    } catch (reason) {
      setError(apiErrorMessage(reason, 'Orders could not be loaded.'));
    } finally { setBusy(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);

  const unclaimed = Array.isArray(data?.unclaimed) ? data.unclaimed : [];
  const claimed   = Array.isArray(data?.claimed) ? data.claimed : [];

  return (
    <section>
      {!embedded && <PageHeader
        title="Pickup Queue"
        detail="Pickup Queue lists finished orders awaiting customer pickup. Claimed shows completed pickups."
        reload={load} busy={busy} staff={staff}
      />}
      {embedded && <div className="mb-5 flex flex-wrap items-center justify-between gap-3"><p className="text-sm text-slate-500">Pickup Queue lists finished orders awaiting customer pickup.</p><button type="button" onClick={load} disabled={busy} className="btn-secondary btn-sm"><RefreshCw size={16} className={busy ? 'animate-spin' : ''} />Refresh</button></div>}
      {error && <LoadError message={error} retry={load} />}

      <div className="tab-group mb-5">
        {[['unclaimed', `Pickup Queue (${unclaimed.length})`], ['claimed', `Claimed (${claimed.length})`]].map(([value, label]) => (
          <button key={value} type="button" onClick={() => setTab(value)}
            className={`tab-pill ${tab === value ? 'is-active' : ''}`}
          >{label}</button>
        ))}
      </div>

      {busy && !data && !error && <PickupSkeleton />}

      {!error && data && tab === 'unclaimed' && (unclaimed.length === 0
        ? <div className="empty-state"><span className="empty-state-icon"><ClipboardList size={24} /></span><h2 className="card-title mt-3">No orders awaiting pickup</h2><p className="mt-1 text-sm text-slate-500">All finished orders have been picked up.</p></div>
        : <div className="rounded-2xl border border-slate-100 bg-white"><div className="table-scroll hidden sm:block"><table className="data-table min-w-[760px]"><thead className="bg-slate-50"><tr><th className="px-4 py-3">Order</th><th className="px-4 py-3">Customer</th><th className="px-4 py-3">Quantity</th><th className="px-4 py-3">Payment</th><th className="px-4 py-3">Ready since</th><th className="px-4 py-3">Overdue</th><th className="num px-4 py-3">Total</th></tr></thead>
          <tbody className="divide-y divide-slate-100">{unclaimed.map((row) => (
            <tr key={row.id} className={row.overdue ? 'bg-red-50/50' : ''}>
              <td className="whitespace-nowrap px-4 py-3 font-semibold text-ink">{row.orderCode || row.id}</td>
              <td className="px-4 py-3">{row.customerName}</td>
              <td className="px-4 py-3 text-slate-600"><OrderQuantityBadge order={row} /></td>
              <td className="px-4 py-3"><span className={`badge ${row.paymentStatus === 'PAID' ? 'badge-success' : row.paymentStatus === 'PENDING' ? 'badge-warning' : 'badge-danger'}`}>{row.paymentStatus === 'PAID' ? 'Paid' : row.paymentStatus === 'PENDING' ? 'Pending' : 'Unpaid'}</span></td>
              <td className="px-4 py-3 text-slate-600">{date(row.readyAt)}</td>
              <td className="px-4 py-3">{row.overdue && <span className="badge badge-danger"><AlertTriangle size={11} />Overdue 3+ days</span>}</td>
              <td className="num px-4 py-3 text-slate-600">{money(row.totalPrice)}</td>
            </tr>
          ))}</tbody></table></div><div className="space-y-3 p-3 sm:hidden">{unclaimed.map((row) => <article key={row.id} className={`rounded-2xl border border-slate-100 p-4 ${row.overdue ? 'bg-red-50/50' : 'bg-white'}`}><div className="flex items-start justify-between gap-3"><div><p className="whitespace-nowrap font-semibold text-ink">{row.orderCode || row.id}</p><p className="mt-1 text-sm text-slate-600">{row.customerName}</p></div><span className={`badge ${row.paymentStatus === 'PAID' ? 'badge-success' : row.paymentStatus === 'PENDING' ? 'badge-warning' : 'badge-danger'}`}>{row.paymentStatus === 'PAID' ? 'Paid' : row.paymentStatus === 'PENDING' ? 'Pending' : 'Unpaid'}</span></div><dl className="mt-3 grid grid-cols-2 gap-3 text-xs"><div><dt className="text-slate-400">Quantity</dt><dd className="mt-1 text-slate-700"><OrderQuantityBadge order={row} /></dd></div><div><dt className="text-slate-400">Total</dt><dd className="mt-1 text-slate-700">{money(row.totalPrice)}</dd></div><div><dt className="text-slate-400">Ready since</dt><dd className="mt-1 text-slate-700">{date(row.readyAt)}</dd></div><div><dt className="text-slate-400">Pickup status</dt><dd className="mt-1 text-slate-700">{row.overdue ? 'Overdue 3+ days' : 'On time'}</dd></div></dl></article>)}</div></div>
      )}

      {!error && data && tab === 'claimed' && (claimed.length === 0
        ? <div className="empty-state"><span className="empty-state-icon"><ClipboardList size={24} /></span><h2 className="card-title mt-3">No claimed orders</h2><p className="mt-1 text-sm text-slate-500">Orders will appear here once they reach the Claimed stage.</p></div>
        : <div className="rounded-2xl border border-slate-100 bg-white"><div className="table-scroll hidden sm:block"><table className="data-table min-w-[700px]"><thead className="bg-slate-50"><tr><th className="px-4 py-3">Order</th><th className="px-4 py-3">Customer</th><th className="px-4 py-3">Quantity</th><th className="px-4 py-3">Payment</th><th className="px-4 py-3">Claimed at</th><th className="num px-4 py-3">Total</th></tr></thead>
          <tbody className="divide-y divide-slate-100">{claimed.map((row) => (
            <tr key={row.id}>
              <td className="whitespace-nowrap px-4 py-3 font-semibold text-ink">{row.orderCode || row.id}</td>
              <td className="px-4 py-3">{row.customerName}</td>
              <td className="px-4 py-3 text-slate-600"><OrderQuantityBadge order={row} /></td>
              <td className="px-4 py-3"><span className={`badge ${row.paymentStatus === 'PAID' ? 'badge-success' : 'badge-danger'}`}>{row.paymentStatus === 'PAID' ? 'Paid' : 'Unpaid'}</span></td>
              <td className="px-4 py-3 text-slate-600">{date(row.claimedAt)}</td>
              <td className="num px-4 py-3 text-slate-600">{money(row.totalPrice)}</td>
            </tr>
          ))}</tbody></table></div><div className="space-y-3 p-3 sm:hidden">{claimed.map((row) => <article key={row.id} className="rounded-2xl border border-slate-100 bg-white p-4"><div className="flex items-start justify-between gap-3"><div><p className="whitespace-nowrap font-semibold text-ink">{row.orderCode || row.id}</p><p className="mt-1 text-sm text-slate-600">{row.customerName}</p></div><span className={`badge ${row.paymentStatus === 'PAID' ? 'badge-success' : 'badge-danger'}`}>{row.paymentStatus === 'PAID' ? 'Paid' : 'Unpaid'}</span></div><dl className="mt-3 grid grid-cols-2 gap-3 text-xs"><div><dt className="text-slate-400">Quantity</dt><dd className="mt-1 text-slate-700"><OrderQuantityBadge order={row} /></dd></div><div><dt className="text-slate-400">Total</dt><dd className="mt-1 text-slate-700">{money(row.totalPrice)}</dd></div><div><dt className="text-slate-400">Claimed at</dt><dd className="mt-1 text-slate-700">{date(row.claimedAt)}</dd></div></dl></article>)}</div></div>
      )}
    </section>
  );
}
