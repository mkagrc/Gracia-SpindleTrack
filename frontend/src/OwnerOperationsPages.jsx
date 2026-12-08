import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, BadgeCheck, BarChart3, CircleCheck, ClipboardList, Download, LoaderCircle, PackageCheck, Printer, RefreshCw, Star, Wallet } from 'lucide-react';
import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import { normalizeReadyOrderLists } from '@shared/utils/orderPageData.js';
import { formatPaidAt } from '@shared/utils/formatters.js';
import { BillingTag, Card, CountUp, EmptyState, PageHeader, PaymentBadge, StatCard } from '@shared/components/BentoUI.jsx';

function RefreshButton({ onClick, busy }) {
  return <button type="button" onClick={onClick} disabled={busy} className="btn-secondary min-h-10 px-3 text-sm"><RefreshCw size={16} className={busy ? 'animate-spin' : ''} />Refresh</button>;
}
function LoadError({ message, retry }) { return <div role="alert" className="rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"><div className="flex items-start gap-2"><AlertTriangle size={18} />{message}</div><button type="button" onClick={retry} className="mt-3 font-semibold underline">Try again</button></div>; }
function MetricCard({ label, value, description }) { return <article className="rounded-2xl border border-slate-100 bg-white p-5 shadow-sm"><p className="text-sm text-slate-500">{label}</p><p className="mt-2 text-2xl font-semibold text-slate-900">{value}</p><p className="mt-1 text-xs text-slate-400">{description}</p></article>; }
const money = (value) => new Intl.NumberFormat(undefined, { style: 'currency', currency: 'PHP' }).format(Number(value || 0));
const date = (value) => value ? new Date(value).toLocaleString() : '—';
const orderCountText = (value, suffix = '') => { const count = Number(value || 0); return `${count} order${count === 1 ? '' : 's'}${suffix}`; };
const paidOrderText = (value) => { const count = Number(value || 0); return `${count} paid order${count === 1 ? '' : 's'}`; };

function RatingStars({ value, size = 15 }) {
  const rounded = Math.round(Number(value) || 0);
  return (
    <span className="inline-flex items-center gap-0.5 text-amber-500" aria-hidden="true">
      {[1, 2, 3, 4, 5].map((index) => (
        <Star key={index} size={size} fill={index <= rounded ? 'currentColor' : 'none'} strokeWidth={1.8} />
      ))}
    </span>
  );
}

