import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  AlertTriangle, ArrowLeft, ArrowRight, Building2, Check, Clock3, Download,
  FileCheck2, FileText, LoaderCircle, MapPin, Phone, ShieldCheck, Store, Upload,
} from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import { Card, EmptyState, PageHeader as PageHeading } from '@shared/components/BentoUI.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import { DEFAULT_PROVINCE } from '@shared/utils/cebuMunicipalities.js';
import { BUSINESS_TYPES, businessTypeLabel, isSupportedBusinessType } from '@features/welcome/utils/shopBusinessTypes.js';
import {
  dateLabel, DOCUMENT_SLOTS, documentTypeLabel, ErrorBanner, homeFor, LoadingState,
  LocationPickerWrapper, MunicipalityFields, openPrivateDocument, REQUIRED_DOCUMENT_TYPES,
  ReviewHistory, StatusPill, TERMS_VERSION, TextAreaField, TextField,
} from '@shared/components/AppPrimitives.jsx';

const FILE_LIMIT = 5 * 1024 * 1024;
const ACCEPTED_MIME = new Set(['image/jpeg', 'image/png', 'application/pdf']);
const ACCEPTED_EXT = /\.(jpe?g|png|pdf)$/i;

function validateFiles(files, currentCount = 0) {
  if (files.length < 1) return 'Choose at least one JPG, PNG, or PDF file.';
  if (currentCount + files.length > 5) return 'A registration can have no more than five documents total.';
  for (const file of files) {
    if (file.size > FILE_LIMIT) return `${file.name} is larger than 5 MB.`;
    const extOk = ACCEPTED_EXT.test(file.name);
    const mimeOk = !file.type || ACCEPTED_MIME.has(file.type);
    if (!extOk || !mimeOk) return `${file.name} is not a supported JPG, PNG, or PDF file.`;
  }
  return '';
}

