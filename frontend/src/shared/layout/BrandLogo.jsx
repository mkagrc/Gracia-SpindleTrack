import { Link } from 'react-router-dom';
import emblem96 from '@shared/assets/brand/spindletrack-emblem-96.png';
import emblem192 from '@shared/assets/brand/spindletrack-emblem-96@2x.png';

const EMBLEM_SIZES = { sm: 28, md: 36, lg: 56 };

const LINK_RADIUS = {
  full: 'rounded-xl',
  icon: 'rounded-xl',
  wordmark: 'rounded-lg',
  stacked: 'rounded-2xl',
};

const TONE = {
  light: {
    spindle: 'rgb(var(--brand-600-rgb))',
    track: 'rgb(var(--brand-500-rgb))',
    tagline: '#64748b',
    ring: 'focus:ring-brand-light',
  },
  dark: {
    spindle: '#ffffff',
    track: 'rgb(var(--brand-300-rgb))',
    tagline: '#67e8f9',
    ring: 'focus:ring-cyan-300',
  },
};

export default function BrandLogo({ variant = 'full', theme = 'light', size = 'md', showTagline = false }) {
  const px = EMBLEM_SIZES[size] || EMBLEM_SIZES.md;
  const tone = TONE[theme] || TONE.light;
  const dark = theme === 'dark';
  const wordmarkSize = Math.round(px * 0.55);
  const taglineSize = Math.max(9, Math.round(px * 0.28));
  const stacked = variant === 'stacked';
  const showEmblem = variant !== 'wordmark';
  const showWordmark = variant !== 'icon';

  const emblem = (
    <span
      className={`inline-grid shrink-0 place-items-center overflow-hidden ${dark ? 'rounded-full bg-white' : ''}`}
      style={{ width: px, height: px }}
    >
      <img
        src={emblem96}
        srcSet={`${emblem96} 1x, ${emblem192} 2x`}
        width={px}
        height={px}
        alt="SpindleTrack logo"
        decoding="async"
        loading="eager"
        className="h-full w-full object-contain"
      />
    </span>
  );

  const wordmark = (
    <span
      className="block font-display"
      style={{
        fontSize: wordmarkSize,
        fontWeight: 800,
        letterSpacing: '-0.02em',
        lineHeight: 1,
        whiteSpace: 'nowrap',
      }}
    >
      <span style={{ color: tone.spindle }}>Spindle</span>
      <span style={{ color: tone.track }}>Track</span>
    </span>
  );

  return (
    <Link
      to="/"
      aria-label="SpindleTrack home"
      className={`inline-flex max-w-full items-center focus:outline-none focus:ring-4 ${tone.ring} ${LINK_RADIUS[variant] || LINK_RADIUS.full} ${stacked ? 'flex-col' : ''}`}
      style={{ gap: stacked ? 8 : 11 }}
    >
      {showEmblem && emblem}
      {showWordmark && (
        <span className={`flex min-w-0 flex-col ${stacked ? 'items-center text-center' : ''}`} style={{ gap: 3 }}>
          {wordmark}
          {showTagline && (
            <span
              className="block font-semibold uppercase"
              style={{
                fontSize: taglineSize,
                letterSpacing: '0.12em',
                lineHeight: 1.2,
                whiteSpace: 'nowrap',
                color: tone.tagline,
              }}
            >
              Laundry operations
            </span>
          )}
        </span>
      )}
    </Link>
  );
}
