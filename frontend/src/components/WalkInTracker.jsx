import { ArrowRight, LoaderCircle, RefreshCw } from 'lucide-react';
import { Link } from 'react-router-dom';
import { formatDateTime } from '../formatters.js';
import useWalkInLookup from '../useWalkInLookup.js';
import {
  WALK_IN_STAGES,
  walkInHeadline,
  walkInProgressPercent,
  walkInStageLabel,
  walkInStepIndex,
  walkInStepTime,
} from '../walkInTracker.js';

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
      <div aria-hidden="true" className="absolute left-[8.33%] right-[8.33%] top-[7px] h-px bg-white/25">
        <span className="welcome-track-fill block h-px bg-gold" style={{ width: `${progress}%` }} />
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
                className={`mx-auto block h-[14px] w-[14px] rounded-full border ${
                  completed
                    ? 'welcome-dot border-white bg-white'
                    : current
                      ? 'welcome-dot-current border-gold bg-gold'
                      : 'border-white/40 bg-transparent'
                }`}
                style={{ '--dot-delay': `${0.9 + index * 0.35}s` }}
                aria-hidden="true"
              />
              <span
                className={`mt-2 block truncate text-[10px] ${
                  current ? 'font-semibold text-gold' : reached ? 'text-white/80' : 'text-white/45'
                }`}
              >
                {walkInStageLabel(stage)}
              </span>
              {timestamp && <span className="mt-0.5 block truncate text-[9px] text-white/45">{timestamp}</span>}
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
    <div id={`${idPrefix}-tracker`} className="rounded-[28px] border border-white/15 bg-white/[0.12] p-6 text-white shadow-[0_30px_80px_rgba(2,6,23,0.45)] backdrop-blur-md">
      <h2 className="text-lg font-semibold">{title}</h2>
      {!result && (
        <p className="mt-1 text-xs leading-5 text-brand-200">
          Enter the order code and mobile number given by the shop.
        </p>
      )}

      {!result && (
        <form onSubmit={submit} className="mt-4" aria-busy={busy}>
          <label htmlFor={`${idPrefix}-order-code`} className="block text-xs font-semibold text-brand-100">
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
              className="mt-1.5 min-h-11 w-full rounded-xl border border-white/20 bg-white/10 px-3 text-sm text-white outline-none transition placeholder:text-brand-200/60 focus-visible:border-gold focus-visible:ring-2 focus-visible:ring-gold/50 disabled:opacity-60"
            />
          </label>
          <label htmlFor={`${idPrefix}-mobile`} className="mt-3 block text-xs font-semibold text-brand-100">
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
              className="mt-1.5 min-h-11 w-full rounded-xl border border-white/20 bg-white/10 px-3 text-sm text-white outline-none transition placeholder:text-brand-200/60 focus-visible:border-gold focus-visible:ring-2 focus-visible:ring-gold/50 disabled:opacity-60"
            />
          </label>
          <button type="submit" disabled={busy} className="btn-accent mt-4 min-h-11 w-full justify-center">
            {busy ? <><LoaderCircle size={16} className="animate-spin" aria-hidden="true" />Looking up…</> : 'Track my order'}
          </button>
          <p className="mt-2 text-[11px] text-brand-200">No account needed.</p>
        </form>
      )}

      {error && (
        <p role="alert" className="mt-3 rounded-xl border border-rose-300/40 bg-rose-500/10 px-3 py-2 text-xs leading-5 text-rose-100">
          {error}
        </p>
      )}

      {result && (
        <div aria-live="polite" className="mt-5 border-t border-white/15 pt-5">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <p className="text-[11px] font-bold uppercase tracking-[0.18em] text-brand-200">Order code</p>
              <p className="mt-1 text-xl font-bold leading-tight">{result.orderCode}</p>
              {lastFour && <p className="mt-1 text-xs text-brand-200">Mobile ending {lastFour}</p>}
            </div>
            <span className="shrink-0 rounded-full bg-gold px-3 py-1 text-xs font-bold text-brand-dark">
              {walkInStageLabel(result.currentStage)}
            </span>
          </div>
          <p className="mt-3 text-2xl font-bold leading-tight">{walkInHeadline(result.currentStage)}</p>
          <WalkInProgress result={result} />
          <p className="mt-3 text-[11px] text-brand-200">
            {lastUpdated ? `Updated ${formatDateTime(new Date(lastUpdated).toISOString())}` : 'Updating…'}
          </p>
          {refreshError && <p role="status" className="mt-1 text-[11px] text-amber-200">{refreshError}</p>}
          <div className="mt-4 flex flex-wrap gap-2">
            <button
              type="button"
              onClick={trackAnother}
              className="inline-flex min-h-10 items-center justify-center gap-2 rounded-full border border-white/25 px-4 text-sm font-semibold text-white transition hover:bg-white/10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-gold/60"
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