function DocumentSlots({ documents, existingDocuments = [], onSelect, onClear }) {
  const existingTypes = new Set(existingDocuments.map((doc) => doc.documentType));
  const attached = new Map(documents.map((item) => [item.type, item.file]));
  const total = existingDocuments.length + documents.length;
  return (
    <div className="space-y-3">
      {DOCUMENT_SLOTS.map((slot) => {
        const file = attached.get(slot.value);
        const onFile = existingTypes.has(slot.value);
        const inputId = `document-slot-${slot.value}`;
        return (
          <div key={slot.value} className={`rounded-2xl border px-4 py-3 ${onFile || file ? 'border-emerald-200 bg-emerald-50/40' : 'border-slate-200'}`}>
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div className="min-w-0">
                <p className="text-sm font-semibold text-ink">{slot.label}{slot.required && <span className="text-rose-600"> *</span>}</p>
                <p className="mt-0.5 text-xs leading-5 text-slate-500">{slot.hint}</p>
              </div>
              <span className={`inline-flex min-h-6 shrink-0 items-center rounded-full px-2.5 text-[11px] font-bold ${onFile ? 'bg-emerald-100 text-emerald-800' : file ? 'bg-cyan-50 text-cyan-700' : 'bg-slate-100 text-slate-500'}`}>
                {onFile ? 'On file' : file ? 'Ready' : slot.required ? 'Required' : 'Optional'}
              </span>
            </div>
            {onFile ? (
              <p className="mt-2 text-xs text-slate-500">Already attached. Use Replace in the document list to change this file.</p>
            ) : (
              <div className="mt-3 flex flex-wrap items-center gap-2">
                <label htmlFor={inputId} className="inline-flex min-h-9 cursor-pointer items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 text-xs font-semibold text-slate-700 hover:bg-slate-50">
                  <Upload size={14} className="text-brand" />{file ? 'Choose another file' : 'Choose file'}
                </label>
                <input id={inputId} type="file" accept=".jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf" className="sr-only" onChange={(event) => { const picked = event.target.files?.[0]; if (picked) onSelect(slot.value, picked); event.target.value = ''; }} />
                {file && <><span className="min-w-0 truncate text-xs text-slate-600">{file.name}</span><button type="button" onClick={() => onClear(slot.value)} className="text-xs font-semibold text-rose-700 hover:underline">Remove</button></>}
              </div>
            )}
            {(onFile || file) && <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-white"><span className="block h-full rounded-full bg-gradient-to-r from-[#22B8CF] to-[#0891B2]" style={{ width: '100%' }} /></div>}
          </div>
        );
      })}
      <p className="text-xs leading-5 text-slate-500">{total}/5 documents attached. Choose one JPG, PNG, or PDF per labeled slot, up to 5 MB each.</p>
    </div>
  );
}

const REGISTRATION_STEPS = [
  { key: 'business', label: 'Business' },
  { key: 'contact', label: 'Contact' },
  { key: 'location', label: 'Location' },
  { key: 'owner', label: 'Owner' },
  { key: 'documents', label: 'Documents' },
  { key: 'review', label: 'Review' },
];
const REGISTRATION_DRAFT_KEY = 'spindletrack.shopRegistrationDraft.v2';
const CONTACT_NUMBER_PATTERN = /^[0-9+() .-]{7,32}$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function blankRegistrationForm(name = '', email = '') {
  return {
    shopName: '', businessType: '', description: '', contactNumber: '', businessEmail: email || '',
    address: '', municipality: '', province: DEFAULT_PROVINCE, latitude: '', longitude: '',
    ownerFullName: name || '', acceptedTerms: false,
  };
}
function loadRegistrationDraft() {
  try {
    const raw = window.localStorage.getItem(REGISTRATION_DRAFT_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' ? parsed : null;
  } catch { return null; }
}
function saveRegistrationDraft(form) {
  try {
    const { acceptedTerms, ...draft } = form;
    window.localStorage.setItem(REGISTRATION_DRAFT_KEY, JSON.stringify(draft));
  } catch { /* Storage can be unavailable in private modes; the form still works. */ }
}
function clearRegistrationDraft() {
  try { window.localStorage.removeItem(REGISTRATION_DRAFT_KEY); } catch { /* ignore */ }
}
function SellerStepError({ children }) {
  return children ? <p role="alert" className="mt-1 text-xs font-medium text-rose-600">{children}</p> : null;
}

function ShopRegistrationWizard({ defaultName = '', defaultEmail = '', busy, error, onSubmit, existingCount = 0, resubmit = false }) {
  const [form, setForm] = useState(() => {
    const saved = resubmit ? {} : (loadRegistrationDraft() || {});
    return {
      ...blankRegistrationForm(defaultName, defaultEmail),
      ...saved,
      businessType: isSupportedBusinessType(saved.businessType) ? saved.businessType : '',
      acceptedTerms: false,
    };
  });
  const [documents, setDocuments] = useState([]);
  const [step, setStep] = useState(0);
  const [fieldErrors, setFieldErrors] = useState({});
  const [showMap, setShowMap] = useState(false);
  const [geoStatus, setGeoStatus] = useState('');
  const [submitted, setSubmitted] = useState(null);
  const update = (key) => (event) => setForm((prev) => ({ ...prev, [key]: event.target.value }));
  const updateMunicipality = (event) => setForm((prev) => ({ ...prev, municipality: event.target.value, province: prev.province || DEFAULT_PROVINCE }));
  useEffect(() => { if (!resubmit) saveRegistrationDraft(form); }, [form, resubmit]);
  const selectDocument = (type, file) => {
    const problem = validateFiles([file]);
    if (problem) { setFieldErrors((prev) => ({ ...prev, documents: problem })); return; }
    setFieldErrors((prev) => ({ ...prev, documents: '' }));
    setDocuments((prev) => [...prev.filter((item) => item.type !== type), { type, file }]);
  };
  const clearDocument = (type) => setDocuments((prev) => prev.filter((item) => item.type !== type));
  const useMyLocation = () => {
    if (!navigator.geolocation) { setGeoStatus('Your browser does not support location access.'); return; }
    setGeoStatus('Requesting location…');
    navigator.geolocation.getCurrentPosition(
      (position) => {
        const lat = parseFloat(position.coords.latitude.toFixed(7));
        const lng = parseFloat(position.coords.longitude.toFixed(7));
        setForm((prev) => ({ ...prev, latitude: String(lat), longitude: String(lng) }));
        setShowMap(true);
        setGeoStatus('Location set from your device.');
        setFieldErrors((prev) => ({ ...prev, latitude: '', longitude: '' }));
      },
      (reason) => {
        if (reason.code === 1) setGeoStatus('Location permission was denied. Enable it in your browser settings, or pick the pin on the map.');
        else setGeoStatus('Your location could not be determined. Pick the pin on the map or enter coordinates below.');
      },
      { enableHighAccuracy: true, timeout: 10000 },
    );
  };
  const handleMapChange = (lat, lng) => {
    setForm((prev) => ({ ...prev, latitude: String(lat), longitude: String(lng) }));
    setFieldErrors((prev) => ({ ...prev, latitude: '', longitude: '' }));
  };
  const latitude = Number(form.latitude);
  const longitude = Number(form.longitude);
  const coordsValid = form.latitude !== '' && form.longitude !== ''
    && Number.isFinite(latitude) && Number.isFinite(longitude)
    && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
  const validateStep = (index) => {
    const next = {};
    if (index === 0) {
      if (!form.shopName.trim()) next.shopName = 'Enter your shop name.';
      else if (form.shopName.trim().length > 160) next.shopName = 'Shop name must be 160 characters or fewer.';
      if (!isSupportedBusinessType(form.businessType)) next.businessType = 'Choose your business type.';
      if (form.description.trim().length > 300) next.description = 'Description must be 300 characters or fewer.';
    } else if (index === 1) {
      if (!form.contactNumber.trim()) next.contactNumber = 'Enter a contact number.';
      else if (!CONTACT_NUMBER_PATTERN.test(form.contactNumber.trim())) next.contactNumber = 'Enter a valid contact number.';
      if (!form.businessEmail.trim()) next.businessEmail = 'Enter a business email.';
      else if (form.businessEmail.trim().length > 254 || !EMAIL_PATTERN.test(form.businessEmail.trim())) next.businessEmail = 'Enter a valid business email.';
    } else if (index === 2) {
      if (!form.address.trim()) next.address = 'Enter your shop address.';
      else if (form.address.trim().length > 500) next.address = 'Address must be 500 characters or fewer.';
      if (!form.municipality.trim()) next.municipality = 'Choose the municipality or city.';
      if (!form.province.trim()) next.province = 'Enter the province.';
      if (!coordsValid) next.latitude = 'Pick your shop location on the map or enter valid coordinates.';
    } else if (index === 3) {
      if (!form.ownerFullName.trim()) next.ownerFullName = "Enter the owner's full name.";
      else if (form.ownerFullName.trim().length > 160) next.ownerFullName = 'Owner name must be 160 characters or fewer.';
    } else if (index === 4) {
      const selectedTypes = new Set(documents.map((item) => item.type));
      const missing = REQUIRED_DOCUMENT_TYPES.filter((type) => !selectedTypes.has(type));
      if (missing.length) next.documents = `Attach the required document${missing.length > 1 ? 's' : ''}: ${missing.map(documentTypeLabel).join(', ')}.`;
      else if (existingCount + documents.length > 5) next.documents = 'A registration can have no more than five documents.';
    } else if (index === 5) {
      if (!form.acceptedTerms) next.acceptedTerms = 'Accept the Terms of Service and Privacy Policy to continue.';
    }
    setFieldErrors(next);
    return Object.keys(next).length === 0;
  };
  const next = () => { if (validateStep(step)) setStep((value) => Math.min(REGISTRATION_STEPS.length - 1, value + 1)); };
  const back = () => { setFieldErrors({}); setStep((value) => Math.max(0, value - 1)); };
  const editFromReview = (index) => setStep(index);
  const submit = async (event) => {
    event.preventDefault();
    for (let index = 0; index < 5; index += 1) {
      if (!validateStep(index)) { setStep(index); return; }
    }
    if (!validateStep(5)) return;
    const payload = new FormData();
    payload.append('shop', new Blob([JSON.stringify({
      shopName: form.shopName.trim(),
      address: form.address.trim(),
      contactNumber: form.contactNumber.trim(),
      municipality: form.municipality.trim(),
      province: form.province.trim(),
      businessType: form.businessType,
      description: form.description.trim() || null,
      businessEmail: form.businessEmail.trim(),
      latitude,
      longitude,
      ownerFullName: form.ownerFullName.trim(),
      acceptedTerms: true,
      termsVersion: TERMS_VERSION,
    })], { type: 'application/json' }));
    documents.forEach((item) => { payload.append('documents', item.file); payload.append('documentTypes', item.type); });
    try {
      const result = await onSubmit(payload);
      if (!resubmit) clearRegistrationDraft();
      setSubmitted(result || {});
    } catch { /* The parent renders the API error banner. */ }
  };
  if (submitted) {
    return <Card className="max-w-3xl"><div className="flex flex-col items-center py-8 text-center"><span className="grid h-14 w-14 place-items-center rounded-2xl bg-emerald-50 text-emerald-700"><Check size={26} /></span><h2 className="mt-4 text-xl font-semibold text-ink">Application submitted</h2><p className="mt-2 max-w-md text-sm leading-6 text-slate-600">Your application is pending review. The platform administrator can approve it, request changes, or reject it with a reason. You remain a customer until it is approved.</p><div className="mt-6 flex flex-wrap justify-center gap-3"><Link to="/shop-registration" className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-brand-700">View application status <ArrowRight size={16} /></Link><Link to="/customer/orders" className="inline-flex min-h-11 items-center rounded-xl border border-slate-200 px-5 text-sm font-semibold text-slate-700 hover:bg-slate-50">Back to my orders</Link></div></div></Card>;
  }
  return <>
    <PageHeading eyebrow="Customer" title="Register your shop" description="Complete the six steps, review your details, then submit for platform review." />
    {error && <div className="mb-4"><ErrorBanner error={error} /></div>}
    <Card className="max-w-3xl">
      <ol className="registration-steps" aria-label="Registration steps">
        {REGISTRATION_STEPS.map((item, index) => (
          <li key={item.key} className={`registration-step ${index === step ? 'is-current' : ''} ${index < step ? 'is-done' : ''}`}>
            <button type="button" onClick={() => index < step && editFromReview(index)} disabled={index >= step} aria-current={index === step ? 'step' : undefined}>
              <span className="registration-step-dot">{index < step ? <Check size={12} /> : index + 1}</span>
              <span className="registration-step-label">{item.label}</span>
            </button>
          </li>
        ))}
      </ol>
      <form onSubmit={submit} className="mt-6 space-y-5">
        {step === 0 && <>
          <TextField label="Shop name" required maxLength={160} autoComplete="organization" placeholder="e.g. Fresh Fold Laundry" value={form.shopName} onChange={update('shopName')} />
          <SellerStepError>{fieldErrors.shopName}</SellerStepError>
          <label className="field-label">Business type<span className="text-rose-600"> *</span>
            <select value={form.businessType} onChange={update('businessType')} className="field-input mt-1.5" required>
              <option value="">Choose a business type</option>
              {BUSINESS_TYPES.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
            </select>
          </label>
          <SellerStepError>{fieldErrors.businessType}</SellerStepError>
          <label className="field-label">Short description <span className="font-normal text-slate-400">(optional)</span>
            <textarea value={form.description} onChange={update('description')} maxLength={300} rows={3} placeholder="What makes your laundry shop a good choice?" className="field-textarea mt-1.5" />
            <span className="mt-1 block text-right text-xs font-normal text-slate-400">{form.description.length}/300</span>
          </label>
          <SellerStepError>{fieldErrors.description}</SellerStepError>
        </>}
        {step === 1 && <>
          <TextField label="Contact number" required type="tel" minLength={7} maxLength={32} autoComplete="tel" placeholder="e.g. +63 917 000 0000" value={form.contactNumber} onChange={update('contactNumber')} />
          <SellerStepError>{fieldErrors.contactNumber}</SellerStepError>
          <TextField label="Business email" required type="email" maxLength={254} autoComplete="email" placeholder="e.g. hello@freshfold.ph" value={form.businessEmail} onChange={update('businessEmail')} />
          <SellerStepError>{fieldErrors.businessEmail}</SellerStepError>
          <p className="rounded-xl bg-slate-50 p-3 text-xs leading-5 text-slate-500">This email is shown to customers when they need to reach your shop. Your sign-in email stays private.</p>
        </>}
        {step === 2 && <>
          <TextAreaField label="Shop address" required maxLength={500} rows={3} autoComplete="street-address" placeholder="Street, barangay, city, and province" value={form.address} onChange={update('address')} />
          <SellerStepError>{fieldErrors.address}</SellerStepError>
          <MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} />
          <SellerStepError>{fieldErrors.municipality || fieldErrors.province}</SellerStepError>
          <section className="rounded-2xl border border-slate-200 p-4 sm:p-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div><p className="text-xs font-bold uppercase tracking-[.14em] text-brand">Map pin</p><p className="mt-1 text-xs text-slate-500">Customers use this pin to find your shop in the public directory.</p></div>
              <div className="flex flex-wrap gap-2">
                <button type="button" onClick={useMyLocation} className="btn-secondary min-h-9 px-3 text-xs"><MapPin size={14} className="text-brand" />Use my location</button>
                <button type="button" onClick={() => setShowMap((value) => !value)} className="min-h-9 rounded-xl border border-brand-200 px-3 text-xs font-semibold text-brand-800 hover:bg-brand-50">{showMap ? 'Hide map' : 'Pick on map'}</button>
              </div>
            </div>
            {geoStatus && <p className="mt-2 text-xs text-slate-500" role="status">{geoStatus}</p>}
            <div className="mt-4 grid gap-3 sm:grid-cols-2">
              <label className="block text-xs font-medium text-slate-700">Latitude <span className="font-normal text-slate-400">(-90 to 90)</span><input type="number" step="any" min="-90" max="90" value={form.latitude} onChange={update('latitude')} placeholder="e.g. 10.3772" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label>
              <label className="block text-xs font-medium text-slate-700">Longitude <span className="font-normal text-slate-400">(-180 to 180)</span><input type="number" step="any" min="-180" max="180" value={form.longitude} onChange={update('longitude')} placeholder="e.g. 123.9578" className="mt-1 min-h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label>
            </div>
            {coordsValid && <p className="mt-2 text-xs font-medium text-emerald-700">Pin set at {latitude.toFixed(5)}, {longitude.toFixed(5)}.</p>}
            <SellerStepError>{fieldErrors.latitude}</SellerStepError>
            {showMap && <div className="mt-4"><p className="mb-2 text-xs text-slate-500">Click anywhere on the map or drag the pin to set the shop location.</p><LocationPickerWrapper lat={coordsValid ? latitude : null} lng={coordsValid ? longitude : null} onChange={handleMapChange} /></div>}
          </section>
        </>}
        {step === 3 && <>
          <TextField label="Owner full name" required maxLength={160} autoComplete="name" placeholder="Full name of the shop owner" value={form.ownerFullName} onChange={update('ownerFullName')} />
          <SellerStepError>{fieldErrors.ownerFullName}</SellerStepError>
          <p className="rounded-xl bg-slate-50 p-3 text-xs leading-5 text-slate-500">Use the legal name of the person who will own and operate this shop. The platform administrator reviews it with your documents.</p>
        </>}
        {step === 4 && <>
          <DocumentSlots documents={documents} onSelect={selectDocument} onClear={clearDocument} />
          <SellerStepError>{fieldErrors.documents}</SellerStepError>
          <div className="rounded-2xl border border-sky-100 bg-sky-50 p-4 text-xs leading-5 text-sky-900">
            <p className="font-semibold">Documents are private</p>
            <p className="mt-1">Only you and the platform administrator can open them through the authenticated API. A valid government ID and business permit are required. Supported: JPG, PNG, or PDF, up to 5 MB each, five files total.</p>
          </div>
        </>}
        {step === 5 && <>
          <section className="rounded-2xl border border-slate-200">
            <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3"><h3 className="text-sm font-semibold text-ink">Business</h3><button type="button" onClick={() => editFromReview(0)} className="text-xs font-semibold text-brand hover:text-brand-700">Edit</button></div>
            <dl className="divide-y divide-slate-100 px-4 text-sm">
              <div className="py-3"><dt className="text-xs text-slate-500">Shop name</dt><dd className="mt-0.5 font-medium">{form.shopName}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Business type</dt><dd className="mt-0.5 font-medium">{businessTypeLabel(form.businessType)}</dd></div>
              {form.description.trim() && <div className="py-3"><dt className="text-xs text-slate-500">Description</dt><dd className="mt-0.5">{form.description}</dd></div>}
            </dl>
          </section>
          <section className="rounded-2xl border border-slate-200">
            <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3"><h3 className="text-sm font-semibold text-ink">Contact and location</h3><button type="button" onClick={() => editFromReview(1)} className="text-xs font-semibold text-brand hover:text-brand-700">Edit</button></div>
            <dl className="divide-y divide-slate-100 px-4 text-sm">
              <div className="py-3"><dt className="text-xs text-slate-500">Contact number</dt><dd className="mt-0.5 font-medium">{form.contactNumber}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Business email</dt><dd className="mt-0.5 font-medium">{form.businessEmail}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Address</dt><dd className="mt-0.5">{form.address}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Municipality / Province</dt><dd className="mt-0.5">{[form.municipality, form.province].filter(Boolean).join(', ')}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Map pin</dt><dd className="mt-0.5">{coordsValid ? `${latitude.toFixed(5)}, ${longitude.toFixed(5)}` : 'Not set'}</dd></div>
            </dl>
          </section>
          <section className="rounded-2xl border border-slate-200">
            <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3"><h3 className="text-sm font-semibold text-ink">Owner and documents</h3><button type="button" onClick={() => editFromReview(3)} className="text-xs font-semibold text-brand hover:text-brand-700">Edit</button></div>
            <dl className="divide-y divide-slate-100 px-4 text-sm">
              <div className="py-3"><dt className="text-xs text-slate-500">Owner full name</dt><dd className="mt-0.5 font-medium">{form.ownerFullName}</dd></div>
              <div className="py-3"><dt className="text-xs text-slate-500">Documents</dt><dd className="mt-0.5">{[...Array(existingCount).fill('Attached document'), ...documents.map((item) => `${documentTypeLabel(item.type)}: ${item.file.name}`)].join(', ') || 'None attached'}</dd></div>
            </dl>
          </section>
          <label className="flex items-start gap-2.5 rounded-xl bg-slate-50 p-4 text-sm leading-6 text-slate-700">
            <input type="checkbox" checked={form.acceptedTerms} onChange={(event) => setForm((prev) => ({ ...prev, acceptedTerms: event.target.checked }))} className="mt-1 h-4 w-4 rounded border-slate-300 text-brand focus:ring-brand" />
            <span>I agree to the <Link to="/terms" target="_blank" rel="noreferrer" className="font-semibold text-brand underline hover:text-brand-700">Terms of Service</Link> and <Link to="/privacy" target="_blank" rel="noreferrer" className="font-semibold text-brand underline hover:text-brand-700">Privacy Policy</Link> (version {TERMS_VERSION}). My acceptance is recorded when I submit.</span>
          </label>
          <SellerStepError>{fieldErrors.acceptedTerms}</SellerStepError>
        </>}
        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-line pt-5">
          <button type="button" onClick={back} disabled={step === 0 || busy} className="btn-secondary min-h-11 px-4 text-sm disabled:opacity-50"><ArrowLeft size={16} />Back</button>
          {step < REGISTRATION_STEPS.length - 1
            ? <button type="button" onClick={next} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-brand-700">Next <ArrowRight size={16} /></button>
            : <button type="submit" disabled={busy} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-5 text-sm font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? <><LoaderCircle size={17} className="animate-spin" />Submitting…</> : <>Submit for review <ArrowRight size={16} /></>}</button>}
        </div>
      </form>
    </Card>
  </>;
}

export function ShopRegistrationPage() {
  const { session, firebaseUser, syncSession } = useAuth();
  const [busy, setBusy] = useState(false); const [error, setError] = useState('');
  const submit = async (payload) => {
    setBusy(true); setError('');
    try {
      const { data } = await api.post('/api/shops/register', payload);
      await syncSession(firebaseUser);
      return data;
    } catch (reason) {
      setError(apiErrorMessage(reason, 'Shop registration could not be submitted.'));
      throw reason;
    } finally { setBusy(false); }
  };
  return <ShopRegistrationWizard defaultName={session?.fullName || ''} defaultEmail={session?.email || ''} busy={busy} error={error} onSubmit={submit} />;
}

export function RegistrationStatusPage() {
  const { session, firebaseUser, syncSession } = useAuth(); const navigate = useNavigate();
  const [registration, setRegistration] = useState(null); const [form, setForm] = useState({ shopName: '', address: '', municipality: '', province: DEFAULT_PROVINCE, contactNumber: '', businessType: '', description: '', businessEmail: '', latitude: '', longitude: '', ownerFullName: '' });
  const [documents, setDocuments] = useState([]); const [history, setHistory] = useState([]); const [loading, setLoading] = useState(true); const [busy, setBusy] = useState(false); const [error, setError] = useState(''); const [notice, setNotice] = useState(''); const [reload, setReload] = useState(0); const [pendingRemoval, setPendingRemoval] = useState(null); const [pendingWithdraw, setPendingWithdraw] = useState(false); const [toast, setToast] = useState(null);
  useEffect(() => { let active = true; setLoading(true); setError(''); api.get('/api/shops/mine/registration').then(({ data }) => { if (active) { setRegistration(data); setForm({ shopName: data.shopName || '', address: data.address || '', municipality: data.municipality || '', province: data.province || DEFAULT_PROVINCE, contactNumber: data.contactNumber || '', businessType: isSupportedBusinessType(data.businessType) ? data.businessType : '', description: data.description || '', businessEmail: data.businessEmail || '', latitude: data.latitude != null ? String(data.latitude) : '', longitude: data.longitude != null ? String(data.longitude) : '', ownerFullName: data.ownerFullName || '' }); } }).catch((e) => { if (active) setError(apiErrorMessage(e)); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [reload]);
  useEffect(() => { let active = true; api.get('/api/shops/mine/registration/history').then(({ data }) => { if (active) setHistory(data || []); }).catch(() => { if (active) setHistory([]); }); return () => { active = false; }; }, [reload]);
  const lastStatusRef = useRef(null);
  useEffect(() => {
    if (!registration) return;
    const current = registration.status;
    const previous = lastStatusRef.current;
    if (previous && previous !== current) {
      const messages = {
        ACTIVE: 'Good news — your shop was approved and is now active.',
        CHANGES_REQUESTED: 'The administrator requested changes. Review the feedback below.',
        REJECTED: 'Your application was rejected. Review the feedback below.',
        DEACTIVATED: 'Your shop was suspended by the platform administrator.',
      };
      if (messages[current]) setToast({ type: current === 'ACTIVE' ? 'success' : 'error', message: messages[current] });
    }
    lastStatusRef.current = current;
  }, [registration]);
  useEffect(() => {
    const current = registration?.status;
    if (current !== 'PENDING' && current !== 'CHANGES_REQUESTED') return undefined;
    const timer = window.setInterval(() => {
      if (window.document.visibilityState === 'visible') setReload((value) => value + 1);
    }, 45000);
    return () => window.clearInterval(timer);
  }, [registration?.status]);
  const roleRefreshRequested = useRef(false);
  useEffect(() => {
    if (registration?.status !== 'ACTIVE' || session?.role !== 'CUSTOMER' || roleRefreshRequested.current) return;
    roleRefreshRequested.current = true;
    void (async () => {
      try {
        await firebaseUser.getIdToken(true);
        await syncSession(firebaseUser);
      } catch { /* The status page still shows the approved application. */ }
    })();
  }, [registration?.status, session?.role, firebaseUser, syncSession]);
  const existing = registration?.documents || []; const update = (key) => (e) => setForm((prev) => ({ ...prev, [key]: e.target.value }));
  const updateMunicipality = (e) => setForm((prev) => ({ ...prev, municipality: e.target.value, province: prev.province || DEFAULT_PROVINCE }));
  const selectDocument = (type, file) => { const problem = validateFiles([file]); if (problem) { setError(problem); return; } setError(''); setDocuments((prev) => [...prev.filter((item) => item.type !== type), { type, file }]); };
  const clearDocument = (type) => setDocuments((prev) => prev.filter((item) => item.type !== type));
  const download = async (doc) => { setError(''); try { await openPrivateDocument(doc); } catch (e) { setError(apiErrorMessage(e, 'The private document could not be opened.')); } };
  const remove = async (doc) => {
    setBusy(true); setError(''); setNotice('');
    try {
      await api.delete(`/api/shops/mine/registration/documents/${doc.id}`);
      setPendingRemoval(null);
      setToast({ type: 'success', message: `Removed ${doc.originalFilename} from ${registration.shopName}.` });
      setReload((value) => value + 1);
    } catch (reason) {
      const message = apiErrorMessage(reason);
      setToast({ type: 'error', message });
      throw new Error(message);
    } finally { setBusy(false); }
  };
  const resubmit = async (e) => { e.preventDefault(); setBusy(true); setError(''); setNotice(''); try { const combinedTypes = new Set([...existing.map((doc) => doc.documentType).filter((type) => type !== 'OTHER'), ...documents.map((item) => item.type)]); const missing = REQUIRED_DOCUMENT_TYPES.filter((type) => !combinedTypes.has(type)); if (missing.length) throw new Error(`Attach or keep the required document${missing.length > 1 ? 's' : ''}: ${missing.map(documentTypeLabel).join(', ')}.`); if (existing.length + documents.length > 5) throw new Error('A registration can have no more than five documents total.'); const payload = new FormData(); payload.append('shop', new Blob([JSON.stringify({ ...form, latitude: Number(form.latitude), longitude: Number(form.longitude), acceptedTerms: true, termsVersion: registration.termsVersion || TERMS_VERSION })], { type: 'application/json' })); documents.forEach((item) => { payload.append('documents', item.file); payload.append('documentTypes', item.type); }); await api.put('/api/shops/mine/registration', payload); setDocuments([]); setNotice('Your updated registration has been resubmitted for review.'); setReload((v) => v + 1); } catch (e2) { setError(apiErrorMessage(e2, 'The registration could not be resubmitted.')); } finally { setBusy(false); } };
  const replaceDocument = (doc) => {
    const input = window.document.createElement('input');
    input.type = 'file';
    input.accept = '.jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf';
    input.onchange = async () => {
      const file = input.files?.[0];
      if (!file) return;
      const problem = validateFiles([file]);
      if (problem) { setError(problem); return; }
      setBusy(true); setError('');
      try {
        const payload = new FormData();
        payload.append('document', file);
        payload.append('documentType', doc.documentType);
        await api.put(`/api/shops/mine/registration/documents/${doc.id}`, payload);
        setToast({ type: 'success', message: `Replaced ${doc.originalFilename} with ${file.name}.` });
        setReload((value) => value + 1);
      } catch (reason) {
        setError(apiErrorMessage(reason, 'The document could not be replaced.'));
      } finally { setBusy(false); }
    };
    input.click();
  };
  const withdraw = async () => {
    setBusy(true); setError('');
    try {
      await api.post('/api/shops/mine/registration/withdraw');
      setPendingWithdraw(false);
      const next = await syncSession(firebaseUser);
      setToast({ type: 'success', message: 'Your shop application was withdrawn. You can start a new application.' });
      navigate(homeFor(next), { replace: true });
    } catch (reason) {
      const message = apiErrorMessage(reason, 'The application could not be withdrawn.');
      setToast({ type: 'error', message });
      setPendingWithdraw(false);
    } finally { setBusy(false); }
  };
  const startNewApplication = async () => {
    setBusy(true); setError('');
    try {
      await api.post('/api/shops/mine/registration/start-new');
      await syncSession(firebaseUser);
      setToast({ type: 'success', message: 'Previous application archived. You can start a new application.' });
      navigate('/register-shop', { replace: true });
    } catch (reason) {
      setToast({ type: 'error', message: apiErrorMessage(reason, 'A new application could not be started.') });
    } finally { setBusy(false); }
  };
  if (loading && !registration) return <LoadingState label="Loading registration status…" />;

  const status = registration?.status;
  const canEdit = status === 'REJECTED' || status === 'CHANGES_REQUESTED';
  const statusMessage = !registration ? '' : status === 'PENDING'
    ? 'Your registration is waiting for platform review.'
    : status === 'CHANGES_REQUESTED'
      ? (registration.rejectionReason || 'The administrator requested changes. Update your registration and resubmit.')
      : status === 'REJECTED'
        ? (registration.rejectionReason || 'Your application was rejected. Update your registration and resubmit, or withdraw it.')
        : status === 'WITHDRAWN'
          ? 'This application was withdrawn.'
          : status === 'DEACTIVATED'
            ? 'This shop is suspended. Shop operations are blocked; contact the platform administrator.'
            : 'Your shop registration is active.';
  const completedSteps = status === 'ACTIVE' || status === 'DEACTIVATED' ? 3 : 1;
  const steps = [
    { label: 'Registered', hint: registration ? dateLabel(registration.registeredAt) : '' },
    { label: 'Documents reviewed', hint: status === 'PENDING' ? 'Awaiting review' : status === 'CHANGES_REQUESTED' ? 'Changes requested' : status === 'REJECTED' ? 'Rejected' : status === 'ACTIVE' || status === 'DEACTIVATED' ? 'Approved' : status === 'WITHDRAWN' ? 'Withdrawn' : 'Not reviewed' },
    { label: 'Active', hint: status === 'ACTIVE' ? 'Shop is live' : status === 'DEACTIVATED' ? 'Suspended' : 'Pending review' },
  ];
  const documentProgress = Math.min(100, Math.round(((existing.length + documents.length) / 5) * 100));
  const attachedTypes = new Set([...existing.map((doc) => doc.documentType), ...documents.map((item) => item.type)]);
  const missingRequired = REQUIRED_DOCUMENT_TYPES.filter((type) => !attachedTypes.has(type));

  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <PageHeading eyebrow="Shop application" title="Shop registration" description="Review your status, documents, and any requested changes." />
    <ErrorBanner error={error} onRetry={() => setReload((v) => v + 1)} />
    {notice && <p role="status" className="mb-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}
    {!registration ? <EmptyState title="Registration not found" icon={Store}>No shop registration is attached to this owner account.</EmptyState> : (<>
      <div className="grid gap-6 xl:grid-cols-[1.05fr_.95fr]">
        <div className="min-w-0">
          <section className="status-hero-card">
            <span aria-hidden="true" className="status-hero-orb" />
            <div className="flex items-start justify-between gap-3">
              <span className="status-hero-icon" aria-hidden="true"><FileCheck2 size={22} /></span>
              <StatusPill status={registration.status} userFacing />
            </div>
            <p className="mt-4 text-[11px] font-bold uppercase tracking-[0.16em] text-cyan-200">Registration status</p>
            <h2 className="mt-1.5 text-2xl font-extrabold tracking-tight text-white">{registration.shopName}</h2>
            <p className="mt-2 max-w-lg text-sm leading-6 text-white/70">{statusMessage}</p>

            <ol className="status-timeline" aria-label="Registration progress">
              {steps.map((step, index) => {
                const done = index < completedSteps;
                const failed = status === 'REJECTED' && index === 1;
                const warning = status === 'CHANGES_REQUESTED' && index === 1;
                const deactivated = status === 'DEACTIVATED' && index === 2;
                const current = index === completedSteps && status !== 'ACTIVE' && status !== 'DEACTIVATED' && status !== 'WITHDRAWN' && !failed && !warning;
                return (
                  <li key={step.label} className={`status-step ${done ? 'is-done' : ''} ${current ? 'is-current' : ''} ${failed ? 'is-failed' : ''} ${warning ? 'is-warning' : ''} ${deactivated ? 'is-deactivated' : ''}`}>
                    <span className="status-step-dot" aria-hidden="true">
                      {failed ? <AlertTriangle size={11} /> : done ? <Check size={12} /> : <span />}
                    </span>
                    <span className="status-step-label">{step.label}</span>
                    <span className="status-step-hint">{step.hint}</span>
                  </li>
                );
              })}
            </ol>
          </section>

          {(status === 'CHANGES_REQUESTED' || status === 'REJECTED') && registration.rejectionReason && (
            <section className={`bento-card mt-5 ${status === 'REJECTED' ? 'border-rose-200 bg-rose-50/60' : 'border-amber-200 bg-amber-50/60'}`} aria-label="Administrator feedback">
              <h2 className={`card-title flex items-center gap-2 ${status === 'REJECTED' ? 'text-rose-800' : 'text-amber-800'}`}><AlertTriangle size={17} aria-hidden="true" />Administrator feedback{status === 'REJECTED' ? ' — application rejected' : ''}</h2>
              <p className="mt-2 text-sm leading-6 text-slate-700">{registration.rejectionReason}</p>
              <div className="mt-3 flex flex-wrap gap-2">
                <a href="#edit-registration" className={`inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-white px-3 text-xs font-semibold ring-1 ${status === 'REJECTED' ? 'text-rose-800 ring-rose-200 hover:bg-rose-100' : 'text-amber-800 ring-amber-200 hover:bg-amber-100'}`}>Fix and resubmit <ArrowRight size={13} aria-hidden="true" /></a>
                {status === 'REJECTED' && <button type="button" disabled={busy} onClick={startNewApplication} className="btn-secondary min-h-9 px-3 text-xs">Start a new application</button>}
              </div>
            </section>
          )}

          <section className="bento-card mt-5">
            <h2 className="card-title">Registration details</h2>
            <dl className="mt-3 divide-y divide-line/70">
              <div className="flex items-start gap-3 py-3">
                <span className="detail-icon" aria-hidden="true"><MapPin size={16} /></span>
                <div className="min-w-0">
                  <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Address</dt>
                  <dd className="mt-0.5 text-sm font-semibold text-ink">{registration.address}</dd>
                </div>
              </div>
              {(registration.municipality || registration.province) && (
                <div className="flex items-start gap-3 py-3">
                  <span className="detail-icon" aria-hidden="true"><Building2 size={16} /></span>
                  <div className="min-w-0">
                    <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Municipality / Province</dt>
                    <dd className="mt-0.5 text-sm font-semibold text-ink">{[registration.municipality, registration.province].filter(Boolean).join(', ')}</dd>
                  </div>
                </div>
              )}
              <div className="flex items-start gap-3 py-3">
                <span className="detail-icon" aria-hidden="true"><Phone size={16} /></span>
                <div className="min-w-0">
                  <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Contact</dt>
                  <dd className="mt-0.5 text-sm font-semibold text-ink">{registration.contactNumber}</dd>
                </div>
              </div>
              <div className="flex items-start gap-3 py-3">
                <span className="detail-icon" aria-hidden="true"><Clock3 size={16} /></span>
                <div className="min-w-0">
                  <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">Registered</dt>
                  <dd className="mt-0.5 text-sm font-semibold text-ink">{dateLabel(registration.registeredAt)}</dd>
                </div>
              </div>
            </dl>
          </section>
        </div>

        <section className="bento-card self-start">
          <div className="flex items-center justify-between gap-3">
            <div>
              <p className="text-[10px] font-bold uppercase tracking-[0.14em] text-slate-400">Private files</p>
              <h2 className="mt-1 text-lg font-semibold text-ink">Verification documents</h2>
            </div>
            <span className="inline-flex min-h-6 items-center rounded-full bg-cyan-50 px-2.5 text-xs font-bold text-cyan-700">{existing.length}/5</span>
          </div>
          <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-slate-100" role="progressbar" aria-valuemin={0} aria-valuemax={5} aria-valuenow={existing.length + documents.length} aria-label="Verification documents attached">
            <span className="doc-progress block h-full rounded-full bg-gradient-to-r from-[#22B8CF] to-[#0891B2]" style={{ width: `${documentProgress}%` }} />
          </div>
          {missingRequired.length > 0 ? (
            <p className="mt-2 rounded-xl bg-amber-50 px-3 py-2 text-xs font-medium text-amber-800" role="status">
              Missing required document types: {missingRequired.map(documentTypeLabel).join(', ')}.{canEdit ? ' Attach them when you resubmit.' : ' The administrator may request them.'}
            </p>
          ) : (
            <p className="mt-2 text-xs font-medium text-emerald-700">All required document types are attached.</p>
          )}

          {existing.length === 0 ? (
            <p className="mt-4 rounded-2xl border border-dashed border-slate-200 bg-slate-50/60 px-4 py-6 text-center text-sm text-slate-500">No documents are attached.</p>
          ) : (
            <ul className="mt-4 divide-y divide-line/70">
              {existing.map((doc) => (
                <li key={doc.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                  <div className="flex min-w-0 flex-1 items-center gap-3">
                    <span className="file-chip" aria-hidden="true"><FileText size={16} /></span>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-ink">{doc.originalFilename}</p>
                      <p className="text-xs text-slate-500">{documentTypeLabel(doc.documentType)} · {doc.contentType} · {(doc.sizeBytes / (1024 * 1024)).toFixed(2)} MB</p>
                    </div>
                  </div>
                  <div className="flex shrink-0 gap-1">
                    <button type="button" onClick={() => download(doc)} className="inline-flex min-h-9 items-center gap-1 rounded-lg px-2.5 text-xs font-semibold text-cyan-700 hover:bg-cyan-50"><Download size={14} />Open</button>
                    {canEdit && doc.documentType !== 'OTHER' && <button type="button" disabled={busy} onClick={() => replaceDocument(doc)} className="min-h-9 rounded-lg px-2 text-xs font-semibold text-cyan-700 hover:bg-cyan-50">Replace</button>}
                    {canEdit && <button type="button" disabled={busy} onClick={() => setPendingRemoval(doc)} className="min-h-9 rounded-lg px-2 text-xs font-semibold text-rose-700 hover:bg-rose-50">Remove</button>}
                  </div>
                </li>
              ))}
            </ul>
          )}

          {existing.length < 5 && (
            <div className="mt-3 rounded-2xl border border-dashed border-slate-200 px-4 py-3 text-center text-xs text-slate-400">
              Space for {5 - existing.length} more document{5 - existing.length === 1 ? '' : 's'}
            </div>
          )}
          <p className="mt-3 flex items-start gap-1.5 text-xs leading-5 text-slate-400"><ShieldCheck size={13} className="mt-0.5 shrink-0" />Documents are downloaded through the authenticated API; no public file URL is used.</p>

          {canEdit && (
            <form id="edit-registration" onSubmit={resubmit} className="mt-6 space-y-4 border-t border-line pt-5">
              <div>
                <h3 className="font-semibold text-ink">Edit and resubmit</h3>
                <p className="mt-1 text-xs leading-5 text-slate-500">Update the shop details and/or documents requested by the administrator.</p>
              </div>
              <TextField label="Shop name" required maxLength={160} value={form.shopName} onChange={update('shopName')} />
              <label className="field-label">Business type
                <select value={form.businessType} onChange={update('businessType')} className="field-input mt-1.5" required>
                  <option value="">Choose a business type</option>
                  {BUSINESS_TYPES.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
                </select>
              </label>
              <TextAreaField label="Short description" maxLength={300} rows={2} value={form.description} onChange={update('description')} />
              <TextAreaField label="Shop address" required maxLength={500} rows={3} value={form.address} onChange={update('address')} />
              <MunicipalityFields municipality={form.municipality} province={form.province} onMunicipalityChange={updateMunicipality} onProvinceChange={update('province')} />
              <TextField label="Contact number" required type="tel" minLength={7} maxLength={32} value={form.contactNumber} onChange={update('contactNumber')} />
              <TextField label="Business email" required type="email" maxLength={254} value={form.businessEmail} onChange={update('businessEmail')} />
              <TextField label="Owner full name" required maxLength={160} value={form.ownerFullName} onChange={update('ownerFullName')} />
              <div className="grid gap-3 sm:grid-cols-2">
                <TextField label="Latitude" required type="number" step="any" min="-90" max="90" value={form.latitude} onChange={update('latitude')} />
                <TextField label="Longitude" required type="number" step="any" min="-180" max="180" value={form.longitude} onChange={update('longitude')} />
              </div>
              <DocumentSlots documents={documents} existingDocuments={existing} onSelect={selectDocument} onClear={clearDocument} />
              <button disabled={busy} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-[#0A1F3C] px-4 text-sm font-semibold text-white hover:bg-[#0F2A52] disabled:opacity-60">{busy ? 'Resubmitting…' : 'Resubmit for review'}</button>
            </form>
          )}
          {status !== 'ACTIVE' && status !== 'WITHDRAWN' && (
            <button type="button" disabled={busy} onClick={() => setPendingWithdraw(true)} className="mt-4 inline-flex min-h-10 items-center gap-1.5 rounded-lg px-3 text-xs font-semibold text-rose-700 hover:bg-rose-50">Withdraw application</button>
          )}
        </section>
      </div>
      <section className="bento-card mt-5">
        <h2 className="card-title">Review history</h2>
        <p className="mt-1 text-sm text-slate-500">Every submission, request for changes, and decision recorded for this application.</p>
        <ReviewHistory entries={history} />
      </section>
    </>)}
    {pendingWithdraw && <ConfirmDialog
      title="Withdraw this application?"
      message={`Withdraw the application for ${registration.shopName}? Its documents stay on record for audit, but you can start a new application.`}
      confirmLabel="Withdraw"
      cancelLabel="Keep application"
      tone="danger"
      loading={busy}
      onConfirm={withdraw}
      onCancel={() => setPendingWithdraw(false)}
      formatError={apiErrorMessage}
    />}
    {pendingRemoval && <ConfirmDialog
      title="Remove verification document?"
      message={`Remove "${pendingRemoval.originalFilename}" from ${registration.shopName}? This cannot be undone.`}
      confirmLabel="Remove"
      cancelLabel="Cancel"
      tone="danger"
      loading={busy}
      onConfirm={() => remove(pendingRemoval)}
      onCancel={() => setPendingRemoval(null)}
      formatError={apiErrorMessage}
    />}
  </>;
}
