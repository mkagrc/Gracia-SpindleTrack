import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Activity, ArrowRight, ChevronDown, Droplets, MapPin, Search, ShoppingBag, Sparkles, Star, WashingMachine,
} from 'lucide-react';
import { getShopDetail, searchShops } from '../publicShopDirectory.js';
import { formatPeso } from '../formatters.js';
import { shopOpenNow } from '../openHours.js';
import { CountUp } from './BentoUI.jsx';
import WalkInTracker from './WalkInTracker.jsx';

const HOW_IT_WORKS = [
  { number: 1, title: 'Drop off', copy: 'Hand your laundry to a nearby shop and keep your order code.', icon: MapPin },
  { number: 2, title: 'Track every stage', copy: 'Follow washing, drying, folding and readiness in real time.', icon: Activity },
  { number: 3, title: 'Pick up', copy: 'Collect your laundry as soon as the shop marks it ready.', icon: ShoppingBag },
];

const FAQ_ITEMS = [
  {
    question: 'Do I need an account to track my order?',
    answer: 'No. Use the order code and mobile number given by the shop.',
  },
  {
    question: 'Where do I find my order code?',
    answer: 'Your shop gives it when you drop off your laundry and it is also on your receipt.',
  },
  {
    question: 'How do I pay for my order?',
    answer: 'Pay the shop when you pick up. If the shop offers online payment for your order, you can also pay with PayPal from the order tracker or your order page.',
  },
  {
    question: 'Why is my order not showing in my account?',
    answer: 'Orders appear in your account after shop staff link them to your verified email; walk-in orders are tracked with the order code and mobile number.',
  },
];

function useInView(ref, { threshold = 0.2 } = {}) {
  const [inView, setInView] = useState(false);
  useEffect(() => {
    const node = ref.current;
    if (!node) return undefined;
    if (typeof IntersectionObserver === 'undefined') { setInView(true); return undefined; }
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        setInView(true);
        observer.disconnect();
      }
    }, { threshold });
    observer.observe(node);
    return () => observer.disconnect();
  }, [ref, threshold]);
  return inView;
}

function useActivePartnerCount() {
  const [count, setCount] = useState(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let active = true;
    (async () => {
      try {
        let total = 0;
        for (let page = 0; page < 20; page += 1) {
          const batch = await searchShops({ page });
          const rows = Array.isArray(batch) ? batch : [];
          total += rows.length;
          if (rows.length < 20) break;
        }
        if (active) setCount(total);
      } catch {
        if (active) setFailed(true);
      }
    })();
    return () => { active = false; };
  }, []);
  return { count, failed };
}

function HeroUnderline({ className = '' }) {
  return (
    <svg aria-hidden="true" viewBox="0 0 150 12" preserveAspectRatio="none" className={`welcome-draw-underline ${className}`}>
      <path d="M3 8.5C30 3.5 74 2.5 147 6.5" fill="none" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
    </svg>
  );
}

function Bubbles() {
  const bubbles = [
    { left: '6%', size: 26, duration: '19s', delay: '-4s' },
    { left: '18%', size: 14, duration: '23s', delay: '-11s' },
    { left: '32%', size: 36, duration: '21s', delay: '-16s' },
    { left: '48%', size: 18, duration: '17s', delay: '-7s' },
    { left: '63%', size: 44, duration: '24s', delay: '-13s' },
    { left: '78%', size: 16, duration: '18s', delay: '-2s' },
    { left: '92%', size: 28, duration: '20s', delay: '-9s' },
  ];
  return (
    <div aria-hidden="true" className="pointer-events-none absolute inset-0 overflow-hidden">
      <span className="welcome-bubble-soft left-[-6%] top-[10%] h-72 w-72" />
      <span className="welcome-bubble-soft right-[-4%] top-[-8%] h-96 w-96" style={{ animationDelay: '-8s' }} />
      {bubbles.map((bubble) => (
        <span
          key={bubble.left}
          className="welcome-bubble-light"
          style={{
            left: bubble.left,
            width: bubble.size,
            height: bubble.size,
            '--bubble-duration': bubble.duration,
            '--bubble-delay': bubble.delay,
          }}
        />
      ))}
    </div>
  );
}

