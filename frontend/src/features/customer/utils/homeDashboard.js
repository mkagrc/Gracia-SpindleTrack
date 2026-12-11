import { searchShops } from '../../../shared/services/publicShopDirectory.js';

export const SERVED_DIRECTORY_PAGE_SIZE = 20;
const MAX_DIRECTORY_PAGES = 5;

export const HOME_STAGE_LABELS = {
  RECEIVED: 'Pending',
  WASHING: 'Washing',
  DRYING: 'Drying',
  FOLDING: 'Folding',
  READY: 'Ready',
  CLAIMED: 'Claimed',
};

const HOME_STAGES = Object.keys(HOME_STAGE_LABELS);

export function stageStepIndex(stage) {
  return HOME_STAGES.indexOf(stage);
}

export function stageHeadline(stage) {
  if (stage === 'READY') return 'Ready for pickup';
  if (HOME_STAGE_LABELS[stage]) return HOME_STAGE_LABELS[stage];
  if (!stage) return 'Pending';
  return String(stage).replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase());
}

function createdTime(order) {
  const parsed = Date.parse(order?.createdAt);
  return Number.isFinite(parsed) ? parsed : 0;
}

function newestOf(orders) {
  return orders.reduce((best, order) => (createdTime(order) >= createdTime(best) ? order : best), orders[0]);
}

export function pickLatestOrder(orders) {
  const list = (Array.isArray(orders) ? orders : []).filter((order) => order && typeof order === 'object');
  if (!list.length) return null;
  const open = list.filter((order) => order.stage !== 'CLAIMED');
  return open.length ? newestOf(open) : newestOf(list);
}

export function summarizeCounts(orders) {
  const list = Array.isArray(orders) ? orders : [];
  return {
    active: list.filter((order) => order && order.stage && order.stage !== 'CLAIMED').length,
    ready: list.filter((order) => order && order.stage === 'READY').length,
  };
}

export function distinctServedMunicipalities(shops) {
  const seen = new Set();
  for (const shop of Array.isArray(shops) ? shops : []) {
    if (!shop || typeof shop !== 'object' || shop.active === false) continue;
    const name = typeof shop.municipality === 'string' ? shop.municipality.trim() : '';
    if (name) seen.add(name);
  }
  const list = [...seen].sort((a, b) => a.localeCompare(b));
  return list.length >= 2 ? list : null;
}

export async function loadServedMunicipalities({ maxPages = MAX_DIRECTORY_PAGES } = {}) {
  const shops = [];
  for (let page = 0; page < maxPages; page += 1) {
    const batch = await searchShops({ page });
    if (!Array.isArray(batch)) break;
    shops.push(...batch);
    if (batch.length < SERVED_DIRECTORY_PAGE_SIZE) break;
  }
  return distinctServedMunicipalities(shops);
}
