/**
 * Interactive directory map for the customer "Find a shop" page.
 * Restricted to the Philippines; shops with missing or invalid pins are never drawn.
 */
import { useEffect, useRef, useState } from 'react';
import {
  PH_DEFAULT_CENTER, PH_MAX_BOUNDS, isValidPhCoordinate, warnInvalidShopCoordinate,
} from '@shared/utils/philippines.js';
import { buildDirectionsUrl, formatShopAddress } from '@shared/utils/maps.js';
import { resolveShopImageUrl } from '@shared/components/ShopAvatar.jsx';
import { shopOpenNow } from '@shared/utils/openHours.js';
import {
  DIRECTIONS_MESSAGES,
  DIRECTIONS_PROFILE_PATH,
  afterDirectionsGps,
  currentGpsPosition,
  directionsPlan,
  normalizePrecision,
  openDirectionsTab,
  savedDirectionsHref,
} from '@features/customer/utils/directionsStartPoint.js';

function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, (character) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  }[character]));
}

function shopPinHtml(shop, selected) {
  return `<span class="map-pin-wrap ${selected ? 'is-selected' : ''}">
    <span class="map-pin"><svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true"><path fill="currentColor" d="M12 2.7c-3.6 0-6.5 2.9-6.5 6.5 0 4.8 6.5 12.1 6.5 12.1s6.5-7.3 6.5-12.1c0-3.6-2.9-6.5-6.5-6.5Zm0 9.1a2.6 2.6 0 1 1 0-5.2 2.6 2.6 0 0 1 0 5.2Z"/></svg></span>
    <span class="map-pin-label">${escapeHtml(shop.name)}</span>
  </span>`;
}

function startingPrice(shop) {
  const prices = (Array.isArray(shop.services) ? shop.services : [])
    .map((service) => Number(service.referencePrice))
    .filter((value) => Number.isFinite(value));
  return prices.length ? Math.min(...prices) : null;
}

function shopThumb(shop) {
  const thumb = document.createElement('span');
  thumb.className = 'map-popup-thumb';
  const fallback = () => {
    thumb.classList.add('is-fallback');
    thumb.innerHTML = '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 9l1-4h16l1 4"/><path d="M4 9v10a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1V9"/><path d="M3 9h18"/></svg>';
  };
  if (shop.profileImageUrl) {
    const img = document.createElement('img');
    img.src = resolveShopImageUrl(shop.profileImageUrl);
    img.alt = '';
    img.loading = 'lazy';
    img.addEventListener('error', () => {
      img.remove();
      fallback();
    });
    thumb.appendChild(img);
  } else {
    fallback();
  }
  return thumb;
}

