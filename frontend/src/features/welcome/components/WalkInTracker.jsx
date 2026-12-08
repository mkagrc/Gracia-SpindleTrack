import { ArrowRight, LoaderCircle, RefreshCw } from 'lucide-react';
import { Link } from 'react-router-dom';
import { formatDateTime } from '@shared/utils/formatters.js';
import useWalkInLookup from '@features/welcome/hooks/useWalkInLookup.js';
import {
  WALK_IN_STAGES,
  walkInHeadline,
  walkInProgressPercent,
  walkInStageLabel,
  walkInStepIndex,
  walkInStepTime,
} from '@features/welcome/utils/walkInTracker.js';

function historyByStage(stageHistory) {
  const map = {};
  for (const event of Array.isArray(stageHistory) ? stageHistory : []) {
    if (event?.stage) map[event.stage] = event;
  }
  return map;
}

function WalkInProgress({ result }) {
  const history = historyByStage(result.stageHistory);
  const activeIndex = walkInStepIndex(result.currentStage);
  const progress = walkInProgressPercent(result.currentStage);
  const total = WALK_IN_STAGES.length;
  const headline = walkInHeadline(result.currentStage);
  const textAlternative = activeIndex >= 0
    ? `Step ${activeIndex + 1} of ${total}: ${headline}`
    : `Order status: ${headline}`;

  return (
    <div className="relative mt-5" role="group" aria-label={textAlternative}>
      <div aria-hidden="true" className="absolute left-[8.33%] right-[8.33%] top-[6px] h-[3px] rounded-full bg-slate-200">
        <span className="welcome-track-fill block h-[3px] rounded-full bg-[#2563EB]" style={{ width: `${progress}%` }} />
      </div>
      <ol className="relative grid grid-cols-6 gap-1">
        {WALK_IN_STAGES.map((stage, index) => {
          const completed = activeIndex >= 0 && index < activeIndex;
          const current = index === activeIndex;
          const reached = completed || current;
          const event = history[stage];
          const timestamp = reached && event ? walkInStepTime(event.changedAt) : '';
          return (
            <li
              key={stage}
              className="min-w-0 text-center"
              aria-label={`Step ${index + 1} of ${total}: ${walkInStageLabel(stage)}`}
              aria-current={current ? 'step' : undefined}
            >
              <span
                className={`mx-auto block h-[14px] w-[14px] rounded-full border-2 ${
                  completed
                    ? 'welcome-dot border-[#2563EB] bg-[#2563EB]'
                    : current
                      ? 'welcome-dot-current border-[#2563EB] bg-[#2563EB]'
                      : 'border-[#cbd5e1] bg-white'
                }`}
                style={{ '--dot-delay': `${0.9 + index * 0.35}s` }}
                aria-hidden="true"
              />
              <span
                className={`mt-2 block truncate text-[10px] ${
                  current ? 'font-semibold text-[#1D4ED8]' : reached ? 'text-slate-600' : 'text-slate-400'
                }`}
              >
                {walkInStageLabel(stage)}
              </span>
              {timestamp && <span className="mt-0.5 block truncate text-[9px] text-slate-400">{timestamp}</span>}
            </li>
          );
        })}
      </ol>
    </div>
  );
}

