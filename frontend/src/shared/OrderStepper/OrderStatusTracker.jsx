/**
 * OrderStatusTracker — the single order-progress stepper used by the customer
 * dashboard, customer order details, staff order details, owner order details,
 * and public tracking pages.
 *
 * Props:
 *   stageHistory   array of { stage, changedAt, changedByName? }
 *   currentStage   string  e.g. "WASHING"
 *   showStaffName  boolean — when false staff names are never rendered
 *   variant        'default' | 'hero' (dark gradient card)
 *   cancelled      boolean — clears every animation and shows a cancelled state
 *
 * The component is purely presentational: it never calls the backend.
 */

import { BadgeCheck, Clock3, Droplets, Inbox, PackageCheck, Shirt, Wind } from 'lucide-react';
import OrderStepper from '@shared/OrderStepper/OrderStepper.jsx';

export const TRACKER_STAGES = ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'];

const STAGE_META = {
  RECEIVED: { label: 'Pending',   Icon: Clock3       },
  WASHING:  { label: 'Washing',   Icon: Droplets     },
  DRYING:   { label: 'Drying',    Icon: Wind         },
  FOLDING:  { label: 'Folding',   Icon: Shirt        },
  READY:    { label: 'Ready',     Icon: PackageCheck },
  CLAIMED:  { label: 'Claimed',   Icon: BadgeCheck   },
};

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

export default function OrderStatusTracker({ stageHistory, currentStage, showStaffName, variant = 'default', cancelled = false, className = '' }) {
  return (
    <OrderStepper
      status={currentStage}
      variant={variant === 'default' ? 'detail' : variant}
      stageHistory={stageHistory}
      showStaffName={showStaffName}
      cancelled={cancelled}
      className={className}
    />
  );
}
