/**
 * Public shop directory — no login required.
 * Routes:
 *   /shops          → ShopListPage
 *   /shops/:shopId  → ShopDetailPage
 */
import { lazy, Suspense, useEffect, useRef, useState } from 'react';
import { Link, Route, Routes, useParams, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft, ArrowRight, LoaderCircle,
  MapPin, Navigation, Phone, Search, Store,
} from 'lucide-react';

import { getShopDetail, getNearbyGrouped, reverseGeocode, searchShops } from './publicShopDirectory.js';
import { normalizePublicNearbyResult, normalizePublicShopDetail, normalizePublicShopList } from './orderPageData.js';
import { formatPeso } from './formatters.js';
import { CEBU_MUNICIPALITIES } from './cebuMunicipalities.js';
import { Card, EmptyState, PageHeader, Skeleton, StatusChip } from './components/BentoUI.jsx';
import { groupServicesByCategory, serviceUnitLabel } from './shopDetail.js';

// ── Leaflet map (lazy, used only on detail page when coords exist) ──────────
const ShopPinMap = lazy(() => import('./ShopPinMap.jsx'));

// ── Shared UI ───────────────────────────────────────────────────────────────
function LoadingSpinner({ label = 'Loading…' }) {
  return (
    <div className="flex items-center justify-center gap-3 py-16 text-sm text-slate-500" role="status">
      <LoaderCircle size={20} className="animate-spin text-brand-600" aria-hidden="true" />
      {label}
    </div>
  );
}

function ErrorMessage({ message, onRetry }) {
  return (
    <div role="alert" className="flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
      <span>{message}</span>
      {onRetry && <button type="button" onClick={onRetry} className="font-semibold underline underline-offset-2">Try again</button>}
    </div>
  );
}

// ── Distance formatting ──────────────────────────────────────────────────────
export function distanceLabel(km) {
  if (km == null) return null;
  if (km < 1) return `${Math.round(km * 1000)} m away`;
  return `${Number(km).toFixed(1)} km away`;
}

function formatMunicipalityProvince(shop) {
  return [shop?.municipality, shop?.province].filter(Boolean).join(', ');
}

function shopInitials(name) {
  return String(name || '')
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('') || 'ST';
}

function ShopCard({ shop }) {
  const dist = distanceLabel(shop.distanceKm);
  const locationText = formatMunicipalityProvince(shop);
  return (
    <Link
      to={`/shops/${shop.shopId}`}
      className="bento-card group flex flex-col transition hover:border-brand-200"
    >
      <div className="flex items-start gap-3">
        {shop.profileImageUrl ? (
          <img src={shop.profileImageUrl} alt="" className="h-11 w-11 shrink-0 rounded-xl object-cover" />
        ) : (
          <span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-brand-50 text-sm font-bold text-brand">
            {shopInitials(shop.name)}
          </span>
        )}
        <div className="min-w-0">
          <h3 className="truncate font-semibold text-ink group-hover:text-brand">{shop.name}</h3>
          {dist && (
            <p className="mt-0.5 text-xs font-semibold text-brand">{dist}</p>
          )}
          {locationText && (
            <p className="mt-0.5 truncate text-xs text-slate-500">{locationText}</p>
          )}
        </div>
      </div>
      <p className="mt-3 flex items-start gap-2 text-sm leading-5 text-slate-600">
        <MapPin size={14} className="mt-0.5 shrink-0 text-slate-400" aria-hidden="true" />
        <span className="line-clamp-2">{shop.address || '\u2014'}</span>
      </p>
      {shop.contactNumber && (
        <p className="mt-2 flex items-center gap-2 text-sm text-slate-500">
          <Phone size={13} className="shrink-0 text-slate-400" aria-hidden="true" />
          {shop.contactNumber}
        </p>
      )}
      <span className="mt-auto inline-flex items-center gap-1 pt-4 text-xs font-semibold text-brand group-hover:underline">
        View details <ArrowRight size={13} />
      </span>
    </Link>
  );
}