function buildPopup(shop, onView, directions = null) {
  const node = document.createElement('div');
  node.className = 'map-popup';

  const head = document.createElement('div');
  head.className = 'map-popup-head';
  head.appendChild(shopThumb(shop));

  const heading = document.createElement('div');
  heading.className = 'map-popup-heading';

  const title = document.createElement('p');
  title.className = 'map-popup-title';
  title.textContent = shop.name || 'Laundry shop';
  heading.appendChild(title);

  const address = document.createElement('p');
  address.className = 'map-popup-line';
  address.textContent = formatShopAddress(shop) || 'Address not provided';
  heading.appendChild(address);
  head.appendChild(heading);
  node.appendChild(head);

  const openState = shopOpenNow(shop.openHours);
  const status = document.createElement('p');
  status.className = `map-popup-status ${openState === true ? 'is-open' : openState === false ? 'is-closed' : 'is-unknown'}`;
  status.textContent = openState === true ? 'Open now' : openState === false ? 'Closed' : 'Hours not set';
  node.appendChild(status);

  if (shop.contactNumber) {
    const phone = document.createElement('p');
    phone.className = 'map-popup-line';
    phone.textContent = `Contact: ${shop.contactNumber}`;
    node.appendChild(phone);
  }

  const price = startingPrice(shop);
  if (price != null) {
    const priceLine = document.createElement('p');
    priceLine.className = 'map-popup-price';
    priceLine.textContent = `Starting at ₱${price.toFixed(2)}`;
    node.appendChild(priceLine);
  }

  const services = (Array.isArray(shop.services) ? shop.services : []).slice(0, 3);
  if (services.length) {
    const list = document.createElement('ul');
    list.className = 'map-popup-services';
    services.forEach((service) => {
      const item = document.createElement('li');
      const name = document.createElement('span');
      name.textContent = service.name || 'Service';
      const priceTag = document.createElement('b');
      priceTag.textContent = `₱${Number(service.referencePrice || 0).toFixed(2)}`;
      item.append(name, priceTag);
      list.appendChild(item);
    });
    node.appendChild(list);
  }

  const actions = document.createElement('div');
  actions.className = 'map-popup-actions';

  if (onView) {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'map-popup-button';
    button.textContent = 'View shop';
    button.addEventListener('click', () => onView(shop.shopId));
    actions.appendChild(button);
  }

  const plan = directionsPlan(directions);
  const note = document.createElement('p');
  note.className = 'map-popup-direction-note';
  note.style.cssText = 'margin:6px 0 0;font-size:11px;line-height:1.4;font-weight:600;color:#475569;';

  const noteLink = (href, text, blank = false) => {
    note.textContent = '';
    const link = document.createElement('a');
    link.href = href;
    link.textContent = text;
    link.style.cssText = 'color:#1D4ED8;font-weight:600;text-decoration:underline;';
    if (blank) { link.target = '_blank'; link.rel = 'noopener noreferrer'; }
    note.appendChild(link);
  };

  const useGps = async (ignoreSaved = false) => {
    note.textContent = DIRECTIONS_MESSAGES.BUSY;
    const profile = await directions?.ensureProfile?.();
    const resolved = profile
      ? directionsPlan({
        signedIn: true,
        location: profile,
        precision: normalizePrecision(profile.locationPrecision),
      })
      : plan;
    if (!ignoreSaved && resolved.mode === 'saved') { note.textContent = resolved.message; return; }
    const outcome = afterDirectionsGps(ignoreSaved ? plan : resolved, await currentGpsPosition());
    if (outcome.mode !== 'current') {
      if (outcome.profilePath) noteLink(DIRECTIONS_PROFILE_PATH, DIRECTIONS_MESSAGES.SET_ADDRESS);
      else note.textContent = outcome.message;
      return;
    }
    const href = buildDirectionsUrl(shop, outcome.origin);
    if (openDirectionsTab(href)) note.textContent = outcome.message;
    else noteLink(href, DIRECTIONS_MESSAGES.OPEN, true);
  };

  if (plan.mode === 'saved') {
    const href = savedDirectionsHref(shop, plan);
    if (href) {
      const link = document.createElement('a');
      link.className = 'map-popup-directions';
      link.href = href;
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
      link.textContent = 'Directions';
      actions.appendChild(link);
    }
    note.textContent = plan.message;
    const useCurrent = document.createElement('button');
    useCurrent.type = 'button';
    useCurrent.textContent = DIRECTIONS_MESSAGES.USE_CURRENT;
    useCurrent.style.cssText = 'display:block;margin-top:4px;padding:0;border:0;background:transparent;font-size:11px;font-weight:600;color:#1D4ED8;text-decoration:underline;cursor:pointer;';
    useCurrent.addEventListener('click', () => { void useGps(true); });
    note.appendChild(useCurrent);
  } else if (plan.mode === 'gps') {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'map-popup-directions';
    button.style.cssText = 'background:#fff;cursor:pointer;';
    button.textContent = 'Get directions';
    button.addEventListener('click', () => { void useGps(); });
    actions.appendChild(button);
  } else {
    const href = buildDirectionsUrl(shop);
    if (href) {
      const link = document.createElement('a');
      link.className = 'map-popup-directions';
      link.href = href;
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
      link.textContent = 'Directions';
      actions.appendChild(link);
    }
  }

  if (actions.childElementCount) node.appendChild(actions);
  if (note.textContent || note.childElementCount) node.appendChild(note);
  return node;
}

/** Spreads markers that share (or nearly share) a pin so every shop stays clickable. */
function markerPositions(shops) {
  const groups = new Map();
  shops.forEach((shop) => {
    const lat = Number(shop.latitude);
    const lng = Number(shop.longitude);
    const key = `${lat.toFixed(4)},${lng.toFixed(4)}`;
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(shop);
  });

  const positions = new Map();
  groups.forEach((group) => {
    if (group.length === 1) {
      const shop = group[0];
      positions.set(shop.shopId, [Number(shop.latitude), Number(shop.longitude)]);
      return;
    }
    const radius = 0.0006;
    group.forEach((shop, index) => {
      const angle = (2 * Math.PI * index) / group.length;
      positions.set(shop.shopId, [
        Number(shop.latitude) + radius * Math.cos(angle),
        Number(shop.longitude) + radius * Math.sin(angle),
      ]);
    });
  });
  return positions;
}

