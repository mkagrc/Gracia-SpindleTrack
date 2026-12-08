/**
 * Interactive directory map for the customer "Find a shop" page.
 * Shows every active shop with saved coordinates plus an optional user marker.
 */
import { useEffect, useRef, useState } from 'react';

const DEFAULT_CENTER = [10.3772, 123.9578];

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

function buildPopup(shop, onView) {
  const node = document.createElement('div');
  node.className = 'map-popup';

  const title = document.createElement('p');
  title.className = 'map-popup-title';
  title.textContent = shop.name || 'Laundry shop';
  node.appendChild(title);

  const address = document.createElement('p');
  address.className = 'map-popup-line';
  address.textContent = shop.address || 'Address not provided';
  node.appendChild(address);

  if (shop.contactNumber) {
    const phone = document.createElement('p');
    phone.className = 'map-popup-line';
    phone.textContent = shop.contactNumber;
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

  if (onView) {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'map-popup-button';
    button.textContent = 'View shop';
    button.addEventListener('click', () => onView(shop.shopId));
    node.appendChild(button);
  }

  return node;
}

export default function ShopDirectoryMap({
  shops = [],
  selectedShopId = null,
  highlightShopId = null,
  onSelect,
  onView,
  userCoords = null,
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
      const map = L.map(containerRef.current, { scrollWheelZoom: true, zoomControl: true })
        .setView(DEFAULT_CENTER, 12);
      mapRef.current = map;
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
        maxZoom: 19,
      }).addTo(map);
      layerRef.current = L.layerGroup().addTo(map);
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

  useEffect(() => {
    const map = mapRef.current;
    const L = leafletRef.current;
    if (!ready || !map || !L || !layerRef.current) return;

    const valid = shops.filter((shop) => shop && Number.isFinite(Number(shop.latitude)) && Number.isFinite(Number(shop.longitude)));
    layerRef.current.clearLayers();
    markersRef.current = new Map();

    valid.forEach((shop) => {
      const lat = Number(shop.latitude);
      const lng = Number(shop.longitude);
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
      marker.bindPopup(buildPopup(shop, (shopId) => callbacksRef.current.onView?.(shopId)), {
        closeButton: false,
        offset: [0, -8],
        maxWidth: 260,
      });
      marker.on('click', () => callbacksRef.current.onSelect?.(shop.shopId));
      marker.addTo(layerRef.current);
      markersRef.current.set(shop.shopId, { marker, shop });
    });

    if (userMarkerRef.current) {
      userMarkerRef.current.remove();
      userMarkerRef.current = null;
    }
    if (userCoords && Number.isFinite(Number(userCoords.lat)) && Number.isFinite(Number(userCoords.lng))) {
      userMarkerRef.current = L.circleMarker([Number(userCoords.lat), Number(userCoords.lng)], {
        radius: 7,
        color: '#ffffff',
        weight: 3,
        fillColor: '#2563EB',
        fillOpacity: 1,
      }).addTo(map);
      userMarkerRef.current.bindTooltip('Your location', { direction: 'top', offset: [0, -10] });
    }
  }, [ready, shops, selectedShopId, highlightShopId, userCoords]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const entry = selectedShopId ? markersRef.current.get(selectedShopId) : null;
    if (entry) {
      const lat = Number(entry.shop.latitude);
      const lng = Number(entry.shop.longitude);
      map.flyTo([lat, lng], Math.max(map.getZoom(), 15), { duration: 0.6 });
      entry.marker.openPopup();
    }
  }, [selectedShopId]);

  useEffect(() => {
    const map = mapRef.current;
    const layer = layerRef.current;
    if (!ready || !map || !layer) return undefined;
    const fit = () => {
      const entries = Array.from(markersRef.current.values());
      if (!entries.length) return;
      const bounds = leafletRef.current.latLngBounds(entries.map(({ shop }) => [Number(shop.latitude), Number(shop.longitude)]));
      map.fitBounds(bounds, { padding: [40, 40], maxZoom: 15 });
    };
    const timer = window.setTimeout(fit, 80);
    return () => window.clearTimeout(timer);
  }, [ready, shops]);

  return (
    <div
      ref={containerRef}
      className={className}
      style={{ height: '100%', width: '100%', minHeight: 360, zIndex: 0, ...style }}
      role="region"
      aria-label="Map of active laundry shops"
    />
  );
}