export default function WelcomeHero() {
  const navigate = useNavigate();
  const { count: partnerCount, failed: partnerCountFailed } = useActivePartnerCount();

  const focusTrackerField = () => {
    const field = document.getElementById('welcome-order-code');
    const target = field || document.getElementById('welcome-tracker');
    if (!target) return;
    const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    field?.focus({ preventScroll: true });
    target.scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'center' });
  };

  return (
    <section className="welcome-hero relative w-full overflow-hidden">
      <Bubbles />
      <div className="relative z-10 mx-auto grid w-full max-w-[1180px] gap-14 px-5 pb-20 pt-16 sm:px-8 md:grid-cols-[1.08fr_0.92fr] md:items-center md:pb-24 md:pt-20">
        <div className="min-w-0">
          <span className="welcome-fade-up inline-flex items-center gap-2 rounded-full border border-cyan-200 bg-cyan-50 px-4 py-1.5 text-[11px] font-bold uppercase tracking-[0.16em] text-cyan-800" style={{ '--fade-delay': '0s' }}>
            <Droplets size={14} aria-hidden="true" />Laundry tracking platform
          </span>

          <h1 className="mt-6 max-w-[560px] text-[42px] font-extrabold leading-[1.06] tracking-tight text-[#0A1F3C] sm:text-[54px] lg:text-[60px]">
            <span className="welcome-word">
              <span className="welcome-word-inner" style={{ '--word-delay': '0.05s' }}>
                Spin it.
                <WashingMachine size={34} aria-hidden="true" className="welcome-drum-icon ml-2 inline-block align-[-0.1em] text-[#0A1F3C]/70" />
                <HeroUnderline className="welcome-word-underline text-[#0A1F3C]/35" />
              </span>
            </span>{' '}
            <span className="welcome-word">
              <span className="welcome-word-inner welcome-gradient-blue" style={{ '--word-delay': '0.3s' }}>
                Track it.
                <HeroUnderline className="welcome-word-underline text-[#2563EB]/50" />
              </span>
            </span>{' '}
            <span className="welcome-word">
              <span className="welcome-word-inner welcome-gradient-teal" style={{ '--word-delay': '0.55s' }}>
                Wear it.
                <HeroUnderline className="welcome-word-underline text-[#0E9AA7]/55" />
              </span>
            </span>
          </h1>

          <p className="welcome-fade-up mt-6 max-w-[500px] text-lg leading-[1.6] text-slate-600" style={{ '--fade-delay': '0.7s' }}>
            Find a laundry shop near you and track your laundry from drop-off to pickup.
          </p>

          <div className="welcome-fade-up mt-8 flex flex-wrap items-center gap-3" style={{ '--fade-delay': '0.85s' }}>
            <button type="button" onClick={focusTrackerField} className="welcome-cta-primary">
              <Search size={17} aria-hidden="true" />Track your laundry
            </button>
            <button type="button" onClick={() => navigate('/shops')} className="welcome-cta-secondary">
              <MapPin size={17} aria-hidden="true" />Find a shop
            </button>
          </div>

          <div className="welcome-fade-up mt-10 flex items-center gap-4" style={{ '--fade-delay': '1s' }}>
            <p className="text-[11px] font-bold uppercase tracking-[0.18em] text-slate-500">Partner shops</p>
            <p className="text-2xl font-extrabold tabular-nums text-[#0A1F3C]">
              {partnerCountFailed ? (
                <span className="text-base font-semibold text-slate-400" aria-label="Partner shop count unavailable">—</span>
              ) : partnerCount === null ? (
                <span className="inline-block h-6 w-10 animate-pulse rounded-md bg-slate-200 align-middle" aria-label="Loading partner shop count" />
              ) : partnerCount === 0 ? (
                <span className="text-base font-semibold text-slate-500">Be the first shop</span>
              ) : (
                <CountUp value={partnerCount} duration={900} />
              )}
            </p>
          </div>
        </div>

        <div className="welcome-float relative w-full max-w-[440px] justify-self-center md:justify-self-end">
          <WalkInTracker idPrefix="welcome" detailsHref="/track-order" title="Where's my order?" />
        </div>
      </div>
    </section>
  );
}