export default function ShopDirectoryMap({
  shops = [],
  selectedShopId = null,
  highlightShopId = null,
  onSelect,
  onView,
  userCoords = null,
  directions = null,
  className = '',
  style,
}) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const leafletRef = useRef(null);
  const layerRef = useRef(null);
  const markersRef = useRef(new Map());
  const userMarkerRef = useRef(null);
  const callbacksRef = useRef({ onSelect, onView });
  callbacksRef.current = { onSelect, onView };
  const [ready, setReady] = useState(false);

  useEffect(() => {
    let cancelled = false;
    import('leaflet').then((module) => {
      if (cancelled || !containerRef.current || mapRef.current) return;
      const L = module.default || module;
      leafletRef.current = L;
      const map = L.map(containerRef.current, {
        scrollWheelZoom: true,
        zoomControl: true,
        minZoom: 5,
        maxBounds: PH_MAX_BOUNDS,
        maxBoundsViscosity: 1.0,
        worldCopyJump: false,
      }).setView(PH_DEFAULT_CENTER, 10);
      mapRef.current = map;
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
        maxZoom: 19,
      }).addTo(map);
      layerRef.current = L.layerGroup().addTo(map);
      window.requestAnimationFrame(() => map.invalidateSize());
      setReady(true);
    });
    return () => {
      cancelled = true;
      if (mapRef.current) {
        mapRef.current.remove();
        mapRef.current = null;
      }
      layerRef.current = null;
      markersRef.current = new Map();
      userMarkerRef.current = null;
    };
  }, []);

  // Keep tiles correct when the map opens inside a modal or the card resizes.
  useEffect(() => {
    const map = mapRef.current;
    const container = containerRef.current;
    if (!ready || !map || !container || typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(() => map.invalidateSize());
    observer.observe(container);
    return () => observer.disconnect();
  }, [ready]);

  useEffect(() => {
    const map = mapRef.current;
    const L = leafletRef.current;
    if (!ready || !map || !L || !layerRef.current) return;

    layerRef.current.clearLayers();
    markersRef.current = new Map();

    const valid = shops.filter((shop) => shop && isValidPhCoordinate(shop.latitude, shop.longitude));
    shops.forEach((shop) => { if (shop) warnInvalidShopCoordinate(shop); });
    const positions = markerPositions(valid);

    valid.forEach((shop) => {
      const [lat, lng] = positions.get(shop.shopId) || [Number(shop.latitude), Number(shop.longitude)];
      const selected = shop.shopId === selectedShopId || shop.shopId === highlightShopId;
      const marker = L.marker([lat, lng], {
        icon: L.divIcon({
          className: 'map-pin-icon',
          html: shopPinHtml(shop, selected),
          iconSize: [180, 46],
          iconAnchor: [18, 36],
          popupAnchor: [18, -32],
        }),
        zIndexOffset: selected ? 1000 : 0,
      });
      marker.bindPopup(buildPopup(shop, (shopId) => callbacksRef.current.onView?.(shopId), directions), {
        closeButton: false,
        offset: [0, -8],
        maxWidth: 280,
        autoPan: true,
        keepInView: true,
        autoPanPadding: [12, 12],
      });
      marker.on('click', () => callbacksRef.current.onSelect?.(shop.shopId));
      marker.addTo(layerRef.current);
      markersRef.current.set(shop.shopId, { marker, shop });
    });

    if (userMarkerRef.current) {
      userMarkerRef.current.remove();
      userMarkerRef.current = null;
    }
    if (userCoords && isValidPhCoordinate(userCoords.lat, userCoords.lng)) {
      userMarkerRef.current = L.circleMarker([Number(userCoords.lat), Number(userCoords.lng)], {
        radius: 7,
        color: '#ffffff',
        weight: 3,
        fillColor: '#2563EB',
        fillOpacity: 1,
      }).addTo(map);
      userMarkerRef.current.bindTooltip('Your location', { direction: 'top', offset: [0, -10] });
    }
  }, [ready, shops, selectedShopId, highlightShopId, userCoords, directions]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const entry = selectedShopId ? markersRef.current.get(selectedShopId) : null;
    if (entry) {
      const point = entry.marker.getLatLng();
      map.flyTo([point.lat, point.lng], Math.max(map.getZoom(), 15), { duration: 0.6 });
      entry.marker.openPopup();
    }
  }, [selectedShopId]);

  useEffect(() => {
    const map = mapRef.current;
    if (!ready || !map) return undefined;
    const timer = window.setTimeout(() => {
      const entries = Array.from(markersRef.current.values());
      if (!entries.length) {
        map.setView(PH_DEFAULT_CENTER, 10);
        return;
      }
      if (entries.length === 1) {
        const point = entries[0].marker.getLatLng();
        map.setView([point.lat, point.lng], 16);
        return;
      }
      const bounds = leafletRef.current.latLngBounds(entries.map(({ marker }) => marker.getLatLng()));
      map.fitBounds(bounds, { padding: [40, 40], maxZoom: 15 });
    }, 80);
    return () => window.clearTimeout(timer);
  }, [ready, shops]);

  return (
    <div
      ref={containerRef}
      className={className}
      style={{ height: '100%', width: '100%', minHeight: 360, zIndex: 0, ...style }}
      role="region"
      aria-label="Map of active laundry shops in the Philippines"
    />
  );
}