export default function WalkInTracker({ idPrefix = 'walkin', detailsHref, title = 'Track your laundry' }) {
  const {
    orderCode,
    setOrderCode,
    mobile,
    setMobile,
    result,
    busy,
    error,
    refreshError,
    lastUpdated,
    lookup,
    trackAnother,
  } = useWalkInLookup();

  const submit = (event) => {
    event.preventDefault();
    void lookup(orderCode, mobile);
  };

  const lastFour = String(result?.maskedMobile || '').replace(/\D/g, '').slice(-4);

  return (
    <div id={`${idPrefix}-tracker`} className="rounded-[24px] border border-[#DCE6F2] bg-white p-6 text-[#0b1f44] shadow-[0_24px_60px_rgba(10,31,60,0.14)]">
      <h2 className="text-lg font-semibold">{title}</h2>
      {!result && (
        <p className="mt-1 text-xs leading-5 text-[#475569]">
          Enter the order code and mobile number given by the shop.
        </p>
      )}

      {!result && (
        <form onSubmit={submit} className="mt-4" aria-busy={busy}>
          <label htmlFor={`${idPrefix}-order-code`} className="block text-xs font-semibold text-[#334155]">
            Order code
            <input
              id={`${idPrefix}-order-code`}
              required
              maxLength={32}
              autoComplete="off"
              value={orderCode}
              onChange={(event) => setOrderCode(event.target.value)}
              placeholder="e.g. O-000123"
              disabled={busy}
              className="mt-1.5 min-h-11 w-full rounded-xl border border-[#cbd5e1] bg-white px-3 text-sm text-[#0b1f44] outline-none transition placeholder:text-[#94a3b8] focus-visible:border-[#2563EB] focus-visible:ring-2 focus-visible:ring-[#2563EB]/25 disabled:opacity-60"
            />
          </label>
          <label htmlFor={`${idPrefix}-mobile`} className="mt-3 block text-xs font-semibold text-[#334155]">
            Mobile number
            <input
              id={`${idPrefix}-mobile`}
              required
              type="tel"
              maxLength={32}
              autoComplete="tel"
              value={mobile}
              onChange={(event) => setMobile(event.target.value)}
              placeholder="Number given to the shop"
              disabled={busy}
              className="mt-1.5 min-h-11 w-full rounded-xl border border-[#cbd5e1] bg-white px-3 text-sm text-[#0b1f44] outline-none transition placeholder:text-[#94a3b8] focus-visible:border-[#2563EB] focus-visible:ring-2 focus-visible:ring-[#2563EB]/25 disabled:opacity-60"
            />
          </label>
          <button
            type="submit"
            disabled={busy}
            className="mt-4 inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-full bg-[#0B2A55] px-5 text-sm font-semibold text-white transition hover:bg-[#123A78] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB] focus-visible:ring-offset-2 disabled:opacity-60"
          >
            {busy ? <><LoaderCircle size={16} className="animate-spin" aria-hidden="true" />Looking up…</> : 'Track my order'}
          </button>
          <p className="mt-2 text-[11px] text-[#64748b]">No account needed.</p>
        </form>
      )}

      {error && (
        <p role="alert" className="mt-3 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs leading-5 text-rose-700">
          {error}
        </p>
      )}

      {result && (
        <div aria-live="polite" className="mt-5 border-t border-slate-200 pt-5">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <p className="text-[11px] font-bold uppercase tracking-[0.18em] text-[#64748b]">Order code</p>
              <p className="mt-1 text-xl font-bold leading-tight">{result.orderCode}</p>
              {lastFour && <p className="mt-1 text-xs text-[#64748b]">Mobile ending {lastFour}</p>}
            </div>
            <span className="shrink-0 rounded-full bg-gold px-3 py-1 text-xs font-bold text-brand-dark">
              {walkInStageLabel(result.currentStage)}
            </span>
          </div>
          <p className="mt-3 text-2xl font-bold leading-tight">{walkInHeadline(result.currentStage)}</p>
          <WalkInProgress result={result} />
          <p className="mt-3 text-[11px] text-[#64748b]">
            {lastUpdated ? `Updated ${formatDateTime(new Date(lastUpdated).toISOString())}` : 'Updating…'}
          </p>
          {refreshError && <p role="status" className="mt-1 text-[11px] text-amber-700">{refreshError}</p>}
          <div className="mt-4 flex flex-wrap gap-2">
            <button
              type="button"
              onClick={trackAnother}
              className="inline-flex min-h-10 items-center justify-center gap-2 rounded-full border border-slate-300 px-4 text-sm font-semibold text-slate-700 transition hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]/40"
            >
              <RefreshCw size={14} aria-hidden="true" />Track another order
            </button>
            {detailsHref && (
              <Link to={detailsHref} className="btn-accent min-h-10 px-4 text-sm">
                View full details<ArrowRight size={15} aria-hidden="true" />
              </Link>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
