export const WALK_IN_STAGES = ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'];

export const WALK_IN_STAGE_LABELS = {
  RECEIVED: 'Pending',
  WASHING: 'Washing',
  DRYING: 'Drying',
  FOLDING: 'Folding',
  READY: 'Ready',
  CLAIMED: 'Claimed',
};

const stepTimeFormatter = new Intl.DateTimeFormat('en-PH', {
  timeZone: 'Asia/Manila',
  month: 'short',
  day: 'numeric',
});

function normalizeStage(stage) {
  return String(stage || '').trim().toUpperCase();
}

export function walkInStepIndex(stage) {
  return WALK_IN_STAGES.indexOf(normalizeStage(stage));
}

export function walkInProgressPercent(stage) {
  const index = walkInStepIndex(stage);
  if (index < 0) return 0;
  return Math.round((index / (WALK_IN_STAGES.length - 1)) * 100);
}

export function walkInStageLabel(stage) {
  return WALK_IN_STAGE_LABELS[normalizeStage(stage)] || 'Pending';
}

export function walkInHeadline(stage) {
  const key = normalizeStage(stage);
  if (key === 'READY') return 'Ready for pickup';
  if (WALK_IN_STAGE_LABELS[key]) return WALK_IN_STAGE_LABELS[key];
  return 'Pending';
}

export function walkInStepTime(value) {
  if (!value) return '';
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? '' : stepTimeFormatter.format(parsed);
}

export function shouldPoll(order, tabHidden) {
  if (tabHidden || !order) return false;
  const stage = normalizeStage(order.currentStage || order.stage);
  return Boolean(stage) && stage !== 'CLAIMED' && stage !== 'CANCELLED';
}

export function pickActiveShops(shops, limit = 3) {
  const seen = new Set();
  const picked = [];
  for (const shop of Array.isArray(shops) ? shops : []) {
    if (picked.length >= limit) break;
    if (!shop || typeof shop !== 'object' || shop.active === false) continue;
    const name = typeof shop.name === 'string' ? shop.name.trim() : '';
    if (!name) continue;
    const key = shop.shopId || shop.id || name;
    if (seen.has(key)) continue;
    seen.add(key);
    picked.push(shop);
  }
  return picked;
}
