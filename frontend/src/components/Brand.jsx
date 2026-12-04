import { Link } from 'react-router-dom';
import { Droplets } from 'lucide-react';

export default function Brand({ compact = false, onDark = false }) {
  const linkTone = onDark ? 'text-white focus:ring-gold' : 'text-ink focus:ring-brand-light';
  const markTone = onDark ? 'bg-white text-brand-950 ring-1 ring-gold/70' : 'brand-mark text-white';
  return (
    <Link to="/" className={`inline-flex items-center gap-3 rounded-xl focus:outline-none focus:ring-4 ${linkTone}`} aria-label="SpindleTrack home">
      <span className={`grid h-10 w-10 shrink-0 place-items-center rounded-2xl shadow-sm ${markTone}`}>
        <Droplets size={22} aria-hidden="true" />
      </span>
      <span className="brand-copy">
        <span className="block text-base font-bold tracking-tight">SpindleTrack</span>
        {!compact && <span className={`block text-[10px] font-semibold uppercase tracking-[0.18em] ${onDark ? 'text-slate-300' : 'text-slate-400'}`}>Laundry operations</span>}
      </span>
    </Link>
  );
}
