/**
 * OrderStatusTracker — shared horizontal stepper used by owner, staff,
 * customer, and public tracking pages.
 *
 * Props:
 *   stageHistory   array of { stage, changedAt, changedByName? }
 *   currentStage   string  e.g. "WASHING"
 *   showStaffName  boolean — when false staff names are never rendered
 *
 * The component is purely presentational: it never calls the backend.
 */

import { useEffect, useRef, useState } from 'react';
import { BadgeCheck, Clock3, Droplets, Inbox, PackageCheck, Shirt, Wind } from 'lucide-react';

export const TRACKER_STAGES = ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'];

const STAGE_META = {
  RECEIVED: { label: 'Pending',   Icon: Clock3       },
  WASHING:  { label: 'Washing',   Icon: Droplets     },
  DRYING:   { label: 'Drying',    Icon: Wind         },
  FOLDING:  { label: 'Folding',   Icon: Shirt        },
  READY:    { label: 'Ready',     Icon: PackageCheck },
  CLAIMED:  { label: 'Claimed',   Icon: BadgeCheck   },
};

const STAGE_TONE = {
  RECEIVED: 'pending',
  WASHING: 'progress',
  DRYING: 'progress',
  FOLDING: 'progress',
  READY: 'ready',
  CLAIMED: 'claimed',
};

const TONE_VISUAL = {
  pending: {
    circle: 'bg-amber-100 text-amber-800 ring-2 ring-amber-500 ring-offset-2',
    connector: 'bg-amber-400',
    bar: 'bg-amber-500',
    text: 'text-amber-800',
    badge: 'badge-warning',
  },
  progress: {
    circle: 'bg-sky-100 text-sky-800 ring-2 ring-sky-500 ring-offset-2',
    connector: 'bg-sky-500',
    bar: 'bg-sky-500',
    text: 'text-sky-800',
    badge: 'badge-info',
  },
  ready: {
    circle: 'bg-emerald-100 text-emerald-800 ring-2 ring-emerald-500 ring-offset-2',
    connector: 'bg-emerald-500',
    bar: 'bg-emerald-500',
    text: 'text-emerald-800',
    badge: 'badge-success',
  },
  claimed: {
    circle: 'bg-slate-200 text-slate-700 ring-2 ring-slate-500 ring-offset-2',
    connector: 'bg-slate-400',
    bar: 'bg-slate-500',
    text: 'text-slate-700',
    badge: 'badge-neutral',
  },
};

export function stageVisual(stage) {
  return TONE_VISUAL[STAGE_TONE[stage]] || TONE_VISUAL.claimed;
}

export function stageBadgeClass(stage) {
  return stageVisual(stage).badge;
}

export function stageDisplayLabel(stage) {
  const meta = STAGE_META[stage];
  if (meta) return meta.label;
  return (stage || 'UNKNOWN').replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase());
}

/**
 * Pure helper — maps raw history + currentStage into per-step display data.
 * Exported so it can be unit-tested without rendering.
 *
 * Returns an array of:
 *   { stage, label, Icon, state: 'completed'|'current'|'future',
 *     timestamp: string|null, staffName: string|null }
 */
export function mapStageSteps(stageHistory, currentStage, showStaffName) {
  const activeIndex = TRACKER_STAGES.indexOf(currentStage);
  const historyMap = {};
  for (const event of (Array.isArray(stageHistory) ? stageHistory : [])) {
    if (event && event.stage) historyMap[event.stage] = event;
  }

  return TRACKER_STAGES.map((stage, index) => {
    const meta  = STAGE_META[stage] || { label: stageDisplayLabel(stage), Icon: Inbox };
    const event = historyMap[stage];

    let state;
    if (activeIndex < 0) {
      state = 'future';
    } else if (index < activeIndex) {
      state = 'completed';
    } else if (index === activeIndex) {
      state = 'current';
    } else {
      state = 'future';
    }

    const timestamp  = event?.changedAt ?? null;
    const staffName  = showStaffName && event?.changedByName ? event.changedByName : null;

    return { stage, label: meta.label, Icon: meta.Icon, state, timestamp, staffName };
  });
}

import { formatDateTime } from '../formatters.js';

const dateTime = (value) => {
  if (!value) return null;
  const formatted = formatDateTime(value);
  return formatted === '—' ? null : formatted;
};

export default function OrderStatusTracker({ stageHistory, currentStage, showStaffName }) {
  const steps = mapStageSteps(stageHistory, currentStage, showStaffName);
  const [animatedStage, setAnimatedStage] = useState(null);
  const previousStage = useRef(currentStage);

  useEffect(() => {
    if (!currentStage) return undefined;
    if (previousStage.current === currentStage) return undefined;
    previousStage.current = currentStage;
    setAnimatedStage(currentStage);
    const timer = window.setTimeout(() => setAnimatedStage(null), 700);
    return () => window.clearTimeout(timer);
  }, [currentStage]);

  return (
    <div className="w-full overflow-x-auto">
      <ol
        className="flex min-w-[520px] items-start gap-0"
        aria-label="Order status"
      >
        {steps.map((step, index) => {
          const { stage, label, Icon, state, timestamp, staffName } = step;
          const isLast     = index === steps.length - 1;
          const completed  = state === 'completed';
          const current    = state === 'current';
          const reached    = completed || current;

          const visual = stageVisual(stage);
          const circleClass = reached
            ? visual.circle
            : 'border-2 border-slate-200 bg-white text-slate-400';

          const labelClass = current
            ? `font-semibold ${visual.text}`
            : reached
              ? 'text-slate-700'
              : 'text-slate-400';

          const ariaLabel = `${label}, ${state}`;

          return (
            <li
              key={stage}
              className="flex flex-1 flex-col items-center"
              aria-label={ariaLabel}
              aria-current={current ? 'step' : undefined}
            >
              {/* Row: circle + connector */}
              <div className="flex w-full items-center">
                {/* Circle */}
                <div className="flex flex-col items-center">
                  <span
                    className={`grid h-9 w-9 place-items-center rounded-full ${circleClass} transition-colors ${current && animatedStage === stage ? 'tracker-stage-pop' : ''}`}
                    aria-hidden="true"
                  >
                    <Icon size={18} />
                  </span>
                </div>

                {/* Connector line to next step */}
                {!isLast && (
                  <span
                    className={`h-0.5 flex-1 transition-colors duration-500 ${completed ? visual.connector : 'bg-slate-200'}`}
                    aria-hidden="true"
                  />
                )}
              </div>

              {/* Label + timestamp under the circle */}
              <div className="mt-2 w-full max-w-[80px] text-center">
                <p className={`text-[11px] leading-tight ${labelClass}`}>{label}</p>
                {timestamp && (
                  <p className="mt-0.5 text-[10px] leading-tight text-slate-500">
                    {dateTime(timestamp)}
                  </p>
                )}
                {staffName && (
                  <p className="mt-0.5 text-[10px] leading-tight text-slate-400">{staffName}</p>
                )}
              </div>
            </li>
          );
        })}
      </ol>
    </div>
  );
}
