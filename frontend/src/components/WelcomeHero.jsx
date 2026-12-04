import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Droplets, Navigation, Search } from 'lucide-react';
import { CEBU_MUNICIPALITIES } from '../cebuMunicipalities.js';
import { loadServedMunicipalities } from '../homeDashboard.js';
import { nearMeShopTarget, shopSearchTarget } from '../welcomeSearch.js';

const BUBBLES = [
  { left: '8%', size: 22, duration: '17s', delay: '-3s' },
  { left: '21%', size: 14, duration: '21s', delay: '-9s' },
  { left: '35%', size: 30, duration: '19s', delay: '-14s' },
  { left: '58%', size: 18, duration: '16s', delay: '-6s', extra: true },
  { left: '70%', size: 38, duration: '20s', delay: '-11s', extra: true },
  { left: '84%', size: 16, duration: '15s', delay: '-2s', extra: true },
  { left: '93%', size: 26, duration: '18s', delay: '-8s', extra: true },
];

const SAMPLE_STEPS = [
  { label: 'Pending', state: 'completed' },
  { label: 'Washing', state: 'completed' },
  { label: 'Drying', state: 'completed' },
  { label: 'Folding', state: 'completed' },
  { label: 'Ready', state: 'current' },
  { label: 'Claimed', state: 'future' },
];

const HOW_IT_WORKS = [
  { number: '01', title: 'Drop off', copy: 'Hand your laundry to a nearby shop.' },
  { number: '02', title: 'Track every stage', copy: 'Follow progress with your order code.' },
  { number: '03', title: 'Pick up', copy: 'Collect when your order is ready.' },
];

function HeroDecorations() {
  return (
    <div aria-hidden="true" className="pointer-events-none absolute inset-0 overflow-hidden">
      <span
        className="welcome-blob left-[-8%] top-[-12%] h-72 w-72 bg-blue-500/30"
        style={{ animationDelay: '-4s', opacity: 0.4 }}
      />
      <span
        className="welcome-blob left-[38%] top-[42%] h-64 w-64 bg-indigo-400/30"
        style={{ animationDelay: '-9s', opacity: 0.28 }}
      />
      <span
        className="welcome-blob hidden h-56 w-56 bg-gold/25 md:block"
        style={{ animationDelay: '-12s', opacity: 0.18, right: '6%', top: '8%' }}
      />
      {BUBBLES.map((bubble) => (
        <span
          key={bubble.left}
          className={`welcome-bubble ${bubble.extra ? 'welcome-bubble-extra' : ''}`}
          style={{
            left: bubble.left,
            width: bubble.size,
            height: bubble.size,
            '--bubble-duration': bubble.duration,
            '--bubble-delay': bubble.delay,
          }}
        />
      ))}
      <svg
        viewBox="0 0 240 240"
        className="absolute -bottom-10 right-[2%] hidden h-[340px] w-[340px] opacity-[0.22] md:block"
      >
        <circle cx="120" cy="120" r="112" fill="none" stroke="rgb(255 255 255 / 0.5)" strokeWidth="2" />
        <g className="welcome-drum-inner">
          <circle cx="120" cy="120" r="76" fill="none" stroke="rgb(255 255 255 / 0.45)" strokeWidth="1.5" />
          <circle cx="120" cy="74" r="15" fill="rgb(255 255 255 / 0.16)" />
          <circle cx="164" cy="128" r="15" fill="rgb(255 255 255 / 0.16)" />
          <circle cx="120" cy="166" r="15" fill="rgb(255 255 255 / 0.16)" />
          <circle cx="76" cy="128" r="15" fill="rgb(255 255 255 / 0.16)" />
        </g>
      </svg>
    </div>
  );
}

