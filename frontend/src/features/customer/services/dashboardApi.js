import api from '@shared/services/api.js';
import { normalizePagedRows } from '@shared/utils/orderPageData.js';
import { pickLatestOrder } from '@features/customer/utils/homeDashboard.js';
import { normalizeOrderStatus } from '@shared/utils/orderStatus.js';

/**
 * The project keeps customer orders behind the existing /api/me/orders contract,
 * so the dashboard summary is derived from the full order list.
 */
export async function fetchCustomerOrders({ signal } = {}) {
  const first = normalizePagedRows((await api.get('/api/me/orders', { params: { page: 0 }, signal })).data);
  const totalPages = Math.max(1, first.totalPages || 1);
  if (totalPages === 1) return first.content;
  const rest = await Promise.all(Array.from({ length: totalPages - 1 }, (_, index) => (
    api.get('/api/me/orders', { params: { page: index + 1 }, signal })
      .then(({ data }) => normalizePagedRows(data).content)
  )));
  return first.content.concat(...rest);
}

export function buildDashboardData(orders, username = '') {
  const rows = Array.isArray(orders) ? orders : [];
  const latest = pickLatestOrder(rows);
  return {
    username: username.trim(),
    role: 'CUSTOMER',
    activeCount: rows.filter((order) => order?.stage && order.stage !== 'CLAIMED' && order.stage !== 'CANCELLED').length,
    readyCount: rows.filter((order) => order?.stage === 'READY').length,
    latestOrder: latest ? {
      id: latest.id,
      code: latest.orderCode,
      status: normalizeOrderStatus(latest.stage),
      total: Number(latest.totalPrice) || 0,
      paymentStatus: latest.paymentStatus || 'UNPAID',
      shopName: latest.shopName || 'Laundry shop',
      branchName: latest.serviceName || 'Laundry service',
      createdAt: latest.createdAt || null,
    } : null,
    orders: rows,
  };
}

export async function fetchCustomerDashboard({ username, signal } = {}) {
  return buildDashboardData(await fetchCustomerOrders({ signal }), username);
}