export function WelcomeSteps() {
  const ref = useRef(null);
  const inView = useInView(ref, { threshold: 0.25 });

  return (
    <section aria-labelledby="welcome-how-heading">
      <div className="max-w-2xl">
        <p className="page-eyebrow">How it works</p>
        <h2 id="welcome-how-heading" className="mt-2 text-3xl font-extrabold tracking-tight text-[#0A1F3C]">Three steps from basket to wardrobe</h2>
      </div>
      <div ref={ref} className={`welcome-steps mt-8 grid gap-5 sm:grid-cols-3 ${inView ? 'is-in-view' : ''}`}>
        {HOW_IT_WORKS.map(({ number, title, copy, icon: Icon }, index) => (
          <article key={number} className="welcome-step-card" style={{ '--step-delay': `${index * 120}ms` }}>
            <span className="welcome-step-number" aria-hidden="true">{number}</span>
            <span className="welcome-step-icon"><Icon size={19} aria-hidden="true" /></span>
            <h3 className="mt-5 text-lg font-bold text-[#0A1F3C]">{title}</h3>
            <p className="mt-1.5 text-sm leading-6 text-slate-600">{copy}</p>
          </article>
        ))}
      </div>
    </section>
  );
}

export function WelcomeActiveShops() {
  const [shops, setShops] = useState(null);
  const ref = useRef(null);
  const inView = useInView(ref, { threshold: 0.1 });

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const batch = await searchShops({ page: 0 });
        const first = (Array.isArray(batch) ? batch : []).slice(0, 6);
        const details = await Promise.allSettled(first.map((shop) => getShopDetail(shop.shopId)));
        if (!active) return;
        setShops(first.map((shop, index) => {
          const detail = details[index].status === 'fulfilled' ? details[index].value : null;
          const prices = (detail?.services || [])
            .map((service) => Number(service.referencePrice))
            .filter((value) => Number.isFinite(value) && value > 0);
          return {
            ...shop,
            openHours: detail?.openHours || [],
            startingPrice: prices.length ? Math.min(...prices) : null,
            services: detail?.services || [],
          };
        }));
      } catch {
        if (active) setShops([]);
      }
    })();
    return () => { active = false; };
  }, []);

  return (
    <section id="active-shops" ref={ref} aria-labelledby="welcome-shops-heading" className={`mt-16 scroll-mt-24 ${inView ? 'is-in-view' : ''}`}>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <p className="page-eyebrow">Near you</p>
          <h2 id="welcome-shops-heading" className="mt-2 text-3xl font-extrabold tracking-tight text-[#0A1F3C]">Active shops</h2>
        </div>
        <Link to="/shops" className="inline-flex items-center gap-1 text-sm font-bold text-cyan-800 transition hover:text-cyan-900">
          View all shops<ArrowRight size={15} aria-hidden="true" />
        </Link>
      </div>

      {shops === null ? (
        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {[0, 1, 2].map((key) => (
            <div key={key} className="rounded-[20px] border border-[#E3EAF2] bg-white p-5 shadow-sm">
              <div className="skeleton h-11 w-11 rounded-2xl" />
              <div className="skeleton mt-4 h-4 w-3/4 rounded" />
              <div className="skeleton mt-2 h-3 w-1/2 rounded" />
              <div className="skeleton mt-4 h-3 w-full rounded" />
            </div>
          ))}
        </div>
      ) : shops.length === 0 ? (
        <div className="mt-5 rounded-[20px] border border-dashed border-[#CBD8E6] bg-white px-6 py-10 text-center">
          <p className="text-sm font-semibold text-slate-700">No active shops yet</p>
          <p className="mt-1 text-sm text-slate-500">Register your shop to be the first one customers can find.</p>
          <Link to="/register-shop" className="btn-primary mt-4 min-h-10 px-4 text-sm">Register your shop</Link>
        </div>
      ) : (
        <div className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {shops.map((shop, index) => {
            const open = shopOpenNow(shop.openHours);
            const initials = (shop.name || '?').trim().split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase();
            const initialsTone = ['from-[#2563EB] to-[#22B8CF]', 'from-[#0A1F3C] to-[#2563EB]', 'from-[#22B8CF] to-[#0E9AA7]'][index % 3];
            return (
              <Link
                key={shop.shopId || shop.name}
                to={`/shops/${encodeURIComponent(shop.shopId)}`}
                className="welcome-shop-card"
                style={{ '--shop-delay': `${index * 90}ms` }}
              >
                <div className="flex items-start justify-between gap-3">
                  <span className={`grid h-12 w-12 shrink-0 place-items-center rounded-2xl bg-gradient-to-br ${initialsTone} text-sm font-bold text-white shadow-sm`}>
                    {initials}
                  </span>
                  {open !== null && (
                    <span className={`status-pill ${open ? 'status-pill-active' : 'status-pill-closed'}`}>
                      <span className="status-dot" aria-hidden="true" />{open ? 'Open now' : 'Closed'}
                    </span>
                  )}
                </div>
                <h3 className="mt-4 truncate text-base font-bold text-[#0A1F3C]">{shop.name}</h3>
                <p className="mt-1 flex items-center gap-1.5 text-xs font-medium text-slate-500">
                  <MapPin size={13} aria-hidden="true" />
                  <span className="truncate">{[shop.address, shop.municipality].filter(Boolean).join(', ') || 'Address not set'}</span>
                </p>
                <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
                  {shop.ratingAverage != null && shop.ratingCount > 0 ? (
                    <span className="inline-flex items-center gap-1 font-semibold text-[#0A1F3C]">
                      <Star size={13} className="fill-amber-400 text-amber-400" aria-hidden="true" />
                      {Number(shop.ratingAverage).toFixed(1)}
                      <span className="font-medium text-slate-500">({shop.ratingCount})</span>
                    </span>
                  ) : (
                    <span className="text-slate-400">No ratings yet</span>
                  )}
                  <span className="text-slate-300" aria-hidden="true">·</span>
                  <span className="font-semibold text-cyan-800">
                    {shop.startingPrice != null ? <>Starting at {formatPeso(shop.startingPrice)}</> : 'Ask the shop for prices'}
                  </span>
                </div>
                <span className="mt-4 inline-flex items-center gap-1 text-sm font-bold text-cyan-800">
                  View shop<ArrowRight size={14} aria-hidden="true" />
                </span>
              </Link>
            );
          })}
        </div>
      )}
    </section>
  );
}

