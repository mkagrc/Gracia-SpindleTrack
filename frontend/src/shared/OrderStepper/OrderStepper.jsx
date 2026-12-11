import { useEffect, useRef, useState } from 'react';
import { BadgeCheck, Check, Clock3, Droplets, Flag, PackageCheck, Shirt, ShoppingBag, Wind, XCircle } from 'lucide-react';
import { formatDateTime } from '@shared/utils/formatters.js';
import {
  STATUS_FLOW,
  STATUS_UI,
  getStatusIndex,
  getStepState,
  isAnimating,
  isConnectorAnimating,
  normalizeOrderStatus,
} from '@shared/utils/orderStatus.js';

const DETAIL_ICONS = {
  PENDING: Clock3,
  WASHING: Droplets,
  DRYING: Wind,
  FOLDING: Shirt,
  READY: PackageCheck,
  CLAIMED: BadgeCheck,
};

function timestampFor(value) {
  if (!value) return null;
  const formatted = formatDateTime(value);
  return formatted === '—' ? null : formatted;
}

function historyMap(stageHistory) {
  const map = {};
  for (const event of Array.isArray(stageHistory) ? stageHistory : []) {
    if (event?.stage) map[normalizeOrderStatus(event.stage)] = event;
  }
  return map;
}

function timestampMap(timestamps) {
  const map = {};
  if (!timestamps || typeof timestamps !== 'object') return map;
  for (const [stage, value] of Object.entries(timestamps)) {
    map[normalizeOrderStatus(stage)] = value;
  }
  return map;
}

export default function OrderStepper({
  status,
  variant = 'card',
  timestamps,
  stageHistory,
  showStaffName = false,
  cancelled = false,
  className = '',
}) {
  const rawStatus = String(status || '').toUpperCase();
  const isCancelled = cancelled || rawStatus === 'CANCELLED';
  const normalized = normalizeOrderStatus(isCancelled ? 'CANCELLED' : status);
  const currentIndex = isCancelled ? -1 : getStatusIndex(normalized);
  const history = historyMap(stageHistory);
  const times = timestampMap(timestamps);
  const trackRef = useRef(null);
  const previousStatus = useRef(status);
  const [justAdvanced, setJustAdvanced] = useState(false);

  useEffect(() => {
    if (!status || previousStatus.current === status) return undefined;
    previousStatus.current = status;
    setJustAdvanced(true);
    const timer = window.setTimeout(() => setJustAdvanced(false), 700);
    return () => window.clearTimeout(timer);
  }, [status]);

  useEffect(() => {
    if (variant !== 'card') return;
    const track = trackRef.current;
    if (!track || track.scrollWidth <= track.clientWidth) return;
    const current = track.querySelector('[aria-current="step"]');
    if (!current) return;
    const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    const left = current.offsetLeft - (track.clientWidth - current.offsetWidth) / 2;
    track.scrollTo({ left: Math.max(0, left), behavior: reduceMotion ? 'auto' : 'smooth' });
  }, [normalized, variant]);

  if (variant === 'card') {
    return (
      <div className={`order-stepper-scroll ${className}`} ref={trackRef}>
        <ol className="order-stepper" aria-label="Order progress">
          {STATUS_FLOW.map((step, index) => {
            const complete = !isCancelled && getStepState(index, currentIndex) === 'completed';
            const current = !isCancelled && getStepState(index, currentIndex) === 'current';
            const spinning = isAnimating(index, currentIndex);
            const flowing = isConnectorAnimating(index, currentIndex);
            const stateClass = complete ? 'is-complete' : current ? 'is-current' : 'is-upcoming';
            const suffix = complete ? 'completed' : current ? 'in progress' : isCancelled ? 'cancelled' : 'upcoming';
            const lineClass = complete ? 'is-complete' : current ? 'is-current' : 'is-upcoming';
            const label = STATUS_UI[step].label;
            return (
              <li
                key={step}
                className={`order-stepper-step ${stateClass} ${index === STATUS_FLOW.length - 1 ? 'is-last' : ''}`}
                aria-current={current ? 'step' : undefined}
              >
                {index < STATUS_FLOW.length - 1 && (
                  <span className={`order-stepper-line ${lineClass} ${flowing ? 'step-line--flowing' : ''}`} aria-hidden="true" />
                )}
                <span className="order-stepper-circle" aria-hidden="true">
                  <span className={spinning ? 'step-icon--spinning' : 'step-icon'}>
                    {complete ? <Check size={14} strokeWidth={3} />
                      : current ? <ShoppingBag size={14} />
                        : index === STATUS_FLOW.length - 1 ? <Flag size={12} />
                          : <span className="order-stepper-dot" />}
                  </span>
                </span>
                <span className="order-stepper-label">
                  {label}
                  <span className="sr-only"> ({suffix})</span>
                </span>
              </li>
            );
          })}
        </ol>
      </div>
    );
  }

  const trackerVariant = variant === 'hero' ? 'is-hero' : variant === 'compact' ? 'is-compact' : '';
  return (
    <div className={`order-tracker ${trackerVariant} ${className}`} data-cancelled={isCancelled || undefined}>
      {isCancelled && (
        <p className="tracker-cancelled" role="status">
          <XCircle size={15} aria-hidden="true" />Order cancelled — progress is stopped.
        </p>
      )}
      <div className="order-tracker-scroll">
        <ol className="tracker-steps" aria-label={isCancelled ? 'Order progress: cancelled' : 'Order progress'}>
          {STATUS_FLOW.map((step, index) => {
            const state = isCancelled ? 'upcoming' : getStepState(index, currentIndex);
            const complete = state === 'completed';
            const current = state === 'current';
            const reached = complete || current;
            const isLast = index === STATUS_FLOW.length - 1;
            const spinning = isAnimating(index, currentIndex);
            const flowing = isConnectorAnimating(index, currentIndex);
            const label = STATUS_UI[step].label;
            const Icon = DETAIL_ICONS[step];
            const suffix = complete ? 'completed' : current ? 'in progress' : isCancelled ? 'cancelled' : 'upcoming';
            const lineClass = complete ? 'is-done' : current ? 'is-active' : 'is-todo';
            const timestamp = reached && !isCancelled ? timestampFor(times[step] ?? history[step]?.changedAt) : null;
            const staffName = showStaffName && reached && !isCancelled ? history[step]?.changedByName : null;

            return (
              <li
                key={step}
                className={`tracker-step ${isLast ? 'is-last' : ''}`}
                aria-current={current ? 'step' : undefined}
              >
                <div className="tracker-row">
                  <span
                    className={`tracker-node is-${isCancelled ? 'future' : state} ${spinning ? 'is-spinning' : ''} ${current && justAdvanced ? 'tracker-stage-pop' : ''}`}
                    aria-hidden="true"
                  >
                    <span className={spinning ? 'step-icon--spinning' : 'step-icon'}>
                      {complete ? <Check size={18} strokeWidth={3} /> : <Icon size={18} />}
                    </span>
                  </span>
                  {!isLast && (
                    <span className={`tracker-line ${lineClass} ${flowing ? 'step-line--flowing' : ''}`} aria-hidden="true" />
                  )}
                </div>

                <div className="tracker-caption">
                  <p className={`tracker-label ${complete || current ? 'is-reached' : 'is-future'} ${current ? 'is-current' : ''}`}>
                    {label}
                    <span className="sr-only"> ({suffix})</span>
                  </p>
                  {timestamp && <p className="tracker-time">{timestamp}</p>}
                  {staffName && <p className="tracker-staff">{staffName}</p>}
                </div>
              </li>
            );
          })}
        </ol>
      </div>
    </div>
  );
}