// ── Shop list page ───────────────────────────────────────────────────────────
export function ShopListPage() {
  const [searchParams] = useSearchParams();
  const appliedUrlSearch = useRef(false);
  const [query, setQuery] = useState('');
  const [submitted, setSubmitted] = useState('');
  const [callerCoords, setCallerCoords] = useState(null); // { lat, lng }
  const [geoStatus, setGeoStatus] = useState('');
  const [geoBusy, setGeoBusy] = useState(false);
  const [showMunicipalityFallback, setShowMunicipalityFallback] = useState(false);
  const [manualMunicipality, setManualMunicipality] = useState('');
  const [nearbyResult, setNearbyResult] = useState(null);
  const [nearbyLoading, setNearbyLoading] = useState(false);
  const [page, setPage] = useState(0);
  const [shops, setShops] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const fetchShops = (search, pg) => {
    setLoading(true);
    setError('');
    searchShops({ search, page: pg })
      .then((data) => setShops(normalizePublicShopList(data)))
      .catch((err) => setError(err.message || 'Could not load shops.'))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    if (nearbyResult || showMunicipalityFallback) return;
    fetchShops(submitted, page);
  }, [submitted, page, nearbyResult, showMunicipalityFallback]);

  const loadNearby = async ({ lat, lng, municipality }) => {
    setNearbyLoading(true);
    setError('');
    try {
      const raw = await getNearbyGrouped({ lat, lng, municipality });
      const normalized = normalizePublicNearbyResult(raw);
      setNearbyResult(normalized);
      if (normalized.customerMunicipality) {
        setManualMunicipality(normalized.customerMunicipality);
        setGeoStatus(`Showing shops near ${normalized.customerMunicipality}.`);
      } else {
        setGeoStatus('Showing nearby shops.');
      }
    } catch (err) {
      setError(err.message || 'Could not load nearby shops.');
    } finally {
      setNearbyLoading(false);
    }
  };

  const handleSearch = (e) => {
    e.preventDefault();
    setNearbyResult(null);
    setCallerCoords(null);
    setShowMunicipalityFallback(false);
    setManualMunicipality('');
    setGeoStatus('');
    setPage(0);
    setSubmitted(query.trim());
  };

  const handleNearMe = () => {
    if (!navigator?.geolocation) {
      setShowMunicipalityFallback(true);
      setGeoStatus('Your browser does not support location access. Select your municipality below.');
      return;
    }
    setGeoBusy(true);
    setError('');
    setGeoStatus('Requesting your location…');
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const coords = { lat: pos.coords.latitude, lng: pos.coords.longitude };
        setCallerCoords(coords);
        let detectedMunicipality = '';
        try {
          const geo = await reverseGeocode(coords);
          detectedMunicipality = geo?.municipality || '';
        } catch {
          detectedMunicipality = '';
        }
        if (!detectedMunicipality) {
          setShowMunicipalityFallback(true);
        }
        await loadNearby({ lat: coords.lat, lng: coords.lng, municipality: detectedMunicipality });
        if (!detectedMunicipality) {
          setGeoStatus('Could not detect your municipality automatically. Showing nearby shops — select your municipality below for grouped results.');
        }
        setGeoBusy(false);
      },
      (err) => {
        setShowMunicipalityFallback(true);
        if (err?.code === 1) {
          setGeoStatus('Location permission was denied. Select your municipality below to find nearby shops.');
        } else if (err?.code === 3) {
          setGeoStatus('Location request timed out. Select your municipality below to find nearby shops.');
        } else {
          setGeoStatus('Your location could not be determined. Select your municipality below to find nearby shops.');
        }
        setGeoBusy(false);
      },
      { enableHighAccuracy: true, timeout: 10000 },
    );
  };

  const handleMunicipalityChange = (e) => {
    const selected = e.target.value;
    setManualMunicipality(selected);
    if (!selected) return;
    loadNearby({ lat: callerCoords?.lat, lng: callerCoords?.lng, municipality: selected });
  };

  // Entry point from the welcome page: /shops?municipality=…&near=1&search=…
  useEffect(() => {
    if (appliedUrlSearch.current) return;
    appliedUrlSearch.current = true;
    const municipality = (searchParams.get('municipality') || '').trim();
    if (municipality) {
      setManualMunicipality(municipality);
      loadNearby({ municipality });
      return;
    }
    if (searchParams.get('near') === '1') {
      handleNearMe();
      return;
    }
    const search = (searchParams.get('search') || '').trim();
    if (search) {
      setQuery(search);
      setSubmitted(search);
    }
  }, [searchParams]);

  const clearNearMe = () => {
    setCallerCoords(null);
    setNearbyResult(null);
    setShowMunicipalityFallback(false);
    setManualMunicipality('');
    setGeoStatus('');
    setError('');
    setPage(0);
  };

  const nearMeActive = Boolean(nearbyResult || callerCoords || showMunicipalityFallback);
  const isFirstPage = page === 0;
  const isLastPage = Array.isArray(shops) && shops.length < 20;
  const isBusy = loading || nearbyLoading;

  return (
    <div className="flex flex-1 flex-col bg-slate-50">
      <div className="mx-auto w-full max-w-5xl flex-1 px-5 py-8 sm:px-8">
        <PageHeader
          eyebrow="Public directory"
          title="Find a laundry shop"
          description="Only active, platform-verified shops are listed. Search by name or address, or use 'Near me' to find the closest shops."
        />

        {/* Search bar */}
        <Card className="mb-4">
          <form onSubmit={handleSearch} className="flex flex-wrap gap-2">
            <label className="relative min-w-[200px] flex-1">
              <span className="sr-only">Search shops by name or address</span>
              <Search size={17} className="absolute left-3 top-3 text-slate-400" aria-hidden="true" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search by shop name or address…"
                className="field-input pl-10"
              />
            </label>
            <button type="submit" className="btn-primary min-h-11 px-4 text-sm">
              <Search size={16} />Search
            </button>
            <button
              type="button"
              onClick={nearMeActive ? clearNearMe : handleNearMe}
              disabled={geoBusy}
              className={`inline-flex min-h-11 items-center gap-2 rounded-xl border px-4 text-sm font-semibold transition disabled:opacity-60 ${nearMeActive ? 'border-brand-300 bg-brand-50 text-brand-800 hover:bg-brand-100' : 'btn-secondary min-h-11 px-4 text-sm'}`}
            >
              {geoBusy ? <LoaderCircle size={16} className="animate-spin" /> : <Navigation size={16} />}
              {nearMeActive ? 'Clear near me' : 'Near me'}
            </button>
          </form>
        </Card>

        {/* Geo status & manual municipality fallback */}
        {geoStatus && (
          <p role="status" className="mb-4 rounded-xl bg-brand-50 px-4 py-2.5 text-sm text-brand-800">
            {geoStatus}
          </p>
        )}

        {(showMunicipalityFallback || nearbyResult) && (
          <Card className="mb-6">
            <label className="flex flex-wrap items-center gap-3 text-sm font-medium text-slate-700">
              <span>Municipality / City:</span>
              <select
                aria-label="Select your municipality or city"
                value={manualMunicipality}
                onChange={handleMunicipalityChange}
                className="field-input mt-0 min-h-10 w-auto"
              >
                <option value="">Select municipality…</option>
                {CEBU_MUNICIPALITIES.map((name) => (
                  <option key={name} value={name}>{name}</option>
                ))}
              </select>
            </label>
          </Card>
        )}

        {/* Results */}
        {error && (
          <ErrorMessage
            message={error}
            onRetry={() => (nearMeActive ? loadNearby({ lat: callerCoords?.lat, lng: callerCoords?.lng, municipality: manualMunicipality }) : fetchShops(submitted, page))}
          />
        )}

        {isBusy ? <LoadingSpinner label="Finding shops…" /> : !error && nearbyResult ? (
          <div className="space-y-8">
            <section>
              <h2 className="text-lg font-semibold text-slate-900">
                {nearbyResult.customerMunicipality
                  ? `Shops near me (${nearbyResult.customerMunicipality})`
                  : 'Shops near your location'}
              </h2>
              {nearbyResult.ownMunicipalityShops.length > 0 ? (
                <div className="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                  {nearbyResult.ownMunicipalityShops.map((shop) => (
                    <ShopCard key={shop.shopId} shop={shop} />
                  ))}
                </div>
              ) : (
                <p className="mt-3 rounded-2xl border border-dashed border-slate-200 bg-white px-5 py-6 text-sm text-slate-600">
                  {nearbyResult.customerMunicipality
                    ? `No registered shops in ${nearbyResult.customerMunicipality} yet`
                    : 'No registered shops found in your immediate location yet.'}
                </p>
              )}
            </section>

            {nearbyResult.nearbyGroups.length > 0 && (
              <section className="space-y-6">
                <h2 className="text-lg font-semibold text-slate-900">
                  {nearbyResult.customerMunicipality
                    ? `Shops also near ${nearbyResult.customerMunicipality}`
                    : 'Nearby municipalities'}
                </h2>
                {nearbyResult.nearbyGroups.map((group) => (
                  <div key={group.municipality} className="space-y-3">
                    <h3 className="text-sm font-bold uppercase tracking-wide text-brand-700">
                      Shops in {group.municipality}
                    </h3>
                    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                      {group.shops.map((shop) => (
                        <ShopCard key={shop.shopId} shop={shop} />
                      ))}
                    </div>
                  </div>
                ))}
              </section>
            )}

            {nearbyResult.ownMunicipalityShops.length === 0 && nearbyResult.nearbyGroups.length === 0 && (
              <div className="rounded-3xl border border-dashed border-slate-200 bg-white px-6 py-10 text-center">
                <p className="text-sm text-slate-500">No nearby active shops were found within range. Try selecting another municipality or clearing the Near&nbsp;me filter.</p>
              </div>
            )}
          </div>
        ) : !error && !showMunicipalityFallback && (
          <>
            {shops?.length === 0 ? (
              <div className="mt-8 rounded-3xl border border-dashed border-slate-200 bg-white px-6 py-12 text-center">
                <span className="mx-auto grid h-12 w-12 place-items-center rounded-2xl bg-brand-50 text-brand-600">
                  <Store size={22} aria-hidden="true" />
                </span>
                <h2 className="mt-4 text-base font-semibold text-slate-900">No shops found</h2>
                <p className="mx-auto mt-2 max-w-sm text-sm leading-6 text-slate-500">
                  {submitted ? `No active shops match "${submitted}".` : 'No active shops are listed yet.'} Try a different search or use Near&nbsp;me.
                </p>
              </div>
            ) : (
              <>
                <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                  <h2 className="text-sm font-semibold text-ink">Active shops <span className="font-normal text-slate-500">- {shops?.length || 0} shown</span></h2>
                </div>
                <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                  {shops?.map((shop) => (
                    <ShopCard key={shop.shopId} shop={shop} />
                  ))}
                </div>
              </>
            )}

            {/* Pagination */}
            {(shops?.length > 0 || page > 0) && (
              <div className="mt-8 flex items-center justify-between gap-3">
                <button
                  type="button"
                  disabled={isFirstPage}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="btn-secondary min-h-9 px-4 text-sm"
                >
                  <ArrowLeft size={15} />Previous
                </button>
                <span className="text-sm text-slate-500">Page {page + 1}</span>
                <button
                  type="button"
                  disabled={isLastPage}
                  onClick={() => setPage((p) => p + 1)}
                  className="btn-secondary min-h-9 px-4 text-sm"
                >
                  Next <ArrowRight size={15} />
                </button>
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}

// ── Shop detail page ─────────────────────────────────────────────────────────
const SHOP_DETAIL_TABS = [
  { id: 'services', label: 'Services' },
  { id: 'add-ons', label: 'Add-ons' },
  { id: 'location', label: 'Location' },
];

function prefersReducedMotion() {
  return typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches;
}

function isDesktopViewport() {
  return typeof window !== 'undefined' && window.matchMedia?.('(min-width: 1024px)')?.matches;
}

function ShopMapInfoCard({ shop, directionsUrl, telHref, className = '' }) {
  const mutedLine = [shop.address, shop.contactNumber].filter(Boolean).join(' · ');
  const hasCoords = shop.latitude != null && shop.longitude != null;
  return (
    <div className={`rounded-2xl border border-line bg-white p-4 shadow-lg ${className}`}>
      <p className="break-words text-sm font-semibold text-ink">{shop.name}</p>
      {mutedLine && <p className="mt-1 break-words text-xs leading-5 text-slate-600">{mutedLine}</p>}
      {hasCoords && (
        <p className="mt-1 font-mono text-[11px] text-slate-400">
          {shop.latitude.toFixed(5)}, {shop.longitude.toFixed(5)}
        </p>
      )}
      {(directionsUrl || telHref) && (
        <div className="mt-3 flex flex-wrap items-center gap-3">
          {directionsUrl && (
            <a
              href={directionsUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="btn-accent min-h-11 rounded-full px-4 text-sm"
            >
              <Navigation size={15} aria-hidden="true" />Get directions
            </a>
          )}
          {telHref && (
            <a href={telHref} className="inline-flex min-h-11 items-center gap-1.5 text-sm font-semibold text-brand underline underline-offset-2">
              <Phone size={14} aria-hidden="true" />Call shop
            </a>
          )}
        </div>
      )}
    </div>
  );
}

function ShopDetailPage() {
  const { shopId } = useParams();
  const [shop, setShop] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [activeTab, setActiveTab] = useState('services');
  const mapPanelRef = useRef(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    setShop(null);
    setActiveTab('services');
    getShopDetail(shopId)
      .then((data) => { if (active) setShop(normalizePublicShopDetail(data)); })
      .catch((err) => {
        if (!active) return;
        setError(err.status === 404 ? 'This shop was not found or is not currently active.' : (err.message || 'Could not load shop details.'));
      })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [shopId]);

  useEffect(() => {
    if (loading || error || !shop || typeof IntersectionObserver === 'undefined') return undefined;
    const ids = isDesktopViewport()
      ? ['shop-services', 'shop-add-ons']
      : ['shop-services', 'shop-add-ons', 'shop-location'];
    const visible = new Set();
    const elements = ids.map((id) => document.getElementById(id)).filter(Boolean);
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) visible.add(entry.target.id);
        else visible.delete(entry.target.id);
      });
      const current = ['shop-services', 'shop-add-ons', 'shop-location'].find((id) => visible.has(id));
      if (current) setActiveTab(current.replace('shop-', ''));
    }, { rootMargin: '-100px 0px -55% 0px', threshold: 0 });
    elements.forEach((el) => observer.observe(el));
    return () => observer.disconnect();
  }, [loading, error, shop]);

  function goToSection(id) {
    setActiveTab(id);
    const behavior = prefersReducedMotion() ? 'auto' : 'smooth';
    if (id === 'location' && isDesktopViewport()) {
      mapPanelRef.current?.focus({ preventScroll: true });
      return;
    }
    document.getElementById(`shop-${id}`)?.scrollIntoView({ behavior, block: 'start' });
  }

  if (loading) {
    return (
      <div className="flex flex-1 flex-col bg-slate-50">
        <div
          className="mx-auto w-full max-w-[1280px] flex-1 px-4 py-6 sm:px-6 lg:grid lg:grid-cols-[55%_45%] lg:gap-10 lg:px-8 lg:py-8"
          aria-busy="true"
          aria-label="Loading shop details"
        >
          <div className="space-y-4 lg:px-12 lg:py-2">
            <Skeleton className="h-4 w-28" />
            <div className="flex items-center gap-4">
              <Skeleton className="h-[76px] w-[76px] shrink-0 rounded-2xl" />
              <div className="flex-1 space-y-3">
                <Skeleton className="h-9 w-2/3" />
                <Skeleton className="h-5 w-40" />
              </div>
            </div>
            <Skeleton className="h-16 w-full" />
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-full" />
            <Skeleton className="h-14 w-5/6" />
          </div>
          <Skeleton className="mt-6 hidden h-[520px] w-full rounded-[24px] lg:mt-0 lg:block" />
        </div>
      </div>
    );
  }

  if (error || !shop) {
    return (
      <div className="flex flex-1 flex-col bg-slate-50">
        <div className="mx-auto w-full max-w-3xl flex-1 px-5 py-8 sm:px-8">
          <Link to="/shops" className="inline-flex min-h-11 items-center gap-2 text-sm font-semibold text-brand hover:text-brand-800">
            <ArrowLeft size={16} aria-hidden="true" />Back to shops
          </Link>
          <div role="alert" className="mt-6 rounded-[20px] border border-red-200 bg-red-50 px-6 py-12 text-center">
            <h1 className="text-lg font-semibold text-red-900">Shop unavailable</h1>
            <p className="mx-auto mt-2 max-w-md text-sm leading-6 text-red-800">{error || 'Could not load shop details.'}</p>
            <Link to="/shops" className="btn-secondary mt-6 min-h-11 px-5 text-sm">Back to shops</Link>
          </div>
        </div>
      </div>
    );
  }

  const hasCoords = shop.latitude != null && shop.longitude != null;
  const directionsUrl = hasCoords
    ? `https://www.google.com/maps/dir/?api=1&destination=${shop.latitude},${shop.longitude}`
    : null;
  const telHref = shop.contactNumber ? `tel:${String(shop.contactNumber).replace(/[^\d+]/g, '')}` : null;
  const areaLabel = formatMunicipalityProvince(shop);
  const serviceGroups = groupServicesByCategory(shop.services);
  const addOns = (Array.isArray(shop.addOns) ? shop.addOns : []).filter((item) => item && item.active !== false);

  return (
    <div className="flex flex-1 flex-col bg-slate-50">
      <div className="mx-auto w-full max-w-[1280px] flex-1 px-4 py-6 sm:px-6 lg:grid lg:grid-cols-[55%_45%] lg:gap-10 lg:px-8 lg:py-8">
        {/* Left column */}
        <div className="min-w-0 lg:px-12 lg:py-2">
          <Link to="/shops" className="inline-flex min-h-11 items-center gap-2 text-sm font-semibold text-brand hover:text-brand-800">
            <ArrowLeft size={16} aria-hidden="true" />Back to shops
          </Link>

          <header className="mt-4 flex flex-wrap items-start gap-4">
            {shop.profileImageUrl ? (
              <img src={shop.profileImageUrl} alt="" className="h-[76px] w-[76px] shrink-0 rounded-2xl object-cover" />
            ) : (
              <span aria-hidden="true" className="grid h-[76px] w-[76px] shrink-0 place-items-center rounded-2xl bg-brand text-2xl font-bold text-white">
                {shopInitials(shop.name)}
              </span>
            )}
            <div className="min-w-0 flex-1">
              <h1 className="text-[36px] font-bold leading-tight tracking-tight text-ink">{shop.name}</h1>
              <div className="mt-2 flex flex-wrap items-center gap-2">
                <StatusChip tone="success">Active shop</StatusChip>
                {areaLabel && <StatusChip tone="neutral">{areaLabel}</StatusChip>}
              </div>
            </div>
          </header>

          {/* Mobile map banner */}
          <div id="shop-location" className="mt-6 scroll-mt-32 lg:hidden">
            <div className="overflow-hidden rounded-[20px] bg-slate-100 shadow-soft">
              {hasCoords ? (
                <Suspense fallback={<div className="h-[220px] w-full bg-slate-100" aria-hidden="true" />}>
                  <ShopPinMap
                    key={shopId}
                    lat={shop.latitude}
                    lng={shop.longitude}
                    name={shop.name}
                    className="w-full"
                    style={{ height: 220, borderRadius: 0 }}
                  />
                </Suspense>
              ) : (
                <div className="grid h-[220px] place-items-center p-6">
                  <EmptyState icon={MapPin} title="Location not set for this shop yet" />
                </div>
              )}
            </div>
            <ShopMapInfoCard shop={shop} directionsUrl={directionsUrl} telHref={telHref} className="mt-4" />
          </div>

          {/* Quick facts */}
          <div className="mt-6 grid gap-3 border-y border-line py-4 sm:grid-cols-2">
            <p className="flex items-start gap-2 text-sm leading-6 text-slate-600">
              <MapPin size={16} className="mt-0.5 shrink-0 text-slate-400" aria-hidden="true" />
              <span className="break-words">{shop.address || 'Address not provided'}</span>
            </p>
            {telHref ? (
              <a href={telHref} className="flex min-h-11 items-start gap-2 text-sm leading-6 font-medium text-brand hover:underline">
                <Phone size={16} className="mt-0.5 shrink-0" aria-hidden="true" />
                <span>{shop.contactNumber}</span>
              </a>
            ) : (
              <p className="flex items-start gap-2 text-sm leading-6 text-slate-500">
                <Phone size={16} className="mt-0.5 shrink-0 text-slate-400" aria-hidden="true" />
                <span>Contact not provided</span>
              </p>
            )}
          </div>

          {/* Section tabs */}
          <nav aria-label="Shop sections" className="sticky top-[60px] z-10 mt-6 flex gap-6 border-b border-line bg-slate-50/95 backdrop-blur lg:static">
            {SHOP_DETAIL_TABS.map((tab) => (
              <button
                key={tab.id}
                type="button"
                aria-current={activeTab === tab.id ? 'true' : undefined}
                onClick={() => goToSection(tab.id)}
                className={`-mb-px min-h-11 border-b-2 px-0.5 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-300 ${
                  activeTab === tab.id
                    ? 'border-gold text-ink'
                    : 'border-transparent text-slate-500 hover:text-ink'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </nav>

          {/* Services */}
          <section id="shop-services" aria-labelledby="shop-services-heading" className="mt-8 scroll-mt-32 lg:scroll-mt-6">
            <h2 id="shop-services-heading" className="text-xs font-bold uppercase tracking-[0.16em] text-brand">
              Services &amp; prices
            </h2>
            {serviceGroups.length === 0 ? (
              <p className="mt-4 rounded-2xl border border-dashed border-line bg-white px-5 py-8 text-center text-sm text-slate-500">
                This shop has not published any services yet
              </p>
            ) : (
              <div className="mt-3 space-y-7">
                {serviceGroups.map((group) => (
                  <div key={group.category}>
                    <h3 className="bg-slate-50 py-2 text-xs font-bold uppercase tracking-wide text-slate-500 lg:sticky lg:top-0 lg:z-[5]">
                      {group.category}
                    </h3>
                    <ul className="-mx-3 divide-y divide-line/70">
                      {group.services.map((svc, idx) => (
                        <li
                          key={`${group.category}-${svc.name}-${idx}`}
                          className="flex flex-wrap items-start justify-between gap-3 rounded-xl px-3 py-4 transition-colors hover:bg-slate-100/70"
                        >
                          <div className="min-w-0">
                            <p className="break-words font-semibold text-ink">{svc.name}</p>
                            {svc.capacityKg != null && (
                              <p className="mt-1 text-xs text-slate-500">Capacity: up to {svc.capacityKg} kg per load</p>
                            )}
                            {svc.minimumKg != null && (
                              <p className="mt-1 text-xs text-slate-500">Minimum charge: {svc.minimumKg} kg</p>
                            )}
                            {svc.notes && <p className="mt-1 break-words text-sm leading-6 text-slate-600">{svc.notes}</p>}
                          </div>
                          <div className="shrink-0 text-right">
                            <p className="text-xl font-bold text-brand">{formatPeso(svc.referencePrice)}</p>
                            <p className="text-xs text-slate-500">{serviceUnitLabel(svc)}</p>
                          </div>
                        </li>
                      ))}
                    </ul>
                  </div>
                ))}
              </div>
            )}
          </section>

          {/* Add-ons */}
          <section id="shop-add-ons" aria-labelledby="shop-add-ons-heading" className="mt-10 scroll-mt-32 lg:scroll-mt-6">
            <h2 id="shop-add-ons-heading" className="text-xs font-bold uppercase tracking-[0.16em] text-brand">
              Add-ons
            </h2>
            {addOns.length === 0 ? (
              <p className="mt-4 rounded-2xl border border-dashed border-line bg-white px-5 py-8 text-center text-sm text-slate-500">
                No add-ons published
              </p>
            ) : (
              <ul className="mt-3 grid gap-x-10 sm:grid-cols-2">
                {addOns.map((item, idx) => (
                  <li
                    key={`${item.name}-${idx}`}
                    className="flex items-baseline justify-between gap-3 border-b border-dotted border-slate-300 py-3"
                  >
                    <span className="min-w-0 break-words">
                      <span className="font-medium text-ink">{item.name}</span>
                      {item.unit && <span className="ml-1 text-xs text-slate-500">per {item.unit}</span>}
                    </span>
                    <span className="shrink-0 text-sm font-semibold text-ink">{formatPeso(item.price)}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <div className="mt-10 space-y-2 text-xs leading-5 text-slate-400">
            <p>Prices are reference rates set by the shop owner and may vary. Contact the shop for confirmation.</p>
            <p>Only active catalog items are shown. Stock information is private to the shop.</p>
          </div>

          <div className="mt-6 rounded-[20px] border border-brand-100 bg-brand-50 p-5 sm:p-6">
            <h2 className="text-base font-semibold text-ink">Already dropped off?</h2>
            <p className="mt-1 text-sm leading-6 text-slate-600">Track your laundry with your order code and mobile number.</p>
            <Link to="/track-order" className="btn-primary mt-4 min-h-11 rounded-full px-5 text-sm">
              Track an order
            </Link>
          </div>
        </div>

        {/* Right column: sticky map panel */}
        <aside className="relative hidden lg:block" aria-label="Shop location">
          <div
            ref={mapPanelRef}
            id="shop-map-panel"
            tabIndex={-1}
            className="sticky top-0 overflow-hidden rounded-[24px] shadow-soft focus:outline-none focus-visible:ring-4 focus-visible:ring-brand-200"
            style={{ height: 760 }}
          >
            {hasCoords ? (
              <Suspense fallback={<div className="h-full w-full bg-slate-100" aria-hidden="true" />}>
                <ShopPinMap
                  key={shopId}
                  lat={shop.latitude}
                  lng={shop.longitude}
                  name={shop.name}
                  className="h-full w-full"
                  style={{ height: '100%', borderRadius: 0 }}
                />
              </Suspense>
            ) : (
              <div className="grid h-full place-items-center bg-white p-8">
                <EmptyState icon={MapPin} title="Location not set for this shop yet">
                  Directions are unavailable until the shop pins its location.
                </EmptyState>
              </div>
            )}
            <div className="pointer-events-none absolute inset-0">
              <div className="pointer-events-auto absolute bottom-6 left-6 w-[min(360px,calc(100%-3rem))]">
                <ShopMapInfoCard shop={shop} directionsUrl={directionsUrl} telHref={telHref} />
              </div>
            </div>
          </div>
        </aside>
      </div>
    </div>
  );
}

// ── Router entry point ───────────────────────────────────────────────────────
export default function PublicShopsPage() {
  return (
    <Routes>
      <Route index element={<ShopListPage />} />
      <Route path=":shopId" element={<ShopDetailPage />} />
    </Routes>
  );
}