export function OwnerDashboardMetrics() {
  const { session } = useAuth();
  const [data, setData] = useState(null);
  const [ratings, setRatings] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const load = useCallback(async () => { setBusy(true); setError(''); try { const response = await api.get('/api/shops/mine/reports'); setData(response.data); } catch (reason) { setError(apiErrorMessage(reason, 'Dashboard metrics could not be loaded.')); } finally { setBusy(false); } }, []);
  useEffect(() => { if (session?.shop?.status === 'ACTIVE') void load(); }, [load, session?.shop?.status]);
  useEffect(() => {
    if (session?.shop?.status !== 'ACTIVE') return undefined;
    let active = true;
    api.get('/api/shops/mine/ratings')
      .then(({ data: result }) => { if (active) setRatings(result || { average: null, count: 0, reviews: [] }); })
      .catch(() => { if (active) setRatings(null); });
    return () => { active = false; };
  }, [session?.shop?.status]);
  if (session?.shop?.status !== 'ACTIVE') return null;
  const ratingCount = Number(ratings?.count) || 0;
  return <section aria-label="Shop dashboard metrics" className="mt-6"><div className="mb-3 flex items-center justify-between"><h2 className="font-semibold text-slate-900">Recent performance</h2><button type="button" disabled={busy} onClick={load} className="text-sm font-semibold text-brand-700 disabled:opacity-50">Refresh</button></div>{error ? <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-800">{error}</p> : !data ? <p role="status" className="py-5 text-sm text-slate-500">Loading shop metrics…</p> : <div className="grid gap-3 sm:grid-cols-2"><MetricCard label="Income today" value={money(data.today?.income)} description={orderCountText(data.today?.orderCount, ' today')} /><MetricCard label="Income this month" value={money(data.thisMonth?.income)} description={orderCountText(data.thisMonth?.orderCount, ' this month')} /></div>}
    <div className="mt-3 rounded-2xl border border-slate-100 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="font-semibold text-slate-900">Customer ratings</h3>
        <Link to="/owner/reports" className="text-xs font-semibold text-brand-700 hover:text-brand-800">View reports</Link>
      </div>
      {ratings === null ? (
        <p className="mt-2 text-sm text-slate-500">Loading ratings…</p>
      ) : ratingCount === 0 ? (
        <p className="mt-2 text-sm text-slate-500">No ratings yet. Customers can rate your shop after claiming an order.</p>
      ) : (
        <>
          <div className="mt-3 flex flex-wrap items-center gap-4">
            <p className="text-3xl font-extrabold text-slate-900">{Number(ratings.average || 0).toFixed(1)}<span className="ml-1 text-sm font-medium text-slate-400">/ 5</span></p>
            <div>
              <RatingStars value={ratings.average} />
              <p className="mt-0.5 text-xs text-slate-500">{ratingCount} rating{ratingCount === 1 ? '' : 's'} · read-only</p>
            </div>
          </div>
          {(ratings.reviews || []).slice(0, 3).map((review, index) => (
            <div key={`${review.customerName || 'review'}-${index}`} className="mt-3 border-t border-slate-100 pt-3">
              <div className="flex items-center justify-between gap-2">
                <p className="text-sm font-medium text-slate-800">{review.customerName || 'Customer'}</p>
                <RatingStars value={Number(review.stars) || 0} size={12} />
              </div>
              {review.comment && <p className="mt-1 line-clamp-2 text-xs leading-5 text-slate-500">{review.comment}</p>}
            </div>
          ))}
        </>
      )}
    </div>
  </section>;
}

const MANILA = 'Asia/Manila';
const localDate = (value = new Date()) => new Intl.DateTimeFormat('en-CA', { timeZone: MANILA }).format(value);
const addDays = (value, amount) => { const date = new Date(`${value}T12:00:00+08:00`); date.setDate(date.getDate() + amount); return localDate(date); };
const isoMonth = (year, month) => `${year}-${String(month).padStart(2, '0')}`;
const pesoTooltip = (value) => `₱${Number(value || 0).toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

function IncomeTooltip({ active, payload, label }) {
  if (!active || !payload?.length) return null;
  const row = payload[0]?.payload || {};
  return <div className="rounded-lg border border-slate-200 bg-white px-3 py-2 shadow-lg"><p className="text-xs font-semibold text-slate-700">{label}</p><p className="mt-1 text-xs font-medium text-emerald-700">Paid income: {pesoTooltip(payload[0]?.value)}</p><p className="mt-0.5 text-xs text-slate-500">{Number(row.paidOrderCount || 0)} paid order{Number(row.paidOrderCount || 0) === 1 ? '' : 's'}</p></div>;
}
const paymentMethodLabel = (value) => ({ CASH: 'Cash', PAYPAL: 'PayPal', PAYMONGO: 'PayMongo', OTHER: 'Other' })[value] || value || 'Other';
const paidStamp = (value) => value ? formatPaidAt(value) : '—';
const csvCell = (value) => `"${String(value ?? '').replaceAll('"', '""')}"`;
function downloadCsv(filename, rows) {
  const blob = new Blob(['\ufeff', rows.map((row) => row.map(csvCell).join(',')).join('\r\n')], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url; link.download = filename; document.body.appendChild(link); link.click(); link.remove();
  URL.revokeObjectURL(url);
}

function rangeRows(rows, from, to) {
  const source = Array.isArray(rows) ? rows : [];
  const byDate = new Map(source.map((row) => [String(row.date || row.day || row.period), row]));
  const output = [];
  for (let cursor = from; cursor <= to; cursor = addDays(cursor, 1)) {
    const row = byDate.get(cursor) || {};
    output.push({ date: cursor, income: Number(row.income ?? row.sales ?? row.amount ?? 0), orderCount: Number(row.orderCount ?? row.orders ?? 0), paidOrderCount: Number(row.paidOrderCount ?? 0) });
  }
  return output;
}

export function OwnerReportsPage() {
  const { session } = useAuth();
  const shopName = session?.shop?.name || session?.shopName || 'Your shop';
  const today = localDate();
  const [preset, setPreset] = useState('30');
  const [from, setFrom] = useState(addDays(today, -29)); const [to, setTo] = useState(today);
  const [year, setYear] = useState(Number(today.slice(0, 4)));
  const [data, setData] = useState(null); const [busy, setBusy] = useState(true); const [error, setError] = useState('');
  const load = useCallback(async () => { setBusy(true); setError(''); try { const response = await api.get('/api/shops/mine/reports', { params: { from, to, year, timezone: MANILA } }); setData(response.data || {}); } catch (reason) { setError(apiErrorMessage(reason, 'Reports could not be loaded.')); } finally { setBusy(false); } }, [from, to, year]);
  useEffect(() => { void load(); }, [load]);
  const daily = useMemo(() => rangeRows(data?.daily || data?.dailySales || data?.days, from, to), [data, from, to]);
  const monthly = useMemo(() => { const source = data?.monthly || data?.monthlySales || data?.months || []; const byMonth = new Map(source.map((row) => [String(row.month || row.period), row])); return Array.from({ length: 12 }, (_, index) => { const month = isoMonth(year, index + 1); const row = byMonth.get(month) || {}; return { month, income: Number(row.income ?? row.sales ?? row.amount ?? 0), orderCount: Number(row.orderCount ?? row.orders ?? 0), paidOrderCount: Number(row.paidOrderCount ?? 0) }; }); }, [data, year]);
  const applyPreset = (value) => { setPreset(value); const end = localDate(); const start = value === 'today' ? end : value === 'month' ? `${end.slice(0, 7)}-01` : addDays(end, -(Number(value) - 1)); setFrom(start); setTo(end); setYear(Number(end.slice(0, 4))); };
  const hasMonthlyIncome = monthly.some((row) => row.income);
  const paymentMethods = Array.isArray(data?.paymentMethods) ? data.paymentMethods : [];
  const transactions = Array.isArray(data?.transactions) ? data.transactions : [];
  const exportCsv = () => {
    const rows = [
      ['Shop', shopName],
      ['Report', 'Paid income'],
      ['From', from],
      ['To', to],
      [],
      ['Order code', 'Customer', 'Service', 'Payment method', 'Amount (PHP)', 'Paid date/time'],
      ...transactions.map((row) => [row.orderCode || '', row.customerName || '', row.serviceName || '', paymentMethodLabel(row.paymentMethod), Number(row.amount || 0).toFixed(2), paidStamp(row.paidAt)]),
      ['Total', '', '', '', Number(data?.rangeIncome || 0).toFixed(2), ''],
    ];
    downloadCsv(`spindletrack-paid-income-${from}-to-${to}.csv`, rows);
  };
  return <section>
    <PageHeader eyebrow="Owner workspace" title="Shop reports" description="Income is based on recorded PAID payments; order totals count orders created in each period." action={<div className="no-print flex flex-wrap gap-2"><button type="button" onClick={() => window.print()} className="btn-secondary min-h-10 px-3 text-sm"><Printer size={16} />Print report</button><button type="button" onClick={exportCsv} disabled={!transactions.length} className="btn-secondary min-h-10 px-3 text-sm"><Download size={16} />Export CSV</button><RefreshButton onClick={load} busy={busy} /></div>} />
    <Card className="mb-5">
      <div className="segmented" role="group" aria-label="Report period">
        <span aria-hidden="true" className="segmented-pill" data-preset={preset} />
        {[['today', 'Today'], ['7', 'Last 7 days'], ['month', 'This month'], ['30', 'Last 30 days']].map(([value, label]) => (
          <button
            key={value}
            type="button"
            aria-pressed={preset === value}
            onClick={() => applyPreset(value)}
            className={`segmented-item ${preset === value ? 'is-active' : ''}`}
          >
            {label}
          </button>
        ))}
      </div>
      <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <label className="text-xs font-semibold text-slate-600">From<input type="date" value={from} onChange={(e) => { setPreset('custom'); setFrom(e.target.value); }} className="field-input mt-1" /></label>
        <label className="text-xs font-semibold text-slate-600">To<input type="date" value={to} onChange={(e) => { setPreset('custom'); setTo(e.target.value); }} className="field-input mt-1" /></label>
        <label className="text-xs font-semibold text-slate-600">Monthly view year<input type="number" min="2020" max="2100" value={year} onChange={(e) => setYear(Number(e.target.value))} className="field-input mt-1" /></label>
        <div className="hidden rounded-xl bg-slate-50 px-3 py-2 text-xs leading-5 text-slate-500 sm:block">
          Income counts recorded PAID payments only.
        </div>
      </div>
    </Card>
    {error && <LoadError message={error} retry={load} />}
    {busy && !data ? <div role="status" className="flex items-center gap-2 py-12 text-slate-500"><LoaderCircle className="animate-spin" />Loading reports…</div> : data && <>
      <div className="report-print-header mb-4 hidden print:block">
        <h1 className="text-xl font-bold text-ink">{shopName}</h1>
        <p className="mt-1 text-sm text-slate-600">Paid income report · {data.from || from} to {data.to || to}</p>
        <p className="text-xs text-slate-500">Income counts recorded PAID payments only. Generated {paidStamp(new Date().toISOString())} (Asia/Manila).</p>
      </div>
      <div className="mb-5 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard label="Total paid income" icon={Wallet} value={<CountUp value={Number(data.rangeIncome || 0)} format={(value) => money(value)} />} caption={`${data.from || from} to ${data.to || to}`} />
        <StatCard label="Paid orders" icon={BadgeCheck} value={<CountUp value={Number(data.rangePaidOrders || 0)} format={(value) => String(Math.round(value))} />} caption="Payments marked PAID in this range" />
        <StatCard label="Average order value" icon={BarChart3} value={<CountUp value={Number(data.averageOrderValue || 0)} format={(value) => money(value)} />} caption="Paid income ÷ paid orders" />
        <article className="stat-card block">
          <p className="stat-label text-xs font-semibold uppercase tracking-wide text-slate-500">Payment methods</p>
          {paymentMethods.length ? (
            <ul className="mt-2 space-y-1.5">
              {paymentMethods.map((row) => (
                <li key={row.method} className="flex items-center justify-between gap-3 text-sm">
                  <span className="text-slate-600">{paymentMethodLabel(row.method)} <span className="text-xs text-slate-400">({row.count})</span></span>
                  <span className="font-semibold tabular-nums text-ink">{money(row.amount)}</span>
                </li>
              ))}
            </ul>
          ) : <p className="mt-2 text-xs text-slate-500">No paid payments in this range.</p>}
        </article>
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <article className="report-summary report-summary-today">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Today · {data.today?.date || today}</p>
              <p className="mt-2 text-3xl font-extrabold tracking-tight text-ink"><CountUp value={Number(data.today?.income || 0)} format={(value) => money(value)} /></p>
              <p className="mt-1 text-xs text-slate-500">{orderCountText(data.today?.orderCount, ' created')} · {paidOrderText(data.today?.paidOrderCount)}</p>
            </div>
            <span className="report-summary-icon" aria-hidden="true"><Wallet size={20} /></span>
          </div>
        </article>
        <article className="report-summary report-summary-navy">
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-cyan-200">This month · {data.thisMonth?.month || today.slice(0, 7)}</p>
              <p className="mt-2 text-3xl font-extrabold tracking-tight text-white"><CountUp value={Number(data.thisMonth?.income || 0)} format={(value) => money(value)} /></p>
              <p className="mt-1 text-xs text-white/65">{orderCountText(data.thisMonth?.orderCount, ' created')} · {paidOrderText(data.thisMonth?.paidOrderCount)}</p>
            </div>
            <span className="report-summary-icon report-summary-icon-dark" aria-hidden="true"><BarChart3 size={20} /></span>
          </div>
        </article>
      </div>
      <div className="mt-5 grid gap-5 xl:grid-cols-2">
        <Card title="Daily Paid Income">
          {Number(data.rangePaidOrders || 0) > 0 ? <div className="mt-4 h-72"><ResponsiveContainer width="100%" height="100%"><AreaChart data={daily} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}><defs><linearGradient id="incomeArea" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#22B8CF" stopOpacity={0.45} /><stop offset="100%" stopColor="#22B8CF" stopOpacity={0.03} /></linearGradient></defs><CartesianGrid strokeDasharray="2 6" stroke="#DCE7F2" vertical={false} /><XAxis dataKey="date" tickFormatter={(value) => new Date(`${value}T12:00:00+08:00`).toLocaleDateString('en-PH', { month: 'short', day: 'numeric' })} tick={{ fontSize: 10, fill: '#6B7C93' }} tickLine={false} axisLine={false} /><YAxis tickFormatter={(value) => `₱${Number(value).toLocaleString()}`} tick={{ fontSize: 10, fill: '#6B7C93' }} tickLine={false} axisLine={false} width={64} /><Tooltip content={<IncomeTooltip />} /><Area type="monotone" dataKey="income" stroke="#0891B2" strokeWidth={2.5} fill="url(#incomeArea)" name="Paid Income" /></AreaChart></ResponsiveContainer></div> : <EmptyState title="No paid income for this period">Payments recorded in this date range will appear on the daily chart.</EmptyState>}
        </Card>
        <Card title={`Monthly Paid Income · ${year}`}>
          {hasMonthlyIncome ? <div className="mt-4 h-72"><ResponsiveContainer width="100%" height="100%"><BarChart data={monthly} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}><CartesianGrid strokeDasharray="2 6" stroke="#DCE7F2" vertical={false} /><XAxis dataKey="month" tick={{ fontSize: 10, fill: '#6B7C93' }} tickLine={false} axisLine={false} /><YAxis tickFormatter={(value) => `₱${Number(value).toLocaleString()}`} tick={{ fontSize: 10, fill: '#6B7C93' }} tickLine={false} axisLine={false} width={64} /><Tooltip content={<IncomeTooltip />} /><Bar dataKey="income" name="Paid Income" radius={[5, 5, 0, 0]}>
            {monthly.map((row) => <Cell key={row.month} fill={row.month === today.slice(0, 7) ? '#0A1F3C' : '#22B8CF'} />)}
          </Bar></BarChart></ResponsiveContainer></div> : <EmptyState title={`No paid income in ${year}`}>Paid income recorded this year will appear on the monthly chart.</EmptyState>}
        </Card>
      </div>
      <Card title="Transaction records" className="mt-5" action={<span className="no-print text-xs text-slate-500">{transactions.length} PAID payment{transactions.length === 1 ? '' : 's'}</span>}>
        {transactions.length ? (
          <div className="report-transactions mt-4 max-h-[55vh] overflow-auto rounded-xl border border-line">
            <table className="data-table min-w-[820px]">
              <caption className="sr-only">Paid payment transaction records</caption>
              <thead className="sticky top-0 z-10 bg-white shadow-[0_1px_0_0_rgba(15,23,42,0.08)]">
                <tr className="border-b border-line">
                  <th scope="col" className="px-4 py-3">Order code</th>
                  <th scope="col" className="px-4 py-3">Customer</th>
                  <th scope="col" className="px-4 py-3">Service</th>
                  <th scope="col" className="px-4 py-3">Payment method</th>
                  <th scope="col" className="px-4 py-3 text-right">Amount</th>
                  <th scope="col" className="px-4 py-3">Paid date/time</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line/70">
                {transactions.map((row, index) => (
                  <tr key={`${row.orderCode || 'payment'}-${row.paidAt || index}`}>
                    <td className="whitespace-nowrap px-4 py-3 text-sm font-semibold tabular-nums text-ink">{row.orderCode || '—'}</td>
                    <td className="px-4 py-3 text-sm text-slate-600">{row.customerName || 'Customer'}</td>
                    <td className="max-w-[220px] truncate px-4 py-3 text-sm text-slate-600" title={row.serviceName || ''}>{row.serviceName || 'Laundry service'}</td>
                    <td className="whitespace-nowrap px-4 py-3 text-sm text-slate-600">{paymentMethodLabel(row.paymentMethod)}</td>
                    <td className="num whitespace-nowrap px-4 py-3 text-right text-sm font-semibold text-ink">{money(row.amount)}</td>
                    <td className="whitespace-nowrap px-4 py-3 text-sm text-slate-500">{paidStamp(row.paidAt)}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr className="border-t-2 border-line bg-slate-50">
                  <td colSpan={4} className="px-4 py-3 text-sm font-semibold text-ink">Total paid income</td>
                  <td className="num whitespace-nowrap px-4 py-3 text-right text-sm font-bold text-ink">{money(data.rangeIncome)}</td>
                  <td className="px-4 py-3 text-xs text-slate-500">{data.rangePaidOrders} paid order{Number(data.rangePaidOrders) === 1 ? '' : 's'}</td>
                </tr>
              </tfoot>
            </table>
          </div>
        ) : <EmptyState title="No paid payments in this period">When payments are marked PAID, each transaction will be listed here.</EmptyState>}
      </Card>
      <Card title="Busiest days · last 30 days" className="mt-5" action={<span className="inline-flex items-center gap-1.5 text-xs font-semibold text-cyan-700"><BarChart3 size={14} />Orders created</span>}>
        {data.busiestDays?.length ? (() => {
          const max = Math.max(...data.busiestDays.map((row) => Number(row.orderCount) || 0), 1);
          return <ol className="mt-3 space-y-3">{data.busiestDays.map((row, index) => (
            <li key={row.date} className="flex items-center gap-3">
              <span className={`grid h-7 w-7 shrink-0 place-items-center rounded-full text-xs font-bold ${index === 0 ? 'bg-[#0A1F3C] text-white' : 'bg-slate-100 text-slate-600'}`}>{index + 1}</span>
              <div className="min-w-0 flex-1">
                <div className="flex items-center justify-between gap-3 text-sm">
                  <span className="truncate font-medium text-slate-700">{new Intl.DateTimeFormat('en-PH', { dateStyle: 'medium', timeZone: MANILA }).format(new Date(`${row.date}T12:00:00+08:00`))}</span>
                  <span className="shrink-0 text-xs font-semibold text-slate-500">{row.orderCount} orders</span>
                </div>
                <div className="mt-1.5 h-2 overflow-hidden rounded-full bg-slate-100">
                  <span className="busiest-bar block h-full rounded-full bg-gradient-to-r from-[#22B8CF] to-[#0891B2]" style={{ width: `${Math.max(6, (Number(row.orderCount) / max) * 100)}%` }} />
                </div>
              </div>
            </li>
          ))}</ol>;
        })() : <p className="mt-4 text-sm text-slate-500">No orders in the last 30 days.</p>}
      </Card>
    </>}
  </section>;
}

export function OwnerUnclaimedPage({ staff = false }) {
  const [tab, setTab] = useState('unclaimed');
  const [data, setData] = useState(null);
  const [busy, setBusy] = useState(true);
  const [error, setError] = useState('');
  const listRef = useRef(null);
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
  useEffect(() => { if (listRef.current) listRef.current.scrollTop = 0; }, [tab]);

  const unclaimed = Array.isArray(data?.unclaimed) ? data.unclaimed : [];
  const claimed   = Array.isArray(data?.claimed) ? data.claimed : [];
  const overdueCount = unclaimed.filter((row) => row.overdue).length;
  const queueValue = unclaimed.reduce((sum, row) => sum + (Number(row.totalPrice) || 0), 0);
  const paidClaimedCount = claimed.filter((row) => row.paymentStatus === 'PAID').length;
  const claimedValue = claimed.reduce((sum, row) => sum + (Number(row.totalPrice) || 0), 0);
  const isQueue = tab === 'unclaimed';
  const rows = isQueue ? unclaimed : claimed;
  const orderBase = staff ? '/staff/orders' : '/owner/orders';
  const countUp = (value, format = (number) => String(Math.round(number))) => <CountUp value={value} format={format} />;
  const summary = isQueue
    ? [
        { label: 'Awaiting pickup', value: countUp(unclaimed.length), caption: 'Finished orders not yet collected', icon: PackageCheck },
        { label: 'Overdue 3+ days', value: countUp(overdueCount), caption: 'Ready for more than three days', icon: AlertTriangle, tone: overdueCount ? 'navy' : undefined },
        { label: 'Value in queue', value: countUp(queueValue, (number) => money(number)), caption: 'Total value of unclaimed orders', icon: Wallet, tone: 'navy' },
      ]
    : [
        { label: 'Claimed orders', value: countUp(claimed.length), caption: 'Completed pickups on record', icon: CircleCheck, tone: 'navy' },
        { label: 'Claimed value', value: countUp(claimedValue, (number) => money(number)), caption: 'Total across claimed orders', icon: Wallet },
        { label: 'Paid', value: countUp(paidClaimedCount), caption: 'Claimed orders already paid', icon: BadgeCheck },
      ];

  return (
    <section>
      <PageHeader
        eyebrow={staff ? 'Staff workspace' : 'Owner workspace'}
        title="Pickup Queue"
        description="Finished orders awaiting customer pickup."
        action={<RefreshButton onClick={load} busy={busy} />}
      />
      {error && <LoadError message={error} retry={load} />}

      <div className="mb-5 underline-tabs" role="tablist" aria-label="Pickup queue sections">
        {[{ value: 'unclaimed', label: 'Pickup Queue', count: unclaimed.length }, { value: 'claimed', label: 'Claimed', count: claimed.length }].map((item) => (
          <button
            key={item.value}
            type="button"
            role="tab"
            aria-selected={tab === item.value}
            onClick={() => setTab(item.value)}
            className={`underline-tab ${tab === item.value ? 'is-active' : ''}`}
          >
            {item.label}
            <span className="underline-tab-count">{item.count}</span>
          </button>
        ))}
      </div>

      {busy && !data && !error && (
        <div role="status" className="flex items-center gap-2 py-12 text-slate-500"><LoaderCircle className="animate-spin" />Loading orders…</div>
      )}

      {!error && data && (
        <>
          <div className="mb-5 grid gap-4 sm:grid-cols-3">
            {summary.map((item) => <StatCard key={item.label} label={item.label} value={item.value} caption={item.caption} icon={item.icon} tone={item.tone} />)}
          </div>
          {rows.length === 0 ? (
            <EmptyState icon={ClipboardList} title={isQueue ? 'No orders awaiting pickup' : 'No claimed orders'}>
              {isQueue ? 'All finished orders have been picked up.' : 'Orders will appear here once they reach the Claimed stage.'}
            </EmptyState>
          ) : (
            <div className="overflow-hidden rounded-[26px] border border-line bg-surface shadow-soft">
              <div ref={listRef} className="max-h-[calc(100vh-360px)] min-h-[420px] overflow-auto">
              <div className="hidden sm:block">
                <table className="data-table min-w-[820px]">
                  <caption className="sr-only">{isQueue ? 'Orders awaiting pickup' : 'Claimed orders'}</caption>
                  <thead className="sticky top-0 z-10 bg-surface shadow-[0_1px_0_0_rgba(15,23,42,0.08)]">
                    <tr className="border-b border-line">
                      <th scope="col" className="px-5 py-3">Order</th>
                      <th scope="col" className="px-4 py-3">Customer</th>
                      <th scope="col" className="px-4 py-3">Quantity</th>
                      <th scope="col" className="px-4 py-3">Payment</th>
                      <th scope="col" className="px-4 py-3">{isQueue ? 'Ready since' : 'Claimed at'}</th>
                      <th scope="col" className="px-4 py-3">{isQueue ? 'Overdue' : 'Completed'}</th>
                      <th scope="col" className="px-5 py-3 text-right">Total</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-line/70">
                    {rows.map((row) => (
                      <tr key={row.id} className={row.overdue ? 'bg-amber-50/70' : ''}>
                        <td className={`min-w-[150px] whitespace-nowrap px-5 py-3.5 ${row.overdue ? 'border-l-4 border-amber-400' : ''}`}>
                          <Link to={`${orderBase}/${encodeURIComponent(row.id)}`} className="whitespace-nowrap rounded font-semibold tabular-nums text-ink transition hover:text-brand-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-300">{row.orderCode || row.id}</Link>
                          <span className="mt-1 flex flex-wrap items-center gap-1.5"><BillingTag order={row} /></span>
                        </td>
                        <td className="px-4 py-3.5 text-sm text-ink">{row.customerName || 'Customer'}</td>
                        <td className="px-4 py-3.5 text-xs text-slate-500"><OrderQuantityBadge order={row} /></td>
                        <td className="px-4 py-3.5"><PaymentBadge status={row.paymentStatus} /></td>
                        <td className="whitespace-nowrap px-4 py-3.5 text-sm text-slate-500">{isQueue ? date(row.readyAt) : date(row.claimedAt)}</td>
                        <td className="px-4 py-3.5">
                          {isQueue
                            ? (row.overdue ? <span className="overdue-badge"><AlertTriangle size={11} />Overdue 3+ days</span> : <span className="text-xs text-slate-400">On time</span>)
                            : <span className="status-pill status-pill-active"><CircleCheck size={11} aria-hidden="true" />Completed</span>}
                        </td>
                        <td className="num whitespace-nowrap px-5 py-3.5 text-right text-sm font-semibold text-ink">{money(row.totalPrice)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="divide-y divide-line/70 sm:hidden">
                {rows.map((row) => (
                  <article key={row.id} className={`p-4 ${row.overdue ? 'border-l-4 border-amber-400 bg-amber-50/70' : 'bg-white'}`}>
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <Link to={`${orderBase}/${encodeURIComponent(row.id)}`} className="whitespace-nowrap font-semibold tabular-nums text-ink">{row.orderCode || row.id}</Link>
                        <p className="mt-1 truncate text-sm text-slate-600">{row.customerName || 'Customer'}</p>
                      </div>
                      <PaymentBadge status={row.paymentStatus} />
                    </div>
                    {row.overdue && <p className="mt-2"><span className="overdue-badge"><AlertTriangle size={11} />Overdue 3+ days</span></p>}
                    <dl className="mt-3 grid grid-cols-2 gap-3 text-xs">
                      <div><dt className="text-slate-400">Quantity</dt><dd className="mt-1 text-slate-700"><OrderQuantityBadge order={row} /></dd></div>
                      <div><dt className="text-slate-400">Total</dt><dd className="mt-1 font-semibold text-ink">{money(row.totalPrice)}</dd></div>
                      <div><dt className="text-slate-400">{isQueue ? 'Ready since' : 'Claimed at'}</dt><dd className="mt-1 text-slate-700">{isQueue ? date(row.readyAt) : date(row.claimedAt)}</dd></div>
                      <div><dt className="text-slate-400">{isQueue ? 'Pickup status' : 'Pickup'}</dt><dd className="mt-1 text-slate-700">{isQueue ? (row.overdue ? 'Overdue 3+ days' : 'On time') : 'Completed'}</dd></div>
                    </dl>
                  </article>
                ))}
              </div>
              </div>
            </div>
          )}
        </>
      )}
    </section>
  );
}
