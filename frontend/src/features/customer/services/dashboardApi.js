import api from '@shared/services/api.js';
import { normalizePagedRows } from '@shared/utils/orderPageData.js';
import { pickLatestOrder } from '@features/customer/utils/homeDashboard.js';
import { normalizeOrderStatus } from '@shared/utils/orderStatus.js';

/**
 * The project keeps customer orders behind the existing /api/me/orders contract,
 * so the dashboard summary is derived from the newest page of orders.
 */
export async function fetchCustomerOrders({ signal } = {}) {
  return normalizePagedRows((await api.get('/api/me/orders', { params: { page: 0 }, signal })).data).content;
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
      paymentMethod: latest.paymentMethod || null,
      paymentMethodPreference: latest.paymentMethodPreference || null,
      paymentLinkUrl: latest.paymentLinkUrl || null,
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
