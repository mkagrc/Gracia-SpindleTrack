import { useCallback, useEffect, useMemo, useState } from 'react';
import { AlertTriangle, BarChart3, ClipboardList, LoaderCircle, RefreshCw } from 'lucide-react';
import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import OrderQuantityBadge from './components/OrderQuantityBadge.jsx';
import { normalizeReadyOrderLists } from './orderPageData.js';
import { Card, EmptyState, PageHeader, PillTabs, StatCard, StatusChip } from './components/BentoUI.jsx';

function RefreshButton({ onClick, busy }) {
  return <button type="button" onClick={onClick} disabled={busy} className="btn-secondary min-h-10 px-3 text-sm"><RefreshCw size={16} className={busy ? 'animate-spin' : ''} />Refresh</button>;
}
function LoadError({ message, retry }) { return <div role="alert" className="rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"><div className="flex items-start gap-2"><AlertTriangle size={18} />{message}</div><button type="button" onClick={retry} className="mt-3 font-semibold underline">Try again</button></div>; }
function MetricCard({ label, value, description }) { return <article className="rounded-2xl border border-slate-100 bg-white p-5 shadow-sm"><p className="text-sm text-slate-500">{label}</p><p className="mt-2 text-2xl font-semibold text-slate-900">{value}</p><p className="mt-1 text-xs text-slate-400">{description}</p></article>; }
const money = (value) => new Intl.NumberFormat(undefined, { style: 'currency', currency: 'PHP' }).format(Number(value || 0));
const date = (value) => value ? new Date(value).toLocaleString() : '—';
const orderCountText = (value, suffix = '') => { const count = Number(value || 0); return `${count} order${count === 1 ? '' : 's'}${suffix}`; };

