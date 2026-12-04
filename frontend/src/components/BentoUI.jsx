import { Link } from 'react-router-dom';
import { ArrowRight, ClipboardList } from 'lucide-react';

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

export function StatCard({ label, value, caption, to, actionLabel = 'Open', className = '' }) {
  const body = (
    <>
      <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</p>
      <p className="stat-value">{value}</p>
      {caption && <p className="mt-2 text-xs leading-5 text-slate-500">{caption}</p>}
      {to && <span className="mt-3 inline-flex items-center gap-1 text-xs font-semibold text-brand">{actionLabel} <ArrowRight size={12} /></span>}
    </>
  );
  if (to) return <Link to={to} className={`stat-card interactive-base block ${className}`}>{body}</Link>;
  return <article className={`stat-card ${className}`}>{body}</article>;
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
  if (to) return <Link to={to} className={`list-row ${className}`}>{body}</Link>;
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
