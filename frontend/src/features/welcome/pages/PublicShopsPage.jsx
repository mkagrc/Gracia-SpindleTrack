/**
 * Public shop directory — no login required.
 * Routes:
 *   /shops          → ShopListPage
 *   /shops/:shopId  → ShopDetailPage
 */
import { lazy, Suspense, useEffect, useMemo, useRef, useState } from 'react';
import { Link, Route, Routes, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft, ArrowRight, ChevronRight, Clock, LoaderCircle,
  MapPin, Maximize2, Navigation, Phone, Search, Shirt, Star, Store, X,
} from 'lucide-react';

import api from '@shared/services/api.js';
import { getShopDetail, getNearbyGrouped, getShopRatings, reverseGeocode, searchShops } from '@shared/services/publicShopDirectory.js';
import { normalizePublicShopDetail, normalizePublicShopList, normalizePublicNearbyResult } from '@shared/utils/orderPageData.js';
import { isValidPhCoordinate, phCoordinateIssue } from '@shared/utils/philippines.js';
import { buildDirectionsUrl, buildViewOnMapUrl, formatShopAddress, hasExactLocation } from '@shared/utils/maps.js';
import { formatPeso } from '@shared/utils/formatters.js';
import { formatKgValue } from '@shared/utils/orderPricing.js';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import ShopImage from '@shared/components/ShopImage.jsx';
import { useAuth } from '@shared/services/AuthContext.jsx';
import { CEBU_MUNICIPALITIES } from '@shared/utils/cebuMunicipalities.js';
import { groupServicesByCategory, serviceUnitLabel } from '@shared/utils/shopDetail.js';
import { DAY_SHORT, formatClock, normalizeSchedule, shopOpenNow, todayLabel, weeklyHours } from '@shared/utils/openHours.js';
import {
  DIRECTIONS_MESSAGES,
  afterDirectionsGps,
  createDirectionsProfileCache,
  currentGpsPosition,
  directionsPlan,
  normalizePrecision,
  openDirectionsTab,
  savedDirectionsHref,
} from '@features/customer/utils/directionsStartPoint.js';

const ShopDirectoryMap = lazy(() => import('@features/welcome/components/ShopDirectoryMap.jsx'));

/* ── shared helpers ───────────────────────────────────────────────────────── */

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

function startingPriceFromServices(services) {
  const prices = (Array.isArray(services) ? services : [])
    .map((service) => Number(service.referencePrice))
    .filter((value) => Number.isFinite(value));
  return prices.length ? Math.min(...prices) : null;
}

function areaFromAddress(shop) {
  const first = String(shop?.address || '').split(',')[0].trim();
  return first || formatMunicipalityProvince(shop) || 'Location not set';
}

function matchesQuery(shop, query) {
  const term = query.trim().toLowerCase();
  if (!term) return true;
  return [shop.name, shop.address, shop.municipality, shop.province]
    .filter(Boolean)
    .some((value) => String(value).toLowerCase().includes(term));
}

/* Public shop summaries omit catalog prices, so load each visible shop's detail once
   and reuse it for the card starting price and the map popup services. */
const detailCache = new Map();

const readProfileLocation = () => api.get('/api/me/profile').then(({ data }) => data);

/* One profile read per signed-in session: it supplies locationPrecision (and a
   saved pin when the session payload has none) without polling. */
const directionsProfiles = createDirectionsProfileCache(readProfileLocation);

function useDirectionsProfile(session) {
  const signedIn = Boolean(session);
  const sessionKey = session?.userId || '';
  const [profile, setProfile] = useState(undefined);

  useEffect(() => {
    if (!signedIn) { setProfile(undefined); return undefined; }
    let active = true;
    setProfile(undefined);
    directionsProfiles.load(session).then((data) => { if (active) setProfile(data || null); });
    return () => { active = false; };
  }, [signedIn, sessionKey]);

  return useMemo(() => {
    if (!signedIn) return { signedIn: false, location: null, precision: '', ensureProfile: null };
    const loaded = profile !== undefined;
    return {
      signedIn: true,
      location: loaded ? (profile || session) : session,
      precision: loaded ? normalizePrecision(profile?.locationPrecision) : '',
      ensureProfile: () => directionsProfiles.load(session),
    };
  }, [signedIn, profile, sessionKey, session]);
}

function useDirectionsStart(shop, directions) {
  const plan = directionsPlan(directions);
  const [gps, setGps] = useState({ status: 'idle', message: '', href: '', profilePath: '' });
  const shopKey = shop?.shopId || '';

  useEffect(() => {
    setGps({ status: 'idle', message: '', href: '', profilePath: '' });
  }, [shopKey]);

  const runGps = async ({ ignoreSaved = false } = {}) => {
    if (gps.status === 'loading') return;
    setGps({ status: 'loading', message: '', href: '', profilePath: '' });
    const profile = await directions.ensureProfile?.();
    const resolved = profile
      ? directionsPlan({
        signedIn: true,
        location: profile,
        precision: normalizePrecision(profile.locationPrecision),
      })
      : plan;
    if (!ignoreSaved && resolved.mode === 'saved') {
      setGps({ status: 'idle', message: '', href: '', profilePath: '' });
      return;
    }
    const outcome = afterDirectionsGps(ignoreSaved ? plan : resolved, await currentGpsPosition());
    if (outcome.mode === 'current') {
      const href = buildDirectionsUrl(shop, outcome.origin);
      const opened = openDirectionsTab(href);
      setGps({ status: opened ? 'opened' : 'blocked', message: outcome.message, href, profilePath: '' });
      return;
    }
    setGps({ status: 'failed', message: outcome.message, href: '', profilePath: outcome.profilePath || '' });
  };

  const href = plan.mode === 'saved'
    ? savedDirectionsHref(shop, plan)
    : plan.mode === 'guest'
      ? buildDirectionsUrl(shop)
      : gps.href;

  const message = plan.mode === 'saved'
    ? (gps.status === 'idle' || gps.status === 'loading' ? plan.message : gps.message)
    : gps.message;

  return {
    plan,
    href,
    message,
    profilePath: gps.profilePath,
    busy: gps.status === 'loading',
    blocked: gps.status === 'blocked',
    runGps,
  };
}

function useShopDetails(shops) {
  const [, setVersion] = useState(0);
  const ids = (shops || []).map((shop) => shop.shopId).filter(Boolean).join('|');
  useEffect(() => {
    if (!ids) return undefined;
    const missing = ids.split('|').filter((id) => !detailCache.has(id));
    if (!missing.length) return undefined;
    let active = true;
    Promise.allSettled(missing.map((id) => getShopDetail(id)
      .then((data) => detailCache.set(id, normalizePublicShopDetail(data)))))
      .then(() => { if (active) setVersion((value) => value + 1); });
    return () => { active = false; };
  }, [ids]);
  return (id) => detailCache.get(id);
}