export function OwnerDashboardMetrics() {
  const { session } = useAuth();
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const load = useCallback(async () => { setBusy(true); setError(''); try { const response = await api.get('/api/shops/mine/reports'); setData(response.data); } catch (reason) { setError(apiErrorMessage(reason, 'Dashboard metrics could not be loaded.')); } finally { setBusy(false); } }, []);
  useEffect(() => { if (session?.shop?.status === 'ACTIVE') void load(); }, [load, session?.shop?.status]);
  if (session?.shop?.status !== 'ACTIVE') return null;
  return <section aria-label="Shop dashboard metrics" className="mt-6"><div className="mb-3 flex items-center justify-between"><h2 className="font-semibold text-slate-900">Recent performance</h2><button type="button" disabled={busy} onClick={load} className="text-sm font-semibold text-brand-700 disabled:opacity-50">Refresh</button></div>{error ? <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-800">{error}</p> : !data ? <p role="status" className="py-5 text-sm text-slate-500">Loading shop metrics…</p> : <div className="grid gap-3 sm:grid-cols-2"><MetricCard label="Income today" value={money(data.today?.income)} description={orderCountText(data.today?.orderCount, ' today')} /><MetricCard label="Income this month" value={money(data.thisMonth?.income)} description={orderCountText(data.thisMonth?.orderCount, ' this month')} /></div>}</section>;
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
  const hasDailyIncome = daily.some((row) => row.income);
  const hasMonthlyIncome = monthly.some((row) => row.income);
  return <section>
    <PageHeader eyebrow="Owner workspace" title="Shop reports" description="Income is based on recorded PAID payments; order totals count orders created in each period." action={<RefreshButton onClick={load} busy={busy} />} />
    <Card className="mb-5">
      <div className="flex flex-wrap gap-2">{[['today', 'Today'], ['7', 'Last 7 days'], ['month', 'This month'], ['30', 'Last 30 days']].map(([value, label]) => <button key={value} type="button" onClick={() => applyPreset(value)} className={`min-h-9 rounded-full px-3 text-xs font-semibold transition ${preset === value ? 'bg-brand text-white' : 'border border-line text-slate-600 hover:bg-slate-50'}`}>{label}</button>)}</div>
      <div className="mt-4 grid gap-3 sm:grid-cols-3"><label className="text-xs font-semibold text-slate-600">From<input type="date" value={from} onChange={(e) => { setPreset('custom'); setFrom(e.target.value); }} className="field-input mt-1" /></label><label className="text-xs font-semibold text-slate-600">To<input type="date" value={to} onChange={(e) => { setPreset('custom'); setTo(e.target.value); }} className="field-input mt-1" /></label><label className="text-xs font-semibold text-slate-600">Monthly view year<input type="number" min="2020" max="2100" value={year} onChange={(e) => setYear(Number(e.target.value))} className="field-input mt-1" /></label></div>
    </Card>
    {error && <LoadError message={error} retry={load} />}
    {busy && !data ? <div role="status" className="flex items-center gap-2 py-12 text-slate-500"><LoaderCircle className="animate-spin" />Loading reports…</div> : data && <>
      <div className="grid gap-4 sm:grid-cols-2"><StatCard label={`Today · ${data.today?.date || today}`} value={money(data.today?.income)} caption={orderCountText(data.today?.orderCount, ' created today')} /><StatCard label={`This month · ${data.thisMonth?.month || today.slice(0, 7)}`} value={money(data.thisMonth?.income)} caption={orderCountText(data.thisMonth?.orderCount, ' created this month')} /></div>
      <div className="mt-5 grid gap-5 xl:grid-cols-2">
        <Card title="Daily Paid Income">
          {hasDailyIncome ? <div className="mt-4 h-72"><ResponsiveContainer width="100%" height="100%"><LineChart data={daily}><CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" /><XAxis dataKey="date" tick={{ fontSize: 10 }} /><YAxis tickFormatter={(value) => `₱${value}`} tick={{ fontSize: 10 }} /><Tooltip content={<IncomeTooltip />} /><Legend /><Line type="linear" dataKey="income" stroke="#1E3A8A" strokeWidth={2} dot={false} name="Paid Income" /></LineChart></ResponsiveContainer></div> : <EmptyState title="No paid income for this period">Payments recorded in this date range will appear on the daily chart.</EmptyState>}
        </Card>
        <Card title={`Monthly Paid Income · ${year}`}>
          {hasMonthlyIncome ? <div className="mt-4 h-72"><ResponsiveContainer width="100%" height="100%"><BarChart data={monthly}><CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" /><XAxis dataKey="month" tick={{ fontSize: 10 }} /><YAxis tickFormatter={(value) => `₱${value}`} tick={{ fontSize: 10 }} /><Tooltip content={<IncomeTooltip />} /><Legend /><Bar dataKey="income" fill="#CA8A04" name="Paid Income" radius={[4, 4, 0, 0]} /></BarChart></ResponsiveContainer></div> : <EmptyState title={`No paid income in ${year}`}>Paid income recorded this year will appear on the monthly chart.</EmptyState>}
        </Card>
      </div>
      <Card title="Busiest days · last 30 days" className="mt-5" action={<span className="inline-flex items-center gap-1.5 text-xs font-semibold text-brand"><BarChart3 size={14} />Orders created</span>}>
        {data.busiestDays?.length ? <div className="mt-2 divide-y divide-line/70">{data.busiestDays.map((row) => <div key={row.date} className="flex items-center justify-between gap-3 py-3 text-sm"><span className="font-medium text-slate-700">{new Intl.DateTimeFormat('en-PH', { dateStyle: 'medium', timeZone: MANILA }).format(new Date(`${row.date}T12:00:00+08:00`))}</span><span className="text-slate-500">{row.orderCount} orders</span></div>)}</div> : <p className="mt-4 text-sm text-slate-500">No orders in the last 30 days.</p>}
      </Card>
    </>}
  </section>;
}

export function OwnerUnclaimedPage({ staff = false }) {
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
      <PageHeader
        eyebrow={staff ? 'Staff workspace' : 'Owner workspace'}
        title="Pickup Queue"
        description="Finished orders awaiting customer pickup."
        action={<RefreshButton onClick={load} busy={busy} />}
      />
      {error && <LoadError message={error} retry={load} />}

      <div className="mb-5">
        <PillTabs
          ariaLabel="Pickup queue sections"
          value={tab}
          onChange={setTab}
          items={[{ value: 'unclaimed', label: 'Pickup Queue', count: unclaimed.length }, { value: 'claimed', label: 'Claimed', count: claimed.length }]}
        />
      </div>

      {busy && !data && !error && (
        <div role="status" className="flex items-center gap-2 py-12 text-slate-500"><LoaderCircle className="animate-spin" />Loading orders…</div>
      )}

      {!busy && !error && tab === 'unclaimed' && (unclaimed.length === 0
        ? <div className="rounded-2xl border border-dashed border-slate-200 bg-white px-6 py-12 text-center"><ClipboardList size={24} className="mx-auto text-brand-700" /><h2 className="mt-3 font-semibold text-slate-900">No orders awaiting pickup</h2><p className="mt-1 text-sm text-slate-500">All finished orders have been picked up.</p></div>
        : <div className="rounded-2xl border border-slate-100 bg-white"><div className="hidden overflow-x-auto sm:block"><table className="w-full min-w-[760px] text-left text-sm"><thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr><th className="px-4 py-3">Order</th><th className="px-4 py-3">Customer</th><th className="px-4 py-3">Quantity</th><th className="px-4 py-3">Payment</th><th className="px-4 py-3">Ready since</th><th className="px-4 py-3">Overdue</th><th className="px-4 py-3">Total</th></tr></thead>
          <tbody className="divide-y divide-slate-100">{unclaimed.map((row) => (
            <tr key={row.id} className={row.overdue ? 'bg-amber-50/60' : ''}>
              <td className="whitespace-nowrap px-4 py-3 font-semibold text-slate-900">{row.orderCode || row.id}</td>
              <td className="px-4 py-3">{row.customerName}</td>
              <td className="px-4 py-3 text-slate-600"><OrderQuantityBadge order={row} /></td>
              <td className="px-4 py-3"><span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${row.paymentStatus === 'PAID' ? 'bg-emerald-50 text-emerald-800' : row.paymentStatus === 'PENDING' ? 'bg-sky-50 text-sky-800' : 'bg-amber-50 text-amber-800'}`}>{row.paymentStatus === 'PAID' ? 'Paid' : row.paymentStatus === 'PENDING' ? 'Pending' : 'Unpaid'}</span></td>
              <td className="px-4 py-3 text-slate-600">{date(row.readyAt)}</td>
              <td className="px-4 py-3">{row.overdue && <span className="inline-flex items-center gap-1 rounded-full bg-amber-100 px-2.5 py-1 text-xs font-semibold text-amber-900"><AlertTriangle size={11} />Overdue 3+ days</span>}</td>
              <td className="px-4 py-3 text-slate-600">{money(row.totalPrice)}</td>
            </tr>
          ))}</tbody></table></div><div className="space-y-3 p-3 sm:hidden">{unclaimed.map((row) => <article key={row.id} className={`rounded-2xl border border-slate-100 p-4 ${row.overdue ? 'bg-amber-50/60' : 'bg-white'}`}><div className="flex items-start justify-between gap-3"><div><p className="whitespace-nowrap font-semibold text-slate-900">{row.orderCode || row.id}</p><p className="mt-1 text-sm text-slate-600">{row.customerName}</p></div><span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${row.paymentStatus === 'PAID' ? 'bg-emerald-50 text-emerald-800' : row.paymentStatus === 'PENDING' ? 'bg-sky-50 text-sky-800' : 'bg-amber-50 text-amber-800'}`}>{row.paymentStatus === 'PAID' ? 'Paid' : row.paymentStatus === 'PENDING' ? 'Pending' : 'Unpaid'}</span></div><dl className="mt-3 grid grid-cols-2 gap-3 text-xs"><div><dt className="text-slate-400">Quantity</dt><dd className="mt-1 text-slate-700"><OrderQuantityBadge order={row} /></dd></div><div><dt className="text-slate-400">Total</dt><dd className="mt-1 text-slate-700">{money(row.totalPrice)}</dd></div><div><dt className="text-slate-400">Ready since</dt><dd className="mt-1 text-slate-700">{date(row.readyAt)}</dd></div><div><dt className="text-slate-400">Pickup status</dt><dd className="mt-1 text-slate-700">{row.overdue ? 'Overdue 3+ days' : 'On time'}</dd></div></dl></article>)}</div></div>
      )}

      {!busy && !error && tab === 'claimed' && (claimed.length === 0
        ? <div className="rounded-2xl border border-dashed border-slate-200 bg-white px-6 py-12 text-center"><ClipboardList size={24} className="mx-auto text-brand-700" /><h2 className="mt-3 font-semibold text-slate-900">No claimed orders</h2><p className="mt-1 text-sm text-slate-500">Orders will appear here once they reach the Claimed stage.</p></div>
        : <div className="rounded-2xl border border-slate-100 bg-white"><div className="hidden overflow-x-auto sm:block"><table className="w-full min-w-[700px] text-left text-sm"><thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr><th className="px-4 py-3">Order</th><th className="px-4 py-3">Customer</th><th className="px-4 py-3">Quantity</th><th className="px-4 py-3">Payment</th><th className="px-4 py-3">Claimed at</th><th className="px-4 py-3">Total</th></tr></thead>
          <tbody className="divide-y divide-slate-100">{claimed.map((row) => (
            <tr key={row.id}>
              <td className="whitespace-nowrap px-4 py-3 font-semibold text-slate-900">{row.orderCode || row.id}</td>
              <td className="px-4 py-3">{row.customerName}</td>
              <td className="px-4 py-3 text-slate-600"><OrderQuantityBadge order={row} /></td>
              <td className="px-4 py-3"><span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${row.paymentStatus === 'PAID' ? 'bg-emerald-50 text-emerald-800' : 'bg-amber-50 text-amber-800'}`}>{row.paymentStatus === 'PAID' ? 'Paid' : 'Unpaid'}</span></td>
              <td className="px-4 py-3 text-slate-600">{date(row.claimedAt)}</td>
              <td className="px-4 py-3 text-slate-600">{money(row.totalPrice)}</td>
            </tr>
          ))}</tbody></table></div><div className="space-y-3 p-3 sm:hidden">{claimed.map((row) => <article key={row.id} className="rounded-2xl border border-slate-100 bg-white p-4"><div className="flex items-start justify-between gap-3"><div><p className="whitespace-nowrap font-semibold text-slate-900">{row.orderCode || row.id}</p><p className="mt-1 text-sm text-slate-600">{row.customerName}</p></div><span className="inline-flex rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-800">{row.paymentStatus === 'PAID' ? 'Paid' : 'Unpaid'}</span></div><dl className="mt-3 grid grid-cols-2 gap-3 text-xs"><div><dt className="text-slate-400">Quantity</dt><dd className="mt-1 text-slate-700"><OrderQuantityBadge order={row} /></dd></div><div><dt className="text-slate-400">Total</dt><dd className="mt-1 text-slate-700">{money(row.totalPrice)}</dd></div><div><dt className="text-slate-400">Claimed at</dt><dd className="mt-1 text-slate-700">{date(row.claimedAt)}</dd></div></dl></article>)}</div></div>
      )}
    </section>
  );
}