export function WelcomeFaq() {
  const [openIndex, setOpenIndex] = useState(null);

  return (
    <section id="faq" aria-labelledby="welcome-faq-heading" className="mt-16 scroll-mt-24">
      <div className="max-w-2xl">
        <p className="page-eyebrow">FAQ</p>
        <h2 id="welcome-faq-heading" className="mt-2 text-3xl font-extrabold tracking-tight text-[#0A1F3C]">Frequently asked questions</h2>
      </div>
      <div className="mt-5 divide-y divide-[#E3EAF2] rounded-[20px] border border-[#E3EAF2] bg-white shadow-sm">
        {FAQ_ITEMS.map((item, index) => {
          const expanded = openIndex === index;
          const panelId = `welcome-faq-panel-${index}`;
          const buttonId = `welcome-faq-button-${index}`;
          return (
            <div key={item.question}>
              <h3>
                <button
                  id={buttonId}
                  type="button"
                  aria-expanded={expanded}
                  aria-controls={panelId}
                  onClick={() => setOpenIndex(expanded ? null : index)}
                  className="flex w-full items-center justify-between gap-4 px-5 py-4 text-left text-sm font-semibold text-[#0A1F3C] transition hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-cyan-400"
                >
                  {item.question}
                  <ChevronDown
                    size={17}
                    aria-hidden="true"
                    className={`shrink-0 text-slate-400 transition-transform duration-300 ${expanded ? 'rotate-180' : ''}`}
                  />
                </button>
              </h3>
              <div
                id={panelId}
                role="region"
                aria-labelledby={buttonId}
                className={`grid px-5 transition-[grid-template-rows,opacity] duration-300 ${expanded ? 'grid-rows-[1fr] opacity-100' : 'grid-rows-[0fr] opacity-0'}`}
              >
                <div className="overflow-hidden">
                  <p className="pb-4 text-sm leading-6 text-slate-600">{item.answer}</p>
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </section>
  );
}

export function WelcomeOwnerBanner() {
  return (
    <section className="welcome-owner-banner mt-16 overflow-hidden rounded-[28px] px-6 py-10 text-white sm:px-10 md:flex md:items-center md:justify-between md:gap-8">
      <div>
        <p className="inline-flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-[0.18em] text-cyan-200">
          <Sparkles size={14} aria-hidden="true" />For shop owners
        </p>
        <h2 className="mt-3 text-3xl font-extrabold leading-tight tracking-tight">Own a laundry shop?</h2>
        <p className="mt-2 max-w-xl text-sm leading-6 text-white/70">
          Register your shop to manage orders, staff and payments in one workspace.
        </p>
      </div>
      <Link to="/register-shop" className="welcome-owner-cta mt-6 shrink-0 md:mt-0">
        Register your shop<ArrowRight size={16} aria-hidden="true" />
      </Link>
    </section>
  );
}