function SampleTracker() {
  return (
    <div className="relative mt-6">
      <span aria-hidden="true" className="absolute left-[7%] right-[7%] top-[7px] h-px bg-white/25" />
      <span aria-hidden="true" className="welcome-track-fill absolute left-[7%] top-[7px] h-px w-[68%] bg-gold" />
      <ol className="relative grid grid-cols-6 gap-1">
        {SAMPLE_STEPS.map((step, index) => {
          const completed = step.state === 'completed';
          const current = step.state === 'current';
          return (
            <li key={step.label} className="min-w-0 text-center">
              <span
                className={`mx-auto block h-[14px] w-[14px] rounded-full border ${
                  completed
                    ? 'welcome-dot border-white bg-white'
                    : current
                      ? 'welcome-dot-current border-gold bg-gold'
                      : 'border-white/40 bg-transparent'
                }`}
                style={{ '--dot-delay': `${0.9 + index * 0.35}s` }}
              />
              <span
                className={`mt-2 block truncate text-[10px] ${
                  current ? 'font-semibold text-gold' : completed ? 'text-white/80' : 'text-white/45'
                }`}
              >
                {step.label}
              </span>
            </li>
          );
        })}
      </ol>
    </div>
  );
}

export default function WelcomeHero() {
  const navigate = useNavigate();
  const [municipality, setMunicipality] = useState('');
  const findShop = () => navigate(shopSearchTarget(municipality));
  const search = (event) => {
    event.preventDefault();
    findShop();
  };

  return (
    <section className="hero-gradient relative w-full overflow-hidden text-white">
      <HeroDecorations />
      <div className="relative z-10 mx-auto grid w-full max-w-[1120px] gap-12 px-5 pb-20 pt-14 sm:px-8 md:grid-cols-[1.15fr_1fr] md:items-center md:pb-24 md:pt-[84px]">
        <div className="min-w-0">
          <span
            className="welcome-fade-up inline-flex items-center gap-2 rounded-full border border-brand-200/50 bg-white/10 px-4 py-1.5 text-xs font-semibold text-white"
            style={{ '--fade-delay': '0s' }}
          >
            <Droplets size={15} aria-hidden="true" />Laundry tracking, made simple
          </span>

          <h1 className="mt-6 text-[40px] font-bold leading-[1.05] sm:text-[52px] lg:text-[58px]">
            <span className="welcome-fade-up inline-block" style={{ '--fade-delay': '0s' }}>Spin it.{' '}</span>
            <span className="welcome-fade-up inline-block" style={{ '--fade-delay': '0.15s' }}>Track it.{' '}</span>
            <span className="welcome-fade-up relative inline-block text-gold" style={{ '--fade-delay': '0.3s' }}>
              Wear it.
              <span aria-hidden="true" className="welcome-underline-bar absolute -bottom-1 left-0 h-1 w-full rounded-full bg-gold" />
            </span>
          </h1>

          <p
            className="welcome-fade-up mt-5 max-w-[500px] text-lg leading-[1.55] text-brand-100"
            style={{ '--fade-delay': '0.5s' }}
          >
            Find a laundry shop near you and follow your order from drop-off to pickup.
          </p>

          <form
            onSubmit={search}
            className="welcome-fade-up mt-8 w-full max-w-[560px] rounded-[28px] bg-white p-2 shadow-[0_24px_60px_rgba(2,6,23,0.35)]"
            style={{ '--fade-delay': '0.7s' }}
          >
            <div className="flex flex-col gap-2 md:flex-row md:items-center">
              <label htmlFor="welcome-municipality" className="sr-only">Municipality or city</label>
              <select
                id="welcome-municipality"
                value={municipality}
                onChange={(event) => setMunicipality(event.target.value)}
                className="min-h-12 flex-1 cursor-pointer rounded-full border-0 bg-transparent px-4 text-sm font-medium text-slate-900 outline-none transition focus-visible:ring-2 focus-visible:ring-brand-300"
              >
                <option value="">Select your municipality / city</option>
                {CEBU_MUNICIPALITIES.map((name) => <option key={name} value={name}>{name}</option>)}
              </select>
              <span aria-hidden="true" className="hidden h-6 w-px shrink-0 bg-slate-200 md:block" />
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => navigate(nearMeShopTarget())}
                  className="inline-flex min-h-12 flex-1 items-center justify-center gap-2 rounded-full px-4 text-sm font-semibold text-brand transition hover:bg-brand-50 md:flex-none"
                >
                  <Navigation size={16} aria-hidden="true" />Use my location
                </button>
                <button type="submit" className="welcome-shine btn-accent min-h-12 flex-1 px-6 md:flex-none">
                  <Search size={16} aria-hidden="true" />Find a shop
                </button>
              </div>
            </div>
          </form>

          <div className="welcome-fade-up mt-5" style={{ '--fade-delay': '0.9s' }}>
            <Link
              to="/track-order"
              className="inline-flex w-fit items-center text-sm font-bold text-white underline decoration-gold decoration-[3px] underline-offset-4 transition hover:text-brand-100"
            >
              Track my order
            </Link>
            <p className="mt-1 text-xs text-brand-200">Track with your order code, no account needed.</p>
          </div>
        </div>

        <div className="welcome-float relative w-full max-w-[420px] justify-self-center md:justify-self-end" aria-hidden="true">
          <div className="rounded-[28px] border border-white/15 bg-white/[0.12] p-6 shadow-[0_30px_80px_rgba(2,6,23,0.45)] backdrop-blur-md">
            <p className="text-[11px] font-bold uppercase tracking-[0.2em] text-brand-100">Sample order · LABA LABA</p>
            <div className="mt-3 flex items-center justify-between gap-3">
              <p className="text-2xl font-bold leading-tight">Ready for pickup</p>
              <span className="shrink-0 rounded-full bg-gold px-3 py-1 text-xs font-bold text-brand-dark">Ready</span>
            </div>
            <SampleTracker />
            <p className="mt-4 text-xs leading-5 text-brand-200">Live status from drop-off to pickup. Sample data.</p>
          </div>
        </div>
      </div>
    </section>
  );
}

