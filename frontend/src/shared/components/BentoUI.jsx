import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, ClipboardList } from 'lucide-react';
import { formatPaymentStatus } from '@shared/utils/formatters.js';
import { billingTypeBadgeLabel } from '@shared/utils/orderPricing.js';
import ClickableOrderRow from '@shared/components/ClickableOrderRow.jsx';

export function PageHeader({ eyebrow, title, description, action, back }) {
  return (
    <div className="mb-7 flex flex-wrap items-end justify-between gap-4">
      <div className="min-w-0">
        {back}
        {eyebrow && <p className="page-eyebrow">{eyebrow}</p>}
        <h1 className={`page-title ${eyebrow ? 'mt-2' : ''}`}>{title}</h1>
        {description && <p className="page-desc mt-2">{description}</p>}
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </div>
  );
}

export function BentoGrid({ children, className = '', label }) {
  return <div className={`bento-grid ${className}`} role={label ? 'list' : undefined} aria-label={label}>{children}</div>;
}

export function Card({ title, action, children, className = '', as: Tag = 'section', ...props }) {
  return (
    <Tag className={`bento-card ${className}`} {...props}>
      {(title || action) && (
        <div className="bento-card-header">
          {title && <h2 className="card-title">{title}</h2>}
          {action}
        </div>
      )}
      {children}
    </Tag>
  );
}

export function HeroCard({ eyebrow, title, value, description, action, children, className = '' }) {
  return (
    <section className={`hero-card bento-col-2 bento-row-2 ${className}`}>
      {eyebrow && <p className="hero-card-eyebrow">{eyebrow}</p>}
      {value !== undefined && value !== null ? (
        <p className="hero-card-value">{value}</p>
      ) : title ? (
        <h2 className="mt-2 text-3xl font-bold leading-tight tracking-tight sm:text-4xl">{title}</h2>
      ) : null}
      {description && <p className="mt-3 max-w-xl text-sm leading-6 text-brand-100">{description}</p>}
      {action && <div className="mt-5">{action}</div>}
      {children}
    </section>
  );
}

export function StatCard({ label, value, caption, to, actionLabel = 'Open', icon: Icon, tone, className = '' }) {
  const dark = tone === 'navy';
  const body = (
    <>
      <div className="flex items-start justify-between gap-3">
        <p className={`stat-label text-xs font-semibold uppercase tracking-wide ${dark ? 'text-brand-100' : 'text-slate-500'}`}>{label}</p>
        {Icon && <span className="stat-icon" aria-hidden="true"><Icon size={18} /></span>}
      </div>
      <p className="stat-value">{value}</p>
      {caption && <p className={`stat-caption mt-2 text-xs leading-5 ${dark ? 'text-brand-100/80' : 'text-slate-500'}`}>{caption}</p>}
      {to && <span className={`mt-3 inline-flex items-center gap-1 text-xs font-semibold ${dark ? 'text-cyan-200' : 'text-brand'}`}>{actionLabel} <ArrowRight size={12} /></span>}
    </>
  );
  const classes = `stat-card interactive-base block ${dark ? 'stat-card-dark' : ''} ${className}`;
  if (to) return <Link to={to} className={classes}>{body}</Link>;
  return <article className={classes}>{body}</article>;
}

export function ListRow({ primary, secondary, meta, status, amount, to, onClick, className = '' }) {
  const body = (
    <>
      <span className="min-w-0">
        <span className="block truncate text-sm font-semibold text-ink">{primary}</span>
        {secondary && <span className="mt-0.5 block truncate text-xs text-slate-500">{secondary}</span>}
        {meta && <span className="mt-1 block text-xs text-slate-400">{meta}</span>}
      </span>
      <span className="flex shrink-0 flex-wrap items-center justify-end gap-2">
        {status}
        {amount && <span className="text-sm font-semibold tabular-nums text-ink">{amount}</span>}
      </span>
    </>
  );
  if (to) return <ClickableOrderRow to={to} className={`list-row ${className}`}>{body}</ClickableOrderRow>;
  if (onClick) return <button type="button" onClick={onClick} className={`list-row ${className}`}>{body}</button>;
  return <div className={`list-row ${className}`}>{body}</div>;
}

const CHIP_TONES = {
  success: 'badge-success',
  warning: 'badge-warning',
  danger: 'badge-danger',
  info: 'badge-info',
  neutral: 'badge-neutral',
  brand: 'badge-brand',
};

