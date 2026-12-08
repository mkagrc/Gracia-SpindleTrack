import { Link } from 'react-router-dom';
import { Droplets } from 'lucide-react';

export default function Brand({ compact = false, onDark = false, variant }) {
  const linkTone = onDark ? 'text-white focus:ring-cyan-300' : 'text-ink focus:ring-brand-light';
  const markTone = onDark
    ? 'bg-gradient-to-br from-[#22B8CF] to-[#1593A6] text-white shadow-[0_8px_18px_rgba(34,184,207,.3)]'
    : 'brand-mark text-white';
  return (
    <Link to="/" className={`inline-flex items-center gap-3 rounded-xl focus:outline-none focus:ring-4 ${linkTone}`} aria-label="SpindleTrack home">
      <span className={`grid h-9 w-9 shrink-0 place-items-center rounded-[10px] ${markTone}`}>
        <Droplets size={20} aria-hidden="true" />
      </span>
      <span className="brand-copy">
        <span className="block text-base font-bold tracking-tight font-display">SpindleTrack</span>
        {!compact && <span className={`block text-[10px] font-semibold uppercase tracking-[0.12em] ${onDark ? 'text-cyan-300' : 'text-slate-400'}`}>Laundry operations</span>}
      </span>
    </Link>
  );
}
