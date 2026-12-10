import StatCard from '@features/customer/components/StatCard.jsx';
import { ACTIVE_ORDERS_ICON, READY_FOR_PICKUP_ICON } from '@features/customer/utils/statIcons.js';
import Skeleton from '@shared/components/Skeleton.jsx';

export default function HeroBand({ username = '', activeCount = 0, readyCount = 0, loading = false }) {
  const name = username.trim() || 'there';
  return (
    <section className="customer-hero-band" aria-labelledby="customer-welcome">
      <div className="customer-hero-inner">
        <div className="customer-hero-copy">
          <p className="customer-hero-eyebrow">Customer workspace</p>
          <h1 id="customer-welcome">Welcome back, {name}.</h1>
          <p className="customer-hero-subtext">Here is where your laundry stands today.</p>
        </div>
        <div className="customer-stat-row">
          <StatCard icon={ACTIVE_ORDERS_ICON} tone="blue" value={activeCount} label="Active orders" loading={loading} />
          <StatCard icon={READY_FOR_PICKUP_ICON} tone="teal" value={readyCount} label="Ready for pickup" loading={loading} />
        </div>
      </div>
    </section>
  );
}

export function HeroBandSkeleton() {
  return (
    <section className="customer-hero-band" aria-hidden="true">
      <div className="customer-hero-inner">
        <div className="customer-hero-copy">
          <Skeleton width={146} height={10} />
          <Skeleton width="min(320px, 70vw)" height={34} style={{ marginTop: 12 }} />
          <Skeleton width={220} height={13} style={{ marginTop: 10 }} />
        </div>
        <div className="customer-stat-row">
          <div className="customer-stat-card"><Skeleton width={40} height={40} radius={10} /><div><Skeleton width={34} height={22} /><Skeleton width={78} height={10} style={{ marginTop: 6 }} /></div></div>
          <div className="customer-stat-card"><Skeleton width={40} height={40} radius={10} /><div><Skeleton width={34} height={22} /><Skeleton width={90} height={10} style={{ marginTop: 6 }} /></div></div>
        </div>
      </div>
    </section>
  );
}