const STAGE_TONES = {
  RECEIVED: 'pending',
  WASHING: 'washing',
  DRYING: 'drying',
  FOLDING: 'folding',
  READY: 'ready',
  CLAIMED: 'claimed',
};

const STAGE_LABELS = {
  RECEIVED: 'Pending',
  WASHING: 'Washing',
  DRYING: 'Drying',
  FOLDING: 'Folding',
  READY: 'Ready',
  CLAIMED: 'Claimed',
};

export function StageBadge({ stage, label, className = '' }) {
  const key = String(stage || '').toUpperCase();
  const tone = STAGE_TONES[key] || 'pending';
  return <span className={`stage-badge stage-${tone} ${className}`}>{label || STAGE_LABELS[key] || stage || 'Pending'}</span>;
}

export function PaymentBadge({ status, className = '' }) {
  const key = String(status || '').toUpperCase();
  const tone = key === 'PAID' ? 'paid' : key === 'PENDING' ? 'pending' : 'unpaid';
  return <span className={`stage-badge payment-${tone} ${className}`}>{formatPaymentStatus(status)}</span>;
}

export function BillingTag({ order, className = '' }) {
  const label = billingTypeBadgeLabel(order);
  return label ? <span className={`tag ${className}`}>{label}</span> : null;
}

export function FilterChips({ items, value, onChange, ariaLabel = 'Filters' }) {
  return (
    <div role="group" aria-label={ariaLabel} className="filter-scroll flex flex-nowrap items-center gap-2 overflow-x-auto pb-1">
      {items.map((item) => {
        const active = item.value === value;
        return (
          <button
            key={item.value}
            type="button"
            aria-pressed={active}
            onClick={() => onChange(item.value)}
            className={`filter-chip ${active ? 'is-active' : ''}`}
          >
            {item.label}
            {item.count !== undefined && <span className="filter-chip-count">{item.count}</span>}
          </button>
        );
      })}
    </div>
  );
}

export function CountUp({ value, format = (number) => String(number), className = '', duration = 700, fromZero = false }) {
  const target = Number(value) || 0;
  const [display, setDisplay] = useState(fromZero ? 0 : target);
  const previousRef = useRef(fromZero ? 0 : target);

  useEffect(() => {
    const from = previousRef.current;
    previousRef.current = target;
    if (from === target) { setDisplay(target); return undefined; }
    const reduced = typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (reduced || duration <= 0) { setDisplay(target); return undefined; }
    let frame;
    const started = performance.now();
    const tick = (now) => {
      const progress = Math.min(1, (now - started) / duration);
      const eased = 1 - (1 - progress) ** 3;
      if (progress < 1) {
        setDisplay(from + (target - from) * eased);
        frame = window.requestAnimationFrame(tick);
      } else {
        setDisplay(target);
      }
    };
    frame = window.requestAnimationFrame(tick);
    return () => window.cancelAnimationFrame(frame);
  }, [target, duration]);

  return <span className={`tabular-nums ${className}`}>{format(display)}</span>;
}

export function StatusChip({ tone = 'neutral', children, className = '' }) {
  return <span className={`badge ${CHIP_TONES[tone] || CHIP_TONES.neutral} ${className}`}>{children}</span>;
}

export function EmptyState({ icon: Icon = ClipboardList, title, children, action, className = '' }) {
  return (
    <div className={`empty-state ${className}`}>
      <span className="empty-state-icon"><Icon size={23} aria-hidden="true" /></span>
      <h3 className="mt-4 text-base font-semibold text-ink">{title}</h3>
      {children && <p className="mx-auto mt-2 max-w-md text-sm leading-6 text-slate-500">{children}</p>}
      {action && <div className="mt-5">{action}</div>}
    </div>
  );
}

export function Skeleton({ className = '' }) {
  return <span aria-hidden="true" className={`skeleton block ${className}`} />;
}

export function PillTabs({ items, value, onChange, ariaLabel = 'Sections' }) {
  return (
    <div className="tab-group" role="tablist" aria-label={ariaLabel}>
      {items.map((item) => {
        const active = item.value === value;
        return (
          <button
            key={item.value}
            type="button"
            role="tab"
            aria-selected={active}
            onClick={() => onChange(item.value)}
            className={`tab-pill ${active ? 'is-active' : ''}`}
          >
            {item.label}{item.count !== undefined ? ` (${item.count})` : ''}
          </button>
        );
      })}
    </div>
  );
}
