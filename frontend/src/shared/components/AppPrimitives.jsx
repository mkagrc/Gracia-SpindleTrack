import { lazy, Suspense } from 'react';
import { LoaderCircle } from 'lucide-react';
import api from '@shared/services/api.js';
import { formatDate, formatDateTime } from '@shared/utils/formatters.js';
import { CEBU_MUNICIPALITIES } from '@shared/utils/cebuMunicipalities.js';

const ShopLocationPickerLazy = lazy(() => import('@shared/components/ShopLocationPicker.jsx'));

export function LocationPickerWrapper(props) {
  return (
    <Suspense fallback={<div className="flex h-[340px] items-center justify-center rounded-xl bg-slate-50 text-sm text-slate-400">Loading map…</div>}>
      <ShopLocationPickerLazy {...props} />
    </Suspense>
  );
}

export const ROLE_HOME = { PLATFORM_ADMIN: '/admin', OWNER: '/owner', STAFF: '/staff', CUSTOMER: '/customer/orders' };
export const ROLE_LABEL = { PLATFORM_ADMIN: 'Platform Admin', OWNER: 'Owner', STAFF: 'Staff', CUSTOMER: 'Customer' };
export const TERMS_VERSION = '2026-12-08';

export function homeFor(session) { return ROLE_HOME[session?.role] || '/'; }
export function humanRole(role) { return ROLE_LABEL[role] || role?.replaceAll('_', ' ') || 'Account'; }
export function dateLabel(value) { return formatDate(value); }
export function lastSeenLabel(value) {
  if (value === null || value === undefined || value === '') return 'No presence recorded';
  const formatted = formatDateTime(Number(value));
  return formatted === '—' ? 'No presence recorded' : formatted;
}
export function prettyStatus(value) { return (value || 'UNKNOWN').replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase()); }
export function initialsOf(value) { return String(value || '').split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0].toUpperCase()).join('') || 'ST'; }

export function LoadingState({ label = 'Loading…', compact = false }) {
  return <div className={`flex items-center justify-center gap-3 text-sm text-slate-500 ${compact ? 'py-8' : 'min-h-64 flex-1'}`} role="status"><LoaderCircle size={20} className="animate-spin text-brand" aria-hidden="true" />{label}</div>;
}

export function ErrorBanner({ error, onRetry }) {
  if (!error) return null;
  return <div role="alert" className="flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"><span>{error}</span>{onRetry && <button type="button" onClick={onRetry} className="font-semibold underline underline-offset-2">Try again</button>}</div>;
}

export function StatusPill({ status, userFacing = false }) {
  const kind = status === 'ACTIVE' ? 'badge-success' : status === 'PENDING' ? 'badge-warning' : status === 'CHANGES_REQUESTED' ? 'badge-warning' : status === 'REJECTED' || status === 'DEACTIVATED' ? 'badge-danger' : 'badge-neutral';
  return <span className={`badge ${kind}`}>{userFacing && status === 'DEACTIVATED' ? 'Suspended' : prettyStatus(status)}</span>;
}

export function TextField({ label, value, onChange, ...props }) {
  return <label className="field-label">{label}<input value={value} onChange={onChange} {...props} className="field-input mt-1.5" /></label>;
}

export function TextAreaField({ label, value, onChange, ...props }) {
  return <label className="field-label">{label}<textarea value={value} onChange={onChange} {...props} className="field-textarea mt-1.5" /></label>;
}

export function MunicipalityFields({ municipality, province, onMunicipalityChange, onProvinceChange, required = true }) {
  const options = municipality && !CEBU_MUNICIPALITIES.includes(municipality)
    ? [municipality, ...CEBU_MUNICIPALITIES]
    : CEBU_MUNICIPALITIES;
  return (
    <div className="grid gap-4 sm:grid-cols-2">
      <label className="field-label">
        Municipality / City
        <select
          value={municipality}
          onChange={onMunicipalityChange}
          required={required}
          className="field-input mt-1.5"
        >
          <option value="">Select municipality…</option>
          {options.map((name) => <option key={name} value={name}>{name}</option>)}
        </select>
      </label>
      <TextField
        label="Province"
        maxLength={160}
        placeholder="e.g. Cebu"
        value={province}
        onChange={onProvinceChange}
      />
    </div>
  );
}

export const DOCUMENT_SLOTS = [
  { value: 'VALID_ID', label: 'Valid government ID', required: true, hint: 'Passport, driver’s license, UMID, or national ID.' },
  { value: 'BUSINESS_PERMIT', label: "Business permit / Mayor's permit", required: true, hint: 'Current permit for the shop’s registered address.' },
  { value: 'DTI_SEC', label: 'DTI or SEC registration', required: false, hint: 'Business name registration for sole proprietors or corporations.' },
  { value: 'BIR_2303', label: 'BIR Certificate of Registration 2303', required: false, hint: 'Current BIR Form 2303.' },
  { value: 'SHOP_PHOTO_OR_ADDRESS', label: 'Shop photo or proof of address', required: false, hint: 'A clear photo of the storefront or a document showing the address.' },
];

export const REQUIRED_DOCUMENT_TYPES = DOCUMENT_SLOTS.filter((slot) => slot.required).map((slot) => slot.value);

export function documentTypeLabel(value) {
  return DOCUMENT_SLOTS.find((slot) => slot.value === value)?.label || 'Unlabeled';
}

export function historyActionLabel(action) {
  return {
    SUBMITTED: 'Application submitted',
    RESUBMITTED: 'Resubmitted for review',
    APPROVED: 'Approved',
    REJECTED: 'Rejected',
    CHANGES_REQUESTED: 'Changes requested',
    WITHDRAWN: 'Application withdrawn',
    REACTIVATED: 'Reactivated',
    DEACTIVATED: 'Deactivated',
    DOCUMENT_REPLACED: 'Document replaced',
    REAPPLIED: 'New application started',
  }[action] || action;
}

export function ReviewHistory({ entries, showActor = false }) {
  if (!entries?.length) return <p className="py-4 text-sm text-slate-500">No review activity has been recorded yet.</p>;
  return (
    <ol className="mt-4 divide-y divide-line/70">
      {entries.map((entry) => (
        <li key={entry.id} className="flex items-start gap-3 py-3">
          <span className={`mt-1 h-2.5 w-2.5 shrink-0 rounded-full ${entry.action === 'REJECTED' ? 'bg-rose-500' : entry.action === 'CHANGES_REQUESTED' ? 'bg-amber-500' : entry.action === 'APPROVED' || entry.action === 'REACTIVATED' ? 'bg-emerald-500' : 'bg-cyan-500'}`} aria-hidden="true" />
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <p className="text-sm font-semibold text-ink">{historyActionLabel(entry.action)}</p>
              <p className="text-xs text-slate-500">{dateLabel(entry.actedAt)}</p>
            </div>
            {entry.reason && <p className="mt-1 text-xs leading-5 text-slate-600">{entry.reason}</p>}
            {showActor && entry.actedBy && <p className="mt-0.5 text-[11px] text-slate-400">By {entry.actedBy}</p>}
          </div>
        </li>
      ))}
    </ol>
  );
}

export async function openPrivateDocument(document) {
  const { data } = await api.get(`/api/shops/documents/${document.id}`, { responseType: 'blob' });
  const localUrl = URL.createObjectURL(data); const link = window.document.createElement('a');
  link.href = localUrl; link.download = document.originalFilename || 'verification-document';
  window.document.body.appendChild(link); link.click(); link.remove(); window.setTimeout(() => URL.revokeObjectURL(localUrl), 1500);
}
