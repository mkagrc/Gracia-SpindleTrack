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
  onOrderStatus = null,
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
      const record = value && typeof value === 'object' ? value : {};
      const stage = record.stage || null;
      const status = record.status || null;
      onStage(orderId, stage);
      onOrderStatus?.(orderId, { stage, status });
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

/**
 * Tracks stage and payment-status transitions from live snapshots.
 * Stage changes notify immediately; payment-status changes are debounced so at
 * most one API refresh runs per second. The first snapshot only seeds state.
 */
export function createOrderStatusChangeTracker({
  onChange,
  paymentDelay = 1000,
  setTimer = setTimeout,
  clearTimer = clearTimeout,
} = {}) {
  let seen = new Map();
  let timer = null;
  let pending = null;

  const dispose = () => {
    if (timer !== null) {
      clearTimer(timer);
      timer = null;
    }
    pending = null;
  };

  return {
    observe(orderId, value) {
      const stage = value?.stage || null;
      const status = value?.status || null;
      if (!stage && !status) return;
      const previous = seen.get(orderId);
      seen.set(orderId, {
        stage: stage ?? previous?.stage ?? null,
        status: status ?? previous?.status ?? null,
      });
      if (!previous) return;
      if (stage && previous.stage !== stage) {
        onChange?.({ orderId, stage, status, reason: 'stage' });
        return;
      }
      if (status && previous.status !== status) {
        pending = { orderId, stage, status, reason: 'payment' };
        if (timer === null) {
          timer = setTimer(() => {
            timer = null;
            const entry = pending;
            pending = null;
            if (entry) onChange?.(entry);
          }, paymentDelay);
        }
      }
    },
    dispose() {
      dispose();
      seen = new Map();
    },
  };
}
