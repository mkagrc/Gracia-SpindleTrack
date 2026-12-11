import { useCallback, useEffect, useRef, useState } from 'react';
import { AlertTriangle, BadgeCheck, CircleCheck, ClipboardList, LoaderCircle, PackageCheck, RefreshCw, Wallet } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import ClickableOrderRow from '@shared/components/ClickableOrderRow.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import { normalizeReadyOrderLists } from '@shared/utils/orderPageData.js';
import { BillingTag, CountUp, EmptyState, PageHeader, PaymentBadge, StatCard } from '@shared/components/BentoUI.jsx';

function RefreshButton({ onClick, busy }) {
  return <button type="button" onClick={onClick} disabled={busy} className="btn-secondary min-h-10 px-3 text-sm"><RefreshCw size={16} className={busy ? 'animate-spin' : ''} />Refresh</button>;
}
function LoadError({ message, retry }) { return <div role="alert" className="rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"><div className="flex items-start gap-2"><AlertTriangle size={18} />{message}</div><button type="button" onClick={retry} className="mt-3 font-semibold underline">Try again</button></div>; }
const money = (value) => new Intl.NumberFormat(undefined, { style: 'currency', currency: 'PHP' }).format(Number(value || 0));
const date = (value) => value ? new Date(value).toLocaleString() : '—';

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
                      <ClickableOrderRow
                        as="tr"
                        key={row.id}
                        to={`${orderBase}/${encodeURIComponent(row.id)}`}
                        className={`order-row ${row.overdue ? 'bg-amber-50/70' : ''}`}
                        aria-label={`Open order ${row.orderCode || row.id} for ${row.customerName || 'customer'}`}
                      >
                        <td className={`min-w-[150px] whitespace-nowrap px-5 py-3.5 ${row.overdue ? 'border-l-4 border-amber-400' : ''}`}>
                          <span className="whitespace-nowrap rounded font-semibold tabular-nums text-ink">{row.orderCode || row.id}</span>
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
                      </ClickableOrderRow>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="divide-y divide-line/70 sm:hidden">
                {rows.map((row) => (
                  <ClickableOrderRow
                    as="article"
                    key={row.id}
                    to={`${orderBase}/${encodeURIComponent(row.id)}`}
                    className={`order-row block p-4 ${row.overdue ? 'border-l-4 border-amber-400 bg-amber-50/70' : 'bg-white'}`}
                    aria-label={`Open order ${row.orderCode || row.id} for ${row.customerName || 'customer'}`}
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <span className="whitespace-nowrap font-semibold tabular-nums text-ink">{row.orderCode || row.id}</span>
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
                  </ClickableOrderRow>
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
export default OwnerUnclaimedPage;
