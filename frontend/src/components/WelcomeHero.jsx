import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Activity, ArrowRight, Droplets, Package, Navigation, Search, ShoppingBag } from 'lucide-react';
import { CEBU_MUNICIPALITIES } from '../cebuMunicipalities.js';
import { nearMeShopTarget, shopSearchTarget } from '../welcomeSearch.js';

const STEPS = [
  { icon: Package, title: '1. Drop off', copy: 'Hand your laundry to a nearby shop.' },
  { icon: Activity, title: '2. Track every stage', copy: 'Follow progress with your order code.' },
  { icon: ShoppingBag, title: '3. Pick up', copy: 'Collect when your order is ready.' },
];

export function WelcomeSteps() {
  return (
    <section aria-label="How SpindleTrack works" className="mt-5 grid gap-4 sm:grid-cols-3">
      {STEPS.map(({ icon: Icon, title, copy }) => (
        <article key={title} className="bento-card flex items-start gap-3">
          <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-brand-50 text-brand"><Icon size={19} aria-hidden="true" /></span>
          <div><h2 className="text-sm font-semibold text-ink">{title}</h2><p className="mt-1 text-xs leading-5 text-slate-500">{copy}</p></div>
        </article>
      ))}
    </section>
  );
}

export default function WelcomeHero({ eyebrow = 'Laundry tracking, made simple', title, description, action }) {
  const navigate = useNavigate();
  const [municipality, setMunicipality] = useState('');
  const findShop = () => navigate(shopSearchTarget(municipality));
  const search = (event) => { event.preventDefault(); findShop(); };

  return (
    <section className="hero-gradient relative overflow-hidden rounded-[28px] px-6 py-10 text-white shadow-soft sm:px-10 sm:py-14">
      <div aria-hidden="true" className="pointer-events-none absolute -right-16 -top-24 h-72 w-72 rounded-full border border-white/10 bg-white/5" />
      <div aria-hidden="true" className="pointer-events-none absolute -bottom-32 right-24 h-72 w-72 rounded-full border border-white/10" />
      <div className="relative z-10 mx-auto max-w-3xl text-center">
        <span className="inline-flex items-center gap-2 rounded-full border border-white/20 bg-white/10 px-3.5 py-1.5 text-xs font-semibold text-brand-100"><Droplets size={15} aria-hidden="true" />{eyebrow}</span>
        <h1 className="mx-auto mt-6 max-w-3xl text-4xl font-semibold leading-[1.08] tracking-tight sm:text-5xl lg:text-6xl">{title}</h1>
        <p className="mx-auto mt-5 max-w-xl text-base leading-7 text-brand-100 sm:text-lg">{description}</p>
        <form onSubmit={search} className="mx-auto mt-9 flex w-full max-w-2xl flex-col gap-3 sm:flex-row">
          <label htmlFor="welcome-municipality" className="sr-only">Municipality or city</label>
          <select id="welcome-municipality" value={municipality} onChange={(event) => setMunicipality(event.target.value)} className="min-h-12 flex-1 rounded-xl border border-white/20 bg-white px-4 text-sm text-slate-900 outline-none transition placeholder:text-slate-400 focus:border-gold focus:ring-4 focus:ring-gold/30">
            <option value="">Select your municipality / city</option>
            {CEBU_MUNICIPALITIES.map((name) => <option key={name} value={name}>{name}</option>)}
          </select>
          <button type="button" onClick={() => navigate(nearMeShopTarget())} className="btn-ghost-on-dark min-h-12 shrink-0 px-4"><Navigation size={17} aria-hidden="true" />Use my location</button>
        </form>
        <div className="mx-auto mt-4 flex w-full max-w-2xl flex-col justify-center gap-3 sm:flex-row">
          <button type="button" onClick={findShop} className="btn-accent min-h-12 px-6"><Search size={17} aria-hidden="true" />Find a shop</button>
          <Link to="/track-order" className="btn-ghost-on-dark min-h-12 px-6"><Package size={17} aria-hidden="true" />Track my order</Link>
        </div>
        <p className="mt-3 text-xs leading-5 text-brand-200">Track with your order code, no account needed.</p>
        {action && <div className="mt-5 flex justify-center">{action}</div>}
      </div>
    </section>
  );
}

export function WelcomeHeroTitle({ prefix, highlight }) {
  return <>{prefix}<span className="text-gold">{highlight}</span></>;
}

export function WelcomeHeroAction({ to, children }) {
  return <Link to={to} className="inline-flex min-h-11 items-center gap-2 rounded-full bg-white px-4 text-sm font-semibold text-slate-900 transition hover:bg-brand-50">{children}<ArrowRight size={15} /></Link>;
}
