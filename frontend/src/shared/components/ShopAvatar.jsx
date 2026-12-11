import { useEffect, useState } from 'react';
import { Store } from 'lucide-react';
import api from '@shared/services/api.js';

const SIZE_PRESETS = { sm: 32, md: 52, lg: 72, xl: 96 };

/**
 * Resolves backend-relative shop image paths (e.g. /api/shops/profile-image/...)
 * against the API host so they load in dev and production alike.
 */
export function resolveShopImageUrl(value) {
  const raw = typeof value === 'string' ? value.trim() : '';
  if (!raw) return '';
  try {
    return new URL(raw, api.defaults.baseURL || window.location.origin).toString();
  } catch {
    return raw;
  }
}

const radiusFor = (size, shape) => {
  if (shape === 'square') return '10px';
  if (shape === 'rounded') return `${Math.round(size * 0.3)}px`;
  return '9999px';
};

/** Single shop image component: circular image with a light-tile icon fallback. */
export default function ShopAvatar({ shop, src, name = '', size = 40, shape = 'circle', className = '' }) {
  const pixels = typeof size === 'string' ? (SIZE_PRESETS[size] || 40) : size;
  const label = shop?.name || name;
  const url = resolveShopImageUrl(shop?.profileImageUrl ?? src);
  const [state, setState] = useState(url ? 'loading' : 'fallback');
  useEffect(() => { setState(url ? 'loading' : 'fallback'); }, [url]);
  return (
    <span
      className={`shop-avatar ${className}`}
      style={{ width: pixels, height: pixels, borderRadius: radiusFor(pixels, shape) }}
      data-has-image={state === 'loaded' || undefined}
    >
      {state === 'loading' && <span className="shop-avatar-skeleton" aria-hidden="true" />}
      {url && state !== 'fallback' && (
        <img
          src={url}
          alt={`${label || 'Shop'} shop photo`}
          loading="lazy"
          style={{ opacity: state === 'loaded' ? 1 : 0 }}
          onLoad={() => setState('loaded')}
          onError={() => setState('fallback')}
        />
      )}
      {state === 'fallback' && <Store size={Math.max(12, Math.round(pixels * 0.42))} aria-hidden="true" />}
    </span>
  );
}