export function WelcomeTicker() {
  const [municipalities, setMunicipalities] = useState(null);

  useEffect(() => {
    let active = true;
    loadServedMunicipalities()
      .then((list) => { if (active) setMunicipalities(list); })
      .catch(() => { if (active) setMunicipalities(null); });
    return () => { active = false; };
  }, []);

  if (!municipalities) return null;

  return (
    <section aria-label="Municipalities with active shops" className="welcome-marquee border-b border-slate-200 bg-white">
      <div className="mx-auto flex w-full max-w-[1120px] items-center gap-4 px-5 sm:px-8">
        <p className="shrink-0 py-3 text-[11px] font-bold uppercase tracking-[0.2em] text-slate-500">Now serving</p>
        <div className="relative flex-1 overflow-hidden py-3">
          <div className="welcome-marquee-track">
            {[0, 1].map((copy) => (
              <ul key={copy} aria-hidden={copy === 1 ? 'true' : undefined} className="flex shrink-0 items-center">
                {municipalities.map((name) => (
                  <li key={`${copy}-${name}`} className="flex items-center whitespace-nowrap text-sm font-medium text-slate-700">
                    {name}
                    <span aria-hidden="true" className="mx-3 text-gold">·</span>
                  </li>
                ))}
              </ul>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}

export function WelcomeSteps() {
  return (
    <section aria-labelledby="welcome-how-heading">
      <h2 id="welcome-how-heading" className="sr-only">How it works</h2>
      <div className="grid gap-4 sm:grid-cols-3">
        {HOW_IT_WORKS.map(({ number, title, copy }) => (
          <article
            key={number}
            className="rounded-[20px] border border-line bg-white p-6 shadow-sm transition duration-200 hover:-translate-y-1 hover:shadow-soft"
          >
            <span className="grid h-10 w-10 place-items-center rounded-xl bg-brand-50 text-sm font-bold text-brand">{number}</span>
            <h3 className="mt-4 text-base font-semibold text-ink">{title}</h3>
            <p className="mt-1 text-sm leading-6 text-slate-500">{copy}</p>
          </article>
        ))}
      </div>
    </section>
  );
}

export function WelcomeOwnerBanner() {
  return (
    <section className="mt-6 rounded-[28px] bg-brand-950 px-6 py-8 text-white sm:px-10 sm:py-10 md:flex md:items-center md:justify-between md:gap-8">
      <div>
        <h2 className="text-2xl font-semibold leading-tight sm:text-3xl">Own a laundry shop?</h2>
        <p className="mt-2 max-w-xl text-sm leading-6 text-brand-100">
          Register your shop to manage orders, staff and payments in one workspace.
        </p>
      </div>
      <Link to="/register-shop" className="btn-accent mt-5 min-h-11 shrink-0 px-6 sm:mt-6 md:mt-0">Get started</Link>
    </section>
  );
}
