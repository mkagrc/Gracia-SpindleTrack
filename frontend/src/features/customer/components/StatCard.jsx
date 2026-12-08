import Skeleton from '@shared/components/Skeleton.jsx';
import { compactCount } from '@shared/utils/format.js';

export default function StatCard({ icon: Icon, tone = 'blue', value = 0, label, loading = false }) {
  const display = compactCount(value);
  return (
    <div className="customer-stat-card" aria-label={loading ? `Loading ${label.toLowerCase()}` : `${display} ${label.toLowerCase()}`}>
      <span className={`customer-stat-icon is-${tone}`} aria-hidden="true">
        <Icon size={20} />
      </span>
      <span className="customer-stat-copy">
        {loading
          ? <Skeleton width={34} height={22} radius={6} />
          : <span className="customer-stat-value">{display}</span>}
        <span className="customer-stat-label">{label}</span>
      </span>
    </div>
  );
}
