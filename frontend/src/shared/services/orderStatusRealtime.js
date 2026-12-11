/**
 * Live order stage helpers.
 *
 * Realtime Database holds only the tiny orderStatus/{orderId} mirror written by
 * the backend. The API stays the source of truth; these helpers only override
 * the stage while a node exists and never listen to the whole tree.
 */

export const ORDER_STATUS_NODE = 'orderStatus';

export function orderStatusNodePath(orderId) {
  const id = String(orderId ?? '').trim();
  return id ? `${ORDER_STATUS_NODE}/${id}` : '';
}

/** Stage from the live node when present, otherwise the API stage. */
export function liveStageOrApi(order, liveStages) {
  if (!order) return null;
  const live = liveStages && order.id && Object.prototype.hasOwnProperty.call(liveStages, order.id)
    ? liveStages[order.id]
    : null;
  return live || order.stage;
}

/** Copies live stages onto API rows without mutating the originals. */
export function applyLiveStages(rows, liveStages) {
  const list = Array.isArray(rows) ? rows : [];
  if (!liveStages || !Object.keys(liveStages).length) return list;
  return list.map((order) => {
    const stage = liveStageOrApi(order, liveStages);
    return stage === order?.stage ? order : { ...order, stage };
  });
}

/**
 * One listener per visible order id. Returns a cleanup that unsubscribes all of
 * them. Missing nodes, ids, or an unconfigured database simply report nothing.
 */
export function subscribeOrderStatuses({
  orderIds = [],
  database = null,
  onStage = () => {},
  onError = () => {},
  ref,
  subscribe,
} = {}) {
  if (!database || typeof ref !== 'function' || typeof subscribe !== 'function') return () => {};
  const unique = [...new Set(
    (Array.isArray(orderIds) ? orderIds : []).map((id) => String(id ?? '').trim()).filter(Boolean),
  )];
  const unsubscribers = unique.map((orderId) => subscribe(
    ref(database, orderStatusNodePath(orderId)),
    (snapshot) => {
      const value = typeof snapshot?.val === 'function' ? snapshot.val() : snapshot;
      onStage(orderId, value && typeof value === 'object' ? value.stage || null : null);
    },
    (error) => onError(orderId, error),
  ));
  return () => {
    unsubscribers.forEach((unsubscribe) => {
      try {
        unsubscribe?.();
      } catch {
        /* A failed unsubscribe must not block the rest of the cleanup. */
      }
    });
  };
}
