import { useEffect, useState } from 'react';
import { Store } from 'lucide-react';
import { resolveShopImageUrl } from '@shared/components/ShopAvatar.jsx';

/**
 * Shop photo for directory/Welcome cards.
 * variant="card" fills a 16:9 cover area; variant="thumb" is a 60px rounded square.
 * Circular avatars on staff/owner/customer screens keep using ShopAvatar.
 */
export default function ShopImage({ shop, src, name = '', variant = 'card', className = '' }) {
  const label = shop?.name || name;
  const url = resolveShopImageUrl(shop?.profileImageUrl ?? src);
  const [state, setState] = useState(url ? 'loading' : 'fallback');
  useEffect(() => { setState(url ? 'loading' : 'fallback'); }, [url]);

  const media = (
    <>
      {state === 'loading' && <span className="shop-avatar-skeleton" aria-hidden="true" />}
      {url && state !== 'fallback' && (
        <img
          src={url}
          alt={`${label || 'Shop'} shop photo`}
          loading="lazy"
          decoding="async"
          style={{ opacity: state === 'loaded' ? 1 : 0, transition: 'opacity 200ms ease' }}
          onLoad={() => setState('loaded')}
          onError={() => setState('fallback')}
        />
      )}
      {state === 'fallback' && (
        <span className="grid h-full w-full place-items-center text-[#1D4ED8]" aria-hidden="true">
          <Store size={variant === 'thumb' ? 22 : 34} />
        </span>
      )}
    </>
  );

  if (variant === 'thumb') {
    return <span className={`shop-thumb ${className}`}>{media}</span>;
  }
  return <span className={`shop-cover ${className}`}>{media}</span>;
}
