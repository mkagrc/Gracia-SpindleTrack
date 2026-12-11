const baseOrder = {
  id: '20',
  code: 'O-000020',
  total: 877,
  paymentStatus: 'UNPAID',
  shopName: 'Laba Laba',
  branchName: 'Executive Steam Press & Laundry',
  createdAt: '2026-12-05T10:15:00Z',
};

export const mockDashboard = {
  username: 'johnryanperpetua885',
  role: 'CUSTOMER',
  activeCount: 3,
  readyCount: 2,
  latestOrder: { ...baseOrder, status: 'READY' },
};

export const mockStatusSamples = [
  'PENDING',
  'WASHING',
  'DRYING',
  'FOLDING',
  'READY',
  'CLAIMED',
  'CANCELLED',
].map((status) => ({
  ...mockDashboard,
  latestOrder: {
    ...baseOrder,
    status,
    paymentStatus: status === 'CLAIMED' ? 'PAID' : 'UNPAID',
  },
}));

export const mockEmptyDashboard = {
  username: 'johnryanperpetua885',
  role: 'CUSTOMER',
  activeCount: 0,
  readyCount: 0,
  latestOrder: null,
};
