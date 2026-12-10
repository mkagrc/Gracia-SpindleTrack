import api from '@shared/services/api.js';

export async function getMyAccountRequest() {
  const { data } = await api.get('/api/me/account-requests');
  return data || null;
}

export async function submitAccountRequest({ type, reason }) {
  const { data } = await api.post('/api/me/account-requests', { type, reason: reason || null });
  return data;
}

export async function listAccountRequests() {
  const { data } = await api.get('/api/admin/account-requests');
  return Array.isArray(data) ? data : [];
}

export async function listDeactivatedAccounts() {
  const { data } = await api.get('/api/admin/account-requests/deactivated');
  return Array.isArray(data) ? data : [];
}

export async function approveAccountRequest(userId) {
  const { data } = await api.post(`/api/admin/account-requests/${userId}/approve`);
  return data;
}

export async function rejectAccountRequest(userId, reason) {
  const { data } = await api.post(`/api/admin/account-requests/${userId}/reject`, { reason: reason || null });
  return data;
}

export async function reactivateAccount(userId) {
  await api.post(`/api/admin/account-requests/deactivated/${userId}/reactivate`);
}