function LoadingSpinner({ label = 'Loading…' }) {
  return (
    <div className="flex items-center justify-center gap-3 py-16 text-sm text-slate-500" role="status">
      <LoaderCircle size={20} className="animate-spin text-brand" aria-hidden="true" />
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

/* ── directory list ───────────────────────────────────────────────────────── */

function ShopCard({ shop, details, selected, onHover, onLeave, directions }) {
  const dist = distanceLabel(shop.distanceKm);
  const locationText = formatMunicipalityProvince(shop);
  const price = startingPriceFromServices(details?.services);
  const openState = shopOpenNow(details?.openHours);
  const pinIssue = phCoordinateIssue(shop.latitude, shop.longitude);
  const start = useDirectionsStart(shop, directions);
  const directionsAvailable = Boolean(buildDirectionsUrl(shop));
  const ratingCount = Number(shop.ratingCount) || 0;
  const ratingAverage = Number(shop.ratingAverage) || 0;
  return (
    <div
      className={`shop-card group ${selected ? 'is-selected' : ''}`}
      onMouseEnter={() => onHover?.(shop.shopId)}
      onMouseLeave={() => onLeave?.()}
    >
      <Link
        to={`/shops/${shop.shopId}`}
        onFocus={() => onHover?.(shop.shopId)}
        onBlur={() => onLeave?.()}
        className="shop-card-link"
      >
        <ShopImage shop={shop} />
        <div className="shop-card-body">
          <div className="flex items-start gap-3">
            <div className="min-w-0 flex-1">
              <h3 className="truncate font-semibold text-ink transition group-hover:text-[#1D4ED8]">{shop.name}</h3>
              <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
                {openState === true && <span className="status-pill status-pill-active"><span className="status-dot" aria-hidden="true" />Open now</span>}
                {openState === false && <span className="status-pill status-pill-closed"><span className="h-1.5 w-1.5 rounded-full bg-slate-400" aria-hidden="true" />Closed</span>}
                {openState == null && <span className="status-pill status-pill-neutral">Hours not set</span>}
                {locationText && <span className="status-pill status-pill-neutral">{locationText}</span>}
                {pinIssue && <span className="status-pill status-pill-neutral">Location not set</span>}
                {dist && <span className="text-[11px] font-semibold text-[#1D4ED8]">{dist}</span>}
              </div>
            </div>
          </div>
          <p className="mt-3 flex items-start gap-2 text-sm leading-5 text-slate-600">
            <MapPin size={14} className="mt-0.5 shrink-0 text-slate-400" aria-hidden="true" />
            <span className="line-clamp-2">{formatShopAddress(shop) || '\u2014'}</span>
          </p>
          {pinIssue && (shop.address || shop.municipality) && (
            <p className="mt-1 text-xs font-medium text-amber-700">Pin not set by the owner</p>
          )}
          {shop.contactNumber && (
            <p className="mt-2 flex items-center gap-2 text-sm text-slate-500">
              <Phone size={13} className="shrink-0 text-slate-400" aria-hidden="true" />
              {shop.contactNumber}
            </p>
          )}
          <p className="mt-2 flex items-center gap-1.5 text-xs">
            {ratingCount > 0 ? (
              <>
                <Star size={13} className="fill-amber-400 text-amber-400" aria-hidden="true" />
                <span className="font-semibold text-ink">{ratingAverage.toFixed(1)}</span>
                <span className="text-slate-500">({ratingCount} review{ratingCount === 1 ? '' : 's'})</span>
              </>
            ) : <span className="text-slate-400">No ratings yet</span>}
          </p>
          <div className="mt-auto flex flex-wrap items-center justify-between gap-3 pt-4">
            {price != null ? (
              <p className="text-[11px] font-bold uppercase tracking-[0.08em] text-slate-400">Starting at <span className="ml-1 text-base font-bold normal-case tracking-normal text-ink">{formatPeso(price)}</span></p>
            ) : <span />}
            <span className="inline-flex min-h-9 items-center gap-1 rounded-full bg-[#EAF2FE] px-3 text-xs font-semibold text-[#1D4ED8] transition group-hover:bg-[#DBEAFE]">
              View shop <ArrowRight size={13} aria-hidden="true" className="transition-transform group-hover:translate-x-0.5" />
            </span>
          </div>
        </div>
      </Link>
      {directionsAvailable && (
        <div className="shop-card-footer">
          <div className="flex min-w-0 flex-col items-start gap-1">
            {start.plan.mode === 'gps' ? (
              <button
                type="button"
                onClick={() => { void start.runGps(); }}
                disabled={start.busy}
                className="shop-card-directions cursor-pointer bg-white disabled:opacity-60"
                title={hasExactLocation(shop) ? 'Open driving directions' : 'Directions use the shop address; the pin is not set'}
              >
                {start.busy ? <LoaderCircle size={13} className="animate-spin" aria-hidden="true" /> : <Navigation size={13} aria-hidden="true" />}
                Get directions
              </button>
            ) : (
              <a
                href={start.href}
                target="_blank"
                rel="noopener noreferrer"
                className="shop-card-directions"
                title={hasExactLocation(shop) ? 'Open driving directions' : 'Directions use the shop address; the pin is not set'}
              >
                <Navigation size={13} aria-hidden="true" />
                Get directions
              </a>
            )}
            {start.blocked && start.href && (
              <a href={start.href} target="_blank" rel="noopener noreferrer" className="text-[11px] font-semibold text-[#1D4ED8] underline underline-offset-2">
                {DIRECTIONS_MESSAGES.OPEN}
              </a>
            )}
            {start.message && (
              <span className="text-[11px] font-medium leading-4 text-slate-500">
                {start.profilePath
                  ? <>Set your address in your <Link to={start.profilePath} className="font-semibold text-[#1D4ED8] underline underline-offset-2">profile</Link></>
                  : start.message}
              </span>
            )}
            {start.plan.mode === 'saved' && (
              <button
                type="button"
                onClick={() => { void start.runGps({ ignoreSaved: true }); }}
                disabled={start.busy}
                className="text-[11px] font-semibold text-[#1D4ED8] underline underline-offset-2 disabled:opacity-60"
              >
                {start.busy ? DIRECTIONS_MESSAGES.BUSY : DIRECTIONS_MESSAGES.USE_CURRENT}
              </button>
            )}
          </div>
          {!hasExactLocation(shop) && <span className="shop-card-directions-hint">Approximate location</span>}
        </div>
      )}
    </div>
  );
}

function HowItWorks() {
  const steps = [
    { title: 'Find a nearby shop', body: 'Search the directory or use your location to see active shops around you.' },
    { title: 'Drop off your laundry', body: 'Visit the shop and hand over your load. Staff record the order and its weight.' },
    { title: 'Track and pay', body: 'Follow progress and settle payment online or when you claim your clothes.' },
  ];
  return (
    <section className="how-it-works-card">
      <h2 className="text-sm font-bold text-white">How it works</h2>
      <ol className="mt-4 space-y-4">
        {steps.map((step, index) => (
          <li key={step.title} className="flex gap-3">
            <span aria-hidden="true" className="grid h-7 w-7 shrink-0 place-items-center rounded-full bg-white/12 text-xs font-bold text-cyan-200">{index + 1}</span>
            <div>
              <p className="text-sm font-semibold text-white">{step.title}</p>
              <p className="mt-0.5 text-xs leading-5 text-white/60">{step.body}</p>
            </div>
          </li>
        ))}
      </ol>
    </section>
  );
}

export function ShopListPage() {
  const { session } = useAuth();
  const directions = useDirectionsProfile(session);
  const [searchParams] = useSearchParams();
  const appliedUrlSearch = useRef(false);
  const [query, setQuery] = useState('');
  const [submitted, setSubmitted] = useState('');
  const [callerCoords, setCallerCoords] = useState(null);
  const [geoStatus, setGeoStatus] = useState('');
  const [geoBusy, setGeoBusy] = useState(false);
  const [showMunicipalityFallback, setShowMunicipalityFallback] = useState(false);
  const [manualMunicipality, setManualMunicipality] = useState('');
  const [nearbyResult, setNearbyResult] = useState(null);
  const [nearbyLoading, setNearbyLoading] = useState(false);
  const [page, setPage] = useState(0);
  const [shops, setShops] = useState(null);
  const [loading, setLoading] = useState(false);
  const [selectedShopId, setSelectedShopId] = useState(null);
  const [hoveredShopId, setHoveredShopId] = useState(null);
  const [mapExpanded, setMapExpanded] = useState(false);
  const [error, setError] = useState('');
  const navigate = useNavigate();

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
      setSelectedShopId(null);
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
    setSelectedShopId(null);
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
        if (!isValidPhCoordinate(coords.lat, coords.lng)) {
          setCallerCoords(null);
          setNearbyResult(null);
          setShowMunicipalityFallback(true);
          setGeoStatus('Your location appears to be outside the Philippines. Choose your municipality below to browse shops.');
          setGeoBusy(false);
          return;
        }
        setCallerCoords(coords);
        let detectedMunicipality = '';
        try {
          const geo = await reverseGeocode(coords);
          detectedMunicipality = geo?.municipality || '';
        } catch {
          detectedMunicipality = '';
        }
        if (!detectedMunicipality) setShowMunicipalityFallback(true);
        await loadNearby({ lat: coords.lat, lng: coords.lng, municipality: detectedMunicipality });
        if (!detectedMunicipality) {
          setGeoStatus('Could not detect your municipality automatically. Showing nearby shops — select your municipality below for grouped results.');
        }
        setGeoBusy(false);
      },
      (err) => {
        setShowMunicipalityFallback(true);
        if (err?.code === 1) setGeoStatus('Location permission was denied. Select your municipality below to find nearby shops.');
        else if (err?.code === 3) setGeoStatus('Location request timed out. Select your municipality below to find nearby shops.');
        else setGeoStatus('Your location could not be determined. Select your municipality below to find nearby shops.');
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

  useEffect(() => {
    if (!mapExpanded) return undefined;
    const onKey = (event) => { if (event.key === 'Escape') setMapExpanded(false); };
    document.addEventListener('keydown', onKey);
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = previousOverflow;
    };
  }, [mapExpanded]);

  const directoryShops = nearbyResult
    ? [...nearbyResult.ownMunicipalityShops, ...nearbyResult.nearbyGroups.flatMap((group) => group.shops)]
    : (shops || []);
  const getDetails = useShopDetails(directoryShops);
  const queried = directoryShops.filter((shop) => matchesQuery(shop, query));
  const visibleShops = selectedShopId
    ? queried.filter((shop) => shop.shopId === selectedShopId)
    : queried;
  const ownMunicipalityIds = new Set((nearbyResult?.ownMunicipalityShops || []).map((shop) => shop.shopId));
  const ownVisible = visibleShops.filter((shop) => ownMunicipalityIds.has(shop.shopId));
  const mapShops = directoryShops.map((shop) => {
    const details = getDetails(shop.shopId);
    return {
      ...shop,
      services: details?.services || [],
      openHours: details?.openHours || [],
    };
  });
  const locatedCount = directoryShops.filter((shop) => isValidPhCoordinate(shop.latitude, shop.longitude)).length;
  const missingPinCount = directoryShops.length - locatedCount;
  const mapProps = {
    shops: mapShops,
    selectedShopId,
    highlightShopId: hoveredShopId,
    onSelect: (shopId) => setSelectedShopId((current) => current === shopId ? null : shopId),
    onView: (shopId) => navigate(`/shops/${shopId}`),
    userCoords: callerCoords,
    directions,
  };

  return (
    <div className="min-h-full bg-[#F1F6FB] pb-10">
      <div className="mx-auto w-full max-w-[1240px] px-4 pt-6 sm:px-6 lg:px-8">
        <section className="directory-hero">
          <span aria-hidden="true" className="directory-orb directory-orb-1" />
          <span aria-hidden="true" className="directory-orb directory-orb-2" />
          <div className="mb-4">
            <button
              type="button"
              onClick={() => navigate(session?.role === 'CUSTOMER' ? '/customer' : '/')}
              className="glass-pill inline-flex min-h-9 items-center gap-1.5 rounded-full px-3.5 text-xs font-semibold text-white hover:bg-white/25"
            >
              <ArrowLeft size={14} aria-hidden="true" />Back
            </button>
          </div>
          <span className="directory-eyebrow">Shop directory</span>
          <h1 className="mt-3 text-3xl font-extrabold tracking-tight text-white sm:text-4xl">Find a laundry shop</h1>
          <p className="mt-2 max-w-2xl text-sm leading-6 text-white/70">
            Only active, platform-verified shops are listed. Search by name or address, or use your location to find the closest shops.
          </p>
          <form onSubmit={handleSearch} className="mt-6 flex flex-col gap-2 rounded-2xl bg-white p-2 shadow-xl sm:flex-row sm:items-center">
            <label className="relative min-w-0 flex-1">
              <span className="sr-only">Search shops by name, municipality, or city</span>
              <Search size={17} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" aria-hidden="true" />
              <input
                value={query}
                onChange={(event) => { setQuery(event.target.value); setSelectedShopId(null); }}
                placeholder="Search shop name, municipality, or city…"
                className="min-h-11 w-full rounded-xl border-0 bg-transparent pl-10 pr-3 text-sm text-ink outline-none placeholder:text-slate-400 focus:ring-0"
              />
            </label>
            <div className="flex flex-col gap-2 sm:flex-row">
              <button
                type="button"
                onClick={nearMeActive ? clearNearMe : handleNearMe}
                disabled={geoBusy}
                className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#EAF2FE] px-4 text-sm font-semibold text-[#1D4ED8] transition hover:bg-[#DBEAFE] disabled:opacity-60"
              >
                {geoBusy ? <LoaderCircle size={16} className="animate-spin" /> : <Navigation size={16} />}
                {nearMeActive ? 'Clear near me' : 'Near me'}
              </button>
              <button type="submit" className="btn-customer min-h-11 rounded-xl px-5 text-sm">
                <Search size={16} />Find a shop
              </button>
            </div>
          </form>
        </section>

        {geoStatus && (
          <p role="status" className="mt-4 rounded-xl bg-white px-4 py-2.5 text-sm text-[#1D4ED8] shadow-sm">{geoStatus}</p>
        )}

        {(showMunicipalityFallback || nearbyResult) && (
          <div className="bento-card mt-4">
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
          </div>
        )}

        {error && (
          <div className="mt-4">
            <ErrorMessage
              message={error}
              onRetry={() => (nearMeActive ? loadNearby({ lat: callerCoords?.lat, lng: callerCoords?.lng, municipality: manualMunicipality }) : fetchShops(submitted, page))}
            />
          </div>
        )}

        {isBusy ? <LoadingSpinner label="Finding shops…" /> : (
          <div className="mt-6 grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,440px)]">
            <div className="min-w-0">
              <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
                <h2 className="flex items-center gap-2 text-lg font-bold text-ink">
                  Active shops
                  <span className="inline-flex min-h-6 items-center rounded-full bg-white px-2.5 text-xs font-semibold text-slate-500 shadow-sm">{visibleShops.length} shops</span>
                </h2>
                {selectedShopId && (
                  <button type="button" onClick={() => setSelectedShopId(null)} className="filter-chip is-active">
                    Showing pinned shop · Show all
                  </button>
                )}
              </div>

              {nearbyResult ? (
                <div className="space-y-8">
                  {ownVisible.length > 0 && (
                    <section>
                      <h3 className="text-sm font-bold uppercase tracking-wide text-[#1D4ED8]">
                        {nearbyResult.customerMunicipality ? `Shops near me (${nearbyResult.customerMunicipality})` : 'Shops near your location'}
                      </h3>
                      <div className="mt-3 grid gap-4 sm:grid-cols-2">
                        {ownVisible.map((shop) => (
                          <ShopCard
                            key={shop.shopId}
                            shop={shop}
                            details={getDetails(shop.shopId)} directions={directions}
                            selected={selectedShopId === shop.shopId}
                            onHover={() => setHoveredShopId(shop.shopId)}
                            onLeave={() => setHoveredShopId(null)}
                          />
                        ))}
                      </div>
                    </section>
                  )}
                  {nearbyResult.nearbyGroups.map((group) => {
                    const groupIds = new Set(group.shops.map((shop) => shop.shopId));
                    const groupShops = visibleShops.filter((shop) => groupIds.has(shop.shopId));
                    if (!groupShops.length) return null;
                    return (
                      <section key={group.municipality}>
                        <h3 className="text-sm font-bold uppercase tracking-wide text-[#1D4ED8]">Shops in {group.municipality}</h3>
                        <div className="mt-3 grid gap-4 sm:grid-cols-2">
                          {groupShops.map((shop) => (
                            <ShopCard
                              key={shop.shopId}
                              shop={shop}
                              details={getDetails(shop.shopId)} directions={directions}
                              selected={selectedShopId === shop.shopId}
                              onHover={() => setHoveredShopId(shop.shopId)}
                              onLeave={() => setHoveredShopId(null)}
                            />
                          ))}
                        </div>
                      </section>
                    );
                  })}
                  {!queried.length && (
                    <div className="rounded-3xl border border-dashed border-slate-200 bg-white px-6 py-10 text-center text-sm text-slate-500">
                      No nearby shops match this search. Try another municipality or clear the search.
                    </div>
                  )}
                </div>
              ) : (
                <>
                  {shops?.length === 0 ? (
                    <div className="rounded-3xl border border-dashed border-slate-200 bg-white px-6 py-12 text-center">
                      <span className="mx-auto grid h-12 w-12 place-items-center rounded-2xl bg-[#EAF2FE] text-[#1D4ED8]">
                        <Store size={22} aria-hidden="true" />
                      </span>
                      <h2 className="mt-4 text-base font-semibold text-slate-900">No shops found</h2>
                      <p className="mx-auto mt-2 max-w-sm text-sm leading-6 text-slate-500">
                        {submitted ? `No active shops match "${submitted}".` : 'No active shops are listed yet.'} Try a different search or use Near&nbsp;me.
                      </p>
                    </div>
                  ) : !visibleShops.length ? (
                    <div className="rounded-3xl border border-dashed border-slate-200 bg-white px-6 py-10 text-center text-sm text-slate-500">
                      No shops on this page match &ldquo;{query}&rdquo;.
                    </div>
                  ) : (
                    <div className="grid gap-4 sm:grid-cols-2">
                      {visibleShops.map((shop) => (
                        <ShopCard
                          key={shop.shopId}
                          shop={shop}
                          details={getDetails(shop.shopId)} directions={directions}
                          selected={selectedShopId === shop.shopId}
                          onHover={() => setHoveredShopId(shop.shopId)}
                          onLeave={() => setHoveredShopId(null)}
                        />
                      ))}
                    </div>
                  )}

                  {(shops?.length > 0 || page > 0) && (
                    <div className="mt-8 flex items-center justify-between gap-3">
                      <button type="button" disabled={isFirstPage} onClick={() => setPage((p) => Math.max(0, p - 1))} className="btn-secondary min-h-9 px-4 text-sm">
                        <ArrowLeft size={15} />Previous
                      </button>
                      <span className="text-sm text-slate-500">Page {page + 1}</span>
                      <button type="button" disabled={isLastPage} onClick={() => setPage((p) => p + 1)} className="btn-secondary min-h-9 px-4 text-sm">
                        Next <ArrowRight size={15} />
                      </button>
                    </div>
                  )}
                </>
              )}
            </div>

            <aside className="space-y-4 lg:sticky lg:top-6">
              <section className="map-card">
                <div className="map-card-head">
                  <div className="min-w-0">
                    <h2 className="text-sm font-bold text-ink">Shop locations</h2>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {locatedCount} pinned{missingPinCount > 0 ? ` · ${missingPinCount} without pin` : ''}
                    </p>
                  </div>
                  {locatedCount > 0 && (
                    <button type="button" onClick={() => setMapExpanded(true)} className="map-expand-button" aria-label="Expand shop map">
                      <Maximize2 size={14} aria-hidden="true" />Expand
                    </button>
                  )}
                </div>
                <div className="map-card-body">
                  {locatedCount ? (
                    <Suspense fallback={<div className="grid h-full place-items-center bg-slate-50 text-sm text-slate-400">Loading map…</div>}>
                      <ShopDirectoryMap {...mapProps} />
                    </Suspense>
                  ) : (
                    <div className="grid h-full place-items-center bg-slate-50 p-8 text-center text-sm text-slate-500">
                      None of the listed shops has a valid Philippines pin yet.
                    </div>
                  )}
                </div>
                {missingPinCount > 0 && (
                  <p className="border-t border-line px-4 py-2.5 text-xs text-slate-500">
                    {missingPinCount} shop{missingPinCount === 1 ? '' : 's'} without a pin {missingPinCount === 1 ? 'is' : 'are'} not shown on the map.
                  </p>
                )}
              </section>
              <HowItWorks />
            </aside>
          </div>
        )}
      </div>

      {mapExpanded && (
        <div className="map-expand-backdrop" role="dialog" aria-modal="true" aria-label="Expanded shop map" onMouseDown={(event) => { if (event.target === event.currentTarget) setMapExpanded(false); }}>
          <div className="map-expand-panel">
            <div className="map-expand-head">
              <div className="min-w-0">
                <h2 className="text-base font-bold text-ink">Shop locations</h2>
                <p className="mt-0.5 text-xs text-slate-500">Philippines only · {locatedCount} pinned</p>
              </div>
              <button type="button" onClick={() => setMapExpanded(false)} className="map-expand-close" aria-label="Close expanded map">
                <X size={18} aria-hidden="true" />Close
              </button>
            </div>
            <div className="map-expand-body">
              <Suspense fallback={<div className="grid h-full place-items-center bg-slate-50 text-sm text-slate-400">Loading map…</div>}>
                <ShopDirectoryMap
                  {...mapProps}
                  onView={(shopId) => { setMapExpanded(false); navigate(`/shops/${shopId}`); }}
                />
              </Suspense>
            </div>
          </div>
        </div>
      )}
      <footer className="shop-footer-bar mx-auto mt-10 w-full max-w-[1240px] rounded-2xl px-6 py-4 text-center text-xs text-white/70">
        SpindleTrack · Laundry operations
      </footer>
    </div>
  );
}

/* ── shop detail ─────────────────────────────────────────────────────────── */

const SHOP_DETAIL_TABS = [
  { id: 'services', label: 'Services' },
  { id: 'add-ons', label: 'Add-ons' },
  { id: 'location', label: 'Location' },
  { id: 'reviews', label: 'Reviews' },
];

function WeeklyHours({ openHours }) {
  const week = weeklyHours(openHours);
  if (!week) {
    return <p className="mt-3 rounded-xl bg-slate-50 px-4 py-3 text-sm text-slate-500">Hours not set</p>;
  }
  return (
    <ul className="mt-3 divide-y divide-line/70">
      {week.map((row) => (
        <li key={row.day} className={`flex items-center justify-between gap-3 py-2 text-sm ${row.closed ? 'text-slate-400' : 'text-ink'}`}>
          <span className="font-medium">{row.label}</span>
          <span className="tabular-nums">{row.closed ? 'Closed' : `${formatClock(row.open)} – ${formatClock(row.close)}`}</span>
        </li>
      ))}
    </ul>
  );
}

function OpenHoursBadge({ openHours }) {
  const state = shopOpenNow(openHours);
  if (state == null) return <span className="status-pill status-pill-neutral">Hours not set</span>;
  return state
    ? <span className="status-pill status-pill-active"><span className="status-dot" aria-hidden="true" />Open now</span>
    : <span className="status-pill status-pill-closed"><span className="h-1.5 w-1.5 rounded-full bg-slate-400" aria-hidden="true" />Closed</span>;
}

function StarsRow({ value, size = 15 }) {
  const rounded = Math.round(Number(value) || 0);
  return (
    <span className="inline-flex items-center gap-0.5 text-amber-500" aria-hidden="true">
      {[1, 2, 3, 4, 5].map((index) => (
        <Star key={index} size={size} fill={index <= rounded ? 'currentColor' : 'none'} strokeWidth={1.8} />
      ))}
    </span>
  );
}

function reviewDateLabel(value) {
  if (!value) return '';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? '' : new Intl.DateTimeFormat('en-PH', { dateStyle: 'medium' }).format(date);
}

function ReviewsPanel({ shopId }) {
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [animated, setAnimated] = useState(false);

  useEffect(() => {
    let active = true;
    setLoading(true); setError(''); setAnimated(false); setSummary(null);
    getShopRatings(shopId)
      .then((data) => { if (active) setSummary(data); })
      .catch((err) => { if (active) setError(err.message || 'Could not load reviews.'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [shopId, reload]);

  useEffect(() => {
    if (!summary) return undefined;
    const timer = window.setTimeout(() => setAnimated(true), 80);
    return () => window.clearTimeout(timer);
  }, [summary]);

  if (loading) return <LoadingSpinner label="Loading reviews…" />;
  if (error) return <ErrorMessage message={error} onRetry={() => setReload((value) => value + 1)} />;

  const reviews = Array.isArray(summary?.reviews) ? summary.reviews : [];
  const count = Number(summary?.count) || 0;
  const average = Number(summary?.average) || 0;
  const shown = reviews.length;
  const distribution = [5, 4, 3, 2, 1].map((star) => ({
    star,
    count: reviews.filter((review) => Number(review.stars) === star).length,
  }));

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-5 rounded-2xl bg-[#F8FBFD] p-5 sm:flex-row sm:items-center">
        <div className="text-center sm:w-44">
          <p className="text-4xl font-extrabold tracking-tight text-ink">{count ? average.toFixed(1) : '\u2014'}</p>
          <div className="mt-1 flex justify-center"><StarsRow value={average} size={17} /></div>
          <p className="mt-1.5 text-xs text-slate-500">{count ? `${count} rating${count === 1 ? '' : 's'}` : 'No ratings yet'}</p>
        </div>
        <div className="flex-1 space-y-1.5">
          {distribution.map((row) => (
            <div key={row.star} className="flex items-center gap-2 text-[11px] text-slate-500">
              <span className="w-6 shrink-0 text-right tabular-nums">{row.star}&#9733;</span>
              <span className="h-2 flex-1 overflow-hidden rounded-full bg-[#E6EEF6]">
                <span
                  className="rating-dist-fill block h-full rounded-full bg-gradient-to-r from-[#FBBF24] to-[#F59E0B]"
                  style={{ width: animated && shown ? `${(row.count / shown) * 100}%` : '0%' }}
                />
              </span>
              <span className="w-6 shrink-0 tabular-nums">{row.count}</span>
            </div>
          ))}
          <p className="pt-1 text-[10.5px] text-slate-400">Breakdown of the recent reviews shown below.</p>
        </div>
      </div>

      {reviews.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-line bg-white px-5 py-10 text-center">
          <Star size={22} className="mx-auto text-slate-300" aria-hidden="true" />
          <p className="mt-2 text-sm font-semibold text-slate-600">No ratings yet</p>
          <p className="mt-1 text-xs text-slate-500">Reviews appear here after customers claim their orders and rate the shop.</p>
        </div>
      ) : (
        <ul className="divide-y divide-line/70">
          {reviews.map((review, index) => (
            <li key={`${review.customerName || 'review'}-${index}`} className="flex gap-3 py-4">
              <span className="shop-avatar-tile h-10 w-10 shrink-0 text-xs" aria-hidden="true">{shopInitials(review.customerName)}</span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <p className="text-sm font-semibold text-ink">{review.customerName || 'Customer'}</p>
                  <time className="text-[11px] text-slate-400">{reviewDateLabel(review.createdAt)}</time>
                </div>
                <div className="mt-0.5"><StarsRow value={Number(review.stars) || 0} size={13} /><span className="sr-only">{review.stars} out of 5 stars</span></div>
                {review.comment && <p className="mt-1.5 break-words text-sm leading-6 text-slate-600">{review.comment}</p>}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function ShopDetailPage() {
  const { session } = useAuth();
  const { shopId } = useParams();
  const [shop, setShop] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [activeTab, setActiveTab] = useState('services');
  const directionsContext = useDirectionsProfile(session);
  const shopDirections = useDirectionsStart(shop, directionsContext);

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

  if (loading) {
    return (
      <div className="min-h-full bg-[#F1F6FB] px-5 py-8">
        <div className="mx-auto w-full max-w-[1180px]" aria-busy="true" aria-label="Loading shop details">
          <div className="h-48 rounded-[24px] bg-slate-200/70" />
          <div className="mt-6 grid gap-6 lg:grid-cols-[minmax(0,1.62fr)_minmax(0,1fr)]">
            <div className="h-[520px] rounded-[24px] bg-white/80" />
            <div className="h-[520px] rounded-[24px] bg-white/80" />
          </div>
        </div>
      </div>
    );
  }

  if (error || !shop) {
    return (
      <div className="min-h-full bg-[#F1F6FB] px-5 py-8">
        <div className="mx-auto w-full max-w-3xl">
          <Link to="/shops" className="inline-flex min-h-11 items-center gap-2 text-sm font-semibold text-[#1D4ED8] hover:text-[#2563EB]">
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

  const hasCoords = isValidPhCoordinate(shop.latitude, shop.longitude);
  const hasAddress = Boolean(shop.address || shop.municipality);
  const directionsUrl = buildDirectionsUrl(shop) || null;
  const telHref = shop.contactNumber ? `tel:${String(shop.contactNumber).replace(/[^\d+]/g, '')}` : null;
  const areaLabel = formatMunicipalityProvince(shop);
  const serviceGroups = groupServicesByCategory(shop.services);
  const addOns = (Array.isArray(shop.addOns) ? shop.addOns : []).filter((item) => item && item.active !== false);
  const schedule = normalizeSchedule(shop.openHours);
  const hasHours = Array.isArray(shop.openHours) && shop.openHours.length > 0;

  return (
    <div className="min-h-full bg-[#F1F6FB] pb-10">
      <div className="mx-auto w-full max-w-[1180px] px-4 pt-6 sm:px-6 lg:px-8">
        <section className="shop-hero">
          <span aria-hidden="true" className="directory-orb directory-orb-1" />
          <span aria-hidden="true" className="directory-orb directory-orb-2" />
          <Link to="/shops" className="glass-pill inline-flex min-h-9 items-center gap-1.5 rounded-full px-3.5 text-xs font-semibold text-white">
            <ArrowLeft size={14} aria-hidden="true" />Back to shops
          </Link>
          <div className="mt-5 flex flex-col gap-6 lg:flex-row lg:items-start lg:justify-between">
            <div className="flex min-w-0 items-start gap-4">
              <ShopAvatar shop={shop} size="xl" className="shadow-lg" />
              <div className="min-w-0">
                <h1 className="text-3xl font-extrabold leading-tight tracking-tight text-white sm:text-4xl">{shop.name}</h1>
                <div className="mt-2 flex flex-wrap items-center gap-2">
                  <span className="status-pill status-pill-cyan">Active shop</span>
                  {areaLabel && <span className="glass-pill inline-flex min-h-6 items-center rounded-full px-2.5 text-xs font-semibold text-white/90">{areaLabel}</span>}
                  {Number(shop.ratingCount) > 0 ? (
                    <span className="glass-pill inline-flex min-h-6 items-center gap-1 rounded-full px-2.5 text-xs font-semibold text-white/90">
                      <Star size={11} className="fill-amber-300 text-amber-300" aria-hidden="true" />
                      {Number(shop.ratingAverage || 0).toFixed(1)} · {shop.ratingCount} review{Number(shop.ratingCount) === 1 ? '' : 's'}
                    </span>
                  ) : (
                    <span className="glass-pill inline-flex min-h-6 items-center rounded-full px-2.5 text-xs font-semibold text-white/70">No ratings yet</span>
                  )}
                </div>
                <div className="mt-4 flex flex-col gap-1.5 border-t border-white/15 pt-4 text-sm text-white/75 sm:flex-row sm:items-center sm:gap-5">
                  <span className="flex items-start gap-2"><MapPin size={15} className="mt-0.5 shrink-0" aria-hidden="true" />{formatShopAddress(shop) || 'Address not provided'}</span>
                  {shop.contactNumber && <a href={telHref} className="flex items-center gap-2 hover:text-white"><Phone size={14} aria-hidden="true" />{shop.contactNumber}</a>}
                </div>
              </div>
            </div>

            <div className="grid shrink-0 gap-3 sm:grid-cols-2 lg:w-[360px]">
              <div className="glass-stat">
                <p className="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-[0.12em] text-cyan-200"><MapPin size={12} aria-hidden="true" />Location</p>
                <p className="mt-1.5 truncate text-sm font-semibold text-white">{areaFromAddress(shop)}</p>
                <p className="mt-0.5 truncate text-[11px] text-white/55">{formatMunicipalityProvince(shop) || 'Municipality not set'}</p>
              </div>
              <div className="glass-stat">
                <p className="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-[0.12em] text-cyan-200"><Clock size={12} aria-hidden="true" />Open hours</p>
                <p className="mt-1.5 text-sm font-semibold text-white">{todayLabel(shop.openHours)}</p>
                <div className="mt-1"><OpenHoursBadge openHours={shop.openHours} /></div>
                {hasHours && (
                  <details className="hours-details mt-1.5">
                    <summary className="cursor-pointer text-[11px] font-semibold text-cyan-200">Full week</summary>
                    <ul className="mt-2 space-y-1 rounded-xl bg-white/10 p-2 text-[11px] text-white/80">
                      {schedule.map((row) => (
                        <li key={row.day} className="flex justify-between gap-2">
                          <span>{DAY_SHORT[row.day]}</span>
                          <span className="tabular-nums">{row.closed ? 'Closed' : `${formatClock(row.open)} – ${formatClock(row.close)}`}</span>
                        </li>
                      ))}
                    </ul>
                  </details>
                )}
              </div>
            </div>
          </div>
        </section>

        <div className="mt-6 grid items-stretch gap-6 lg:grid-cols-[minmax(0,1.62fr)_minmax(0,1fr)]">
          <section className="bento-card flex min-w-0 flex-col p-5 sm:p-6">
            <div className="overflow-x-auto pb-1">
              <div className="tab-group" role="tablist" aria-label="Shop sections">
                {SHOP_DETAIL_TABS.map((tab) => (
                  <button
                    key={tab.id}
                    type="button"
                    role="tab"
                    aria-selected={activeTab === tab.id}
                    onClick={() => setActiveTab(tab.id)}
                    className={`tab-pill ${activeTab === tab.id ? 'is-active' : ''}`}
                  >
                    {tab.label}
                  </button>
                ))}
              </div>
            </div>

            <div key={activeTab} className="tab-panel-in mt-5 flex-1">
              {activeTab === 'services' && (
                serviceGroups.length === 0 ? (
                  <p className="rounded-2xl border border-dashed border-line bg-white px-5 py-8 text-center text-sm text-slate-500">
                    This shop has not published any services yet
                  </p>
                ) : (
                  <div className="space-y-7">
                    {serviceGroups.map((group) => (
                      <div key={group.category}>
                        <h3 className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">{group.category}</h3>
                        <ul className="mt-2 divide-y divide-line/70">
                          {group.services.map((svc, idx) => (
                            <li key={`${group.category}-${svc.name}-${idx}`} className="flex flex-wrap items-start justify-between gap-3 rounded-xl px-2 py-3.5 transition-colors hover:bg-[#F6FAFE]">
                              <div className="flex min-w-0 items-start gap-3">
                                <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-[#EAF2FE] text-[#1D4ED8]" aria-hidden="true"><Shirt size={18} /></span>
                                <div className="min-w-0">
                                  <p className="break-words font-semibold text-ink">{svc.name}</p>
                                  <p className="mt-0.5 text-xs text-slate-500">
                                    {svc.billingType === 'PER_LOAD' && svc.capacityKg != null
                                      ? `Fits about ${formatKgValue(svc.capacityKg)} kg per load`
                                      : svc.billingType === 'PER_KG' && svc.minimumKg != null
                                        ? `Minimum ${formatKgValue(svc.minimumKg)} kg`
                                        : 'Available at this shop'}
                                  </p>
                                  {svc.notes ? <p className="mt-0.5 break-words text-xs leading-5 text-slate-500">{svc.notes}</p> : null}
                                </div>
                              </div>
                              <div className="shrink-0 text-right">
                                <p className="text-lg font-bold text-ink">{formatPeso(svc.referencePrice)}</p>
                                <p className="text-[11px] text-slate-500">{serviceUnitLabel(svc)}</p>
                              </div>
                            </li>
                          ))}
                        </ul>
                      </div>
                    ))}
                  </div>
                )
              )}

              {activeTab === 'add-ons' && (
                addOns.length === 0 ? (
                  <p className="rounded-2xl border border-dashed border-line bg-white px-5 py-8 text-center text-sm text-slate-500">No add-ons published</p>
                ) : (
                  <ul className="divide-y divide-line/70">
                    {addOns.map((item, idx) => (
                      <li key={`${item.name}-${idx}`} className="flex items-baseline justify-between gap-3 px-2 py-3.5">
                        <span className="min-w-0 break-words">
                          <span className="font-medium text-ink">{item.name}</span>
                          {item.unit && <span className="ml-1 text-xs text-slate-500">per {item.unit}</span>}
                        </span>
                        <span className="shrink-0 text-sm font-semibold text-ink">{formatPeso(item.price)}</span>
                      </li>
                    ))}
                  </ul>
                )
              )}

              {activeTab === 'location' && (
                <div className="space-y-5">
                  <div className="grid gap-3 sm:grid-cols-2">
                    <div className="rounded-2xl bg-[#F6FAFE] p-4">
                      <p className="text-[10px] font-bold uppercase tracking-[0.1em] text-slate-400">Address</p>
                      <p className="mt-1 text-sm text-ink">{formatShopAddress(shop) || 'Address not provided'}</p>
                      {areaLabel && <p className="mt-1 text-xs text-slate-500">{areaLabel}</p>}
                      {buildViewOnMapUrl(shop) && (
                        <a href={buildViewOnMapUrl(shop)} target="_blank" rel="noopener noreferrer" className="mt-1 inline-flex items-center gap-1 text-xs font-semibold text-[#1D4ED8] hover:text-[#2563EB]">
                          <Navigation size={12} aria-hidden="true" />View on map
                        </a>
                      )}
                      {!hasCoords && hasAddress && <p className="mt-1 text-xs font-medium text-amber-700">Pin not set by the owner</p>}
                    </div>
                    <div className="rounded-2xl bg-[#F6FAFE] p-4">
                      <p className="text-[10px] font-bold uppercase tracking-[0.1em] text-slate-400">Contact</p>
                      <p className="mt-1 text-sm text-ink">{shop.contactNumber || 'Not provided'}</p>
                      {hasCoords && <p className="mt-1 font-mono text-[11px] text-slate-500">{shop.latitude.toFixed(5)}, {shop.longitude.toFixed(5)}</p>}
                    </div>
                  </div>
                  {hasCoords && (
                    <div className="overflow-hidden rounded-2xl lg:hidden" style={{ height: 260 }}>
                      <Suspense fallback={<div className="h-full w-full bg-slate-100" aria-hidden="true" />}>
                        <ShopDirectoryMap shops={[shop]} directions={directionsContext} />
                      </Suspense>
                    </div>
                  )}
                  <div>
                    <h3 className="text-sm font-bold text-ink">Weekly hours</h3>
                    <WeeklyHours openHours={shop.openHours} />
                  </div>
                </div>
              )}
              {activeTab === 'reviews' && <ReviewsPanel shopId={shopId} />}
            </div>
          </section>

          <aside className="flex min-w-0 flex-col gap-4">
            <section className="map-card flex flex-1 flex-col">
              <div className="map-card-body min-h-[300px] flex-1">
                {hasCoords ? (
                  <Suspense fallback={<div className="h-full w-full bg-slate-100" aria-hidden="true" />}>
                    <ShopDirectoryMap shops={[shop]} directions={directionsContext} style={{ minHeight: 300 }} />
                  </Suspense>
                ) : (
                  <div className="grid h-full min-h-[300px] place-items-center bg-white p-8 text-center">
                    <div>
                      <MapPin size={26} className="mx-auto text-slate-300" aria-hidden="true" />
                      <p className="mt-2 text-sm font-semibold text-slate-600">{hasAddress ? 'Pin not set by the owner' : 'Location not set for this shop yet'}</p>
                      <p className="mt-1 text-xs text-slate-500">{hasAddress ? 'Directions use the saved address and may be approximate.' : 'Directions are unavailable until the shop adds an address or pin.'}</p>
                    </div>
                  </div>
                )}
              </div>
              <div className="space-y-3 border-t border-line p-5">
                <div>
                  <p className="font-semibold text-ink">{shop.name}</p>
                  <p className="mt-0.5 text-xs leading-5 text-slate-600">{formatShopAddress(shop) || 'Address not provided'}</p>
                  {shop.contactNumber && <p className="mt-1 flex items-center gap-1.5 text-xs text-slate-500"><Phone size={12} aria-hidden="true" />{shop.contactNumber}</p>}
                  {hasCoords && <p className="mt-1 font-mono text-[11px] text-slate-400">{shop.latitude.toFixed(5)}, {shop.longitude.toFixed(5)}</p>}
                </div>
                <div className="flex flex-wrap gap-2">
                  {directionsUrl ? (
                    shopDirections.plan.mode === 'gps' ? (
                      <button
                        type="button"
                        onClick={() => { void shopDirections.runGps(); }}
                        disabled={shopDirections.busy}
                        className="btn-customer min-h-10 rounded-full px-4 text-sm disabled:opacity-60"
                      >
                        {shopDirections.busy ? <LoaderCircle size={15} className="animate-spin" aria-hidden="true" /> : <Navigation size={15} aria-hidden="true" />}Get directions
                      </button>
                    ) : (
                      <a href={shopDirections.href} target="_blank" rel="noopener noreferrer" className="btn-customer min-h-10 rounded-full px-4 text-sm">
                        <Navigation size={15} aria-hidden="true" />Get directions
                      </a>
                    )
                  ) : (
                    <span className="btn-customer min-h-10 cursor-not-allowed rounded-full px-4 text-sm opacity-60"><Navigation size={15} aria-hidden="true" />Get directions</span>
                  )}
                  {telHref && (
                    <a href={telHref} className="btn-secondary min-h-10 rounded-full px-4 text-sm">
                      <Phone size={14} aria-hidden="true" />Call shop
                    </a>
                  )}
                </div>
                {shopDirections.blocked && shopDirections.href && (
                  <a href={shopDirections.href} target="_blank" rel="noopener noreferrer" className="text-xs font-semibold text-[#1D4ED8] underline underline-offset-2">
                    {DIRECTIONS_MESSAGES.OPEN}
                  </a>
                )}
                {shopDirections.message && (
                  <p className="text-xs font-medium text-slate-500">
                    {shopDirections.profilePath
                      ? <>Set your address in your <Link to={shopDirections.profilePath} className="font-semibold text-[#1D4ED8] underline underline-offset-2">profile</Link></>
                      : shopDirections.message}
                  </p>
                )}
                {shopDirections.plan.mode === 'saved' && (
                  <button
                    type="button"
                    onClick={() => { void shopDirections.runGps({ ignoreSaved: true }); }}
                    disabled={shopDirections.busy}
                    className="self-start text-xs font-semibold text-[#1D4ED8] underline underline-offset-2 disabled:opacity-60"
                  >
                    {shopDirections.busy ? DIRECTIONS_MESSAGES.BUSY : DIRECTIONS_MESSAGES.USE_CURRENT}
                  </button>
                )}
                {directionsUrl && !hasCoords && (
                  <p className="text-xs font-medium text-amber-700">Exact map location not set by the shop; directions may be approximate.</p>
                )}
              </div>
            </section>

            <section className="bento-card">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-sm font-bold text-ink">Open hours</h2>
                <OpenHoursBadge openHours={shop.openHours} />
              </div>
              <WeeklyHours openHours={shop.openHours} />
            </section>
          </aside>
        </div>

        <div className="mt-6 rounded-[20px] border border-[#DBEAFE] bg-[#EAF2FE] p-5 sm:p-6">
          <h2 className="text-base font-semibold text-ink">Already dropped off?</h2>
          <p className="mt-1 text-sm leading-6 text-slate-600">Track your laundry with your order code and mobile number.</p>
          <Link to="/track-order" className="btn-customer mt-4 min-h-11 rounded-full px-5 text-sm">
            Track an order <ChevronRight size={15} aria-hidden="true" />
          </Link>
        </div>
      </div>
      <footer className="shop-footer-bar mx-auto mt-8 w-full max-w-[1180px] rounded-2xl px-6 py-4 text-center text-xs text-white/70">
        SpindleTrack · Laundry operations
      </footer>
    </div>
  );
}

export default function PublicShopsPage() {
  return (
    <Routes>
      <Route index element={<ShopListPage />} />
      <Route path=":shopId" element={<ShopDetailPage />} />
    </Routes>
  );
}
