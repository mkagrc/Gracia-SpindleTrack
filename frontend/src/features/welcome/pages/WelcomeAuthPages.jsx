import { useEffect, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { ArrowRight, Eye, EyeOff, LoaderCircle } from 'lucide-react';
import { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import Brand from '@shared/layout/Brand.jsx';
import BrandLogo from '@shared/layout/BrandLogo.jsx';
import WelcomeHero, { WelcomeActiveShops, WelcomeFaq, WelcomeOwnerBanner, WelcomeSteps } from '@features/welcome/components/WelcomeHero.jsx';
import { Card, PageHeader as PageHeading } from '@shared/components/BentoUI.jsx';
import {
  RESEND_COOLDOWN_SECONDS,
  VERIFICATION_SENT_MESSAGE,
  VERIFY_BEFORE_SIGNIN_MESSAGE,
  cooldownRemainingSeconds as passwordResetCooldownSeconds,
} from '@shared/services/emailVerificationAuth.js';
import { postAuthDestination, takeInvitationReturn } from '@shared/utils/invitationReturn.js';
import {
  PUBLIC_DIRECTORY_LABEL,
  PUBLIC_DIRECTORY_PATH,
  WELCOME_AUTH_LABEL,
  WELCOME_AUTH_PATH,
  authModeFromPath,
  passwordVisibilityLabel,
} from '@features/welcome/utils/welcomeAuth.js';
import {
  PASSWORD_RESET_COOLDOWN_SECONDS,
  PASSWORD_RESET_MESSAGE,
  cooldownRemainingSeconds,
  friendlyPasswordError,
  validatePasswordResetEmail,
} from '@shared/services/passwordAuth.js';
import { ErrorBanner, homeFor, TERMS_VERSION, TextField } from '@shared/components/AppPrimitives.jsx';
import CustomerAddressFields, { EMPTY_CUSTOMER_ADDRESS } from '@shared/components/CustomerAddressFields.jsx';
import { forwardGeocode } from '@shared/services/publicShopDirectory.js';
import { APPROXIMATE_LOCATION_NOTE, composeCustomerAddress, resolveProfileCoordinates } from '@shared/utils/customerAddress.js';
import { validateProfileDraft } from '@shared/utils/profileDraft.js';

const MARKETING_LINKS = [
  { id: 'active-shops', label: 'Active shops' },
  { id: 'faq', label: 'FAQ' },
];

function MarketingHeader() {
  const [scrolled, setScrolled] = useState(false);
  const [active, setActive] = useState('');
  const [open, setOpen] = useState(false);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined') return undefined;
    const nodes = MARKETING_LINKS
      .map((link) => document.getElementById(link.id))
      .filter(Boolean);
    const observer = new IntersectionObserver((entries) => {
      for (const entry of entries) {
        if (entry.isIntersecting) setActive(entry.target.id);
      }
    }, { rootMargin: '-40% 0px -50% 0px', threshold: 0 });
    nodes.forEach((node) => observer.observe(node));
    return () => observer.disconnect();
  }, []);

  const jump = (event, id) => {
    event.preventDefault();
    setOpen(false);
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    window.history.replaceState(null, '', `#${id}`);
  };

  return (
    <header className={`marketing-header ${scrolled ? 'is-scrolled' : ''}`}>
      <div className="marketing-header-inner">
        <div className="flex min-w-0 items-center gap-8">
          <Brand />
          <nav aria-label="Welcome navigation" className="marketing-nav hidden md:flex">
            <Link to={PUBLIC_DIRECTORY_PATH} className="marketing-nav-link">
              {PUBLIC_DIRECTORY_LABEL}
            </Link>
            {MARKETING_LINKS.map((link) => (
              <a
                key={link.id}
                href={`#${link.id}`}
                onClick={(event) => jump(event, link.id)}
                className={`marketing-nav-link ${active === link.id ? 'is-active' : ''}`}
              >
                {link.label}
              </a>
            ))}
          </nav>
        </div>
        <div className="flex items-center gap-2">
          <Link to={WELCOME_AUTH_PATH} className="marketing-signup">
            {WELCOME_AUTH_LABEL}<ArrowRight size={16} aria-hidden="true" />
          </Link>
          <button
            type="button"
            aria-label={open ? 'Close menu' : 'Open menu'}
            aria-expanded={open}
            aria-controls="marketing-mobile-menu"
            onClick={() => setOpen((value) => !value)}
            className="marketing-burger md:hidden"
          >
            <span aria-hidden="true" />
            <span aria-hidden="true" />
            <span aria-hidden="true" />
          </button>
        </div>
      </div>
      <div id="marketing-mobile-menu" className={`marketing-mobile-panel md:hidden ${open ? 'is-open' : ''}`}>
        <Link to={PUBLIC_DIRECTORY_PATH} className="marketing-mobile-link" onClick={() => setOpen(false)}>
          {PUBLIC_DIRECTORY_LABEL}
        </Link>
        {MARKETING_LINKS.map((link) => (
          <a key={link.id} href={`#${link.id}`} onClick={(event) => jump(event, link.id)} className="marketing-mobile-link">
            {link.label}
          </a>
        ))}
        <Link to={WELCOME_AUTH_PATH} className="marketing-mobile-link is-signup" onClick={() => setOpen(false)}>
          {WELCOME_AUTH_LABEL}<ArrowRight size={15} aria-hidden="true" />
        </Link>
      </div>
    </header>
  );
}

export function PublicFrame({ children, marketing = false, auth = false }) {
  return (
    <div className={`flex min-h-[100dvh] flex-col ${auth ? 'auth-page' : 'bg-canvas'}`}>
      {marketing ? (
        <MarketingHeader />
      ) : (
        <header className="border-b border-[#E3EAF2] bg-white">
          <div className="mx-auto flex min-h-[68px] max-w-7xl items-center justify-between gap-4 px-5 sm:px-8">
            <Brand />
            <Link to={WELCOME_AUTH_PATH} className="marketing-signup">
              {WELCOME_AUTH_LABEL}<ArrowRight size={16} aria-hidden="true" />
            </Link>
          </div>
        </header>
      )}
      <div className="flex flex-1 flex-col">{children}</div>
      <footer className="mt-auto border-t border-slate-200 bg-white px-5 py-5 text-center text-xs text-slate-400"><div className="flex justify-center"><BrandLogo size="sm" /></div><p className="mt-2">SpindleTrack - Multi-shop laundry workspace</p></footer>
    </div>
  );
}

export function HomePage() {
  const { session } = useAuth();
  if (session) return <Navigate to={homeFor(session)} replace />;
  return (
    <PublicFrame marketing>
      <div className="welcome-page flex-1">
        <WelcomeHero />
        <div className="mx-auto w-full max-w-[1180px] px-5 py-14 sm:px-8">
          <WelcomeSteps />
          <WelcomeActiveShops />
          <WelcomeFaq />
          <WelcomeOwnerBanner />
        </div>
      </div>
    </PublicFrame>
  );
}

function PasswordField({ id, label, value, onChange, autoComplete }) {
  const [visible, setVisible] = useState(false);
  const toggleLabel = passwordVisibilityLabel(visible);
  return (
    <div>
      <label htmlFor={id} className="field-label">{label}</label>
      <div className="relative mt-1.5">
        <input
          id={id}
          type={visible ? 'text' : 'password'}
          required
          minLength={6}
          autoComplete={autoComplete}
          value={value}
          onChange={onChange}
          className="field-input pr-11"
        />
        <button
          type="button"
          onClick={() => setVisible((current) => !current)}
          aria-label={toggleLabel}
          aria-pressed={visible}
          aria-controls={id}
          title={toggleLabel}
          className="absolute right-1.5 top-1/2 grid h-8 w-8 -translate-y-1/2 place-items-center rounded-lg text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand/40"
        >
          {visible ? <EyeOff size={17} aria-hidden="true" /> : <Eye size={17} aria-hidden="true" />}
        </button>
      </div>
    </div>
  );
}

export function SignInPage() {
  const navigate = useNavigate(); const location = useLocation();
  const { signInGoogle, signInEmail, createEmailAccount, resendEmailVerification, sessionError, clearSessionError } = useAuth();
  const mode = authModeFromPath(location.pathname);
  const [email, setEmail] = useState(''); const [password, setPassword] = useState(''); const [confirm, setConfirm] = useState('');
  const [fullName, setFullName] = useState(''); const [mobileNumber, setMobileNumber] = useState('');
  const [customerAddress, setCustomerAddress] = useState({ ...EMPTY_CUSTOMER_ADDRESS });
  const [busy, setBusy] = useState(false); const [error, setError] = useState(''); const [notice, setNotice] = useState(location.state?.notice || '');
  const [needsVerification, setNeedsVerification] = useState(false); const [verifyBusy, setVerifyBusy] = useState(false);
  const [cooldownUntilMs, setCooldownUntilMs] = useState(0);
  const [cooldownLeft, setCooldownLeft] = useState(0);
  useEffect(() => {
    const remaining = passwordResetCooldownSeconds(cooldownUntilMs);
    setCooldownLeft(remaining);
    if (remaining <= 0) return undefined;
    const timer = setInterval(() => {
      const next = passwordResetCooldownSeconds(cooldownUntilMs);
      setCooldownLeft(next);
      if (next <= 0) clearInterval(timer);
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldownUntilMs]);
  const go = (session) => {
    const target = location.state?.from;
    const fallback = target ? `${target.pathname || '/'}${target.search || ''}${target.hash || ''}` : '';
    const returnPath = takeInvitationReturn() || postAuthDestination(session, fallback);
    navigate(returnPath, { replace: true });
  };
  const resendVerification = async () => {
    if (cooldownLeft > 0 || verifyBusy) return;
    if (!email.trim() || !password) {
      setError('Enter your email and password below, then click Resend verification email.');
      return;
    }
    setVerifyBusy(true); setError(''); setNotice(''); clearSessionError();
    try {
      const result = await resendEmailVerification(email.trim(), password);
      if (result?.alreadyVerified) {
        setNeedsVerification(false);
        setNotice('Your email is already verified. Click Sign in to continue.');
      } else {
        setCooldownUntilMs(Date.now() + RESEND_COOLDOWN_SECONDS * 1000);
        setNotice(VERIFICATION_SENT_MESSAGE);
      }
    } catch (reason) {
      setError(friendly(reason));
    } finally {
      setVerifyBusy(false);
    }
  };
  const friendly = (reason) => {
    const code = reason?.code || '';
    if (code.includes('popup-closed-by-user')) return 'The Google sign-in window was closed before finishing.';
    if (['invalid-credential', 'wrong-password', 'user-not-found'].some((item) => code.includes(item))) return 'Email or password was not recognized.';
    if (code.includes('email-already-in-use')) return 'An account already uses this email. Sign in instead.';
    if (code.includes('weak-password')) return 'Use a password with at least 6 characters.';
    if (code.includes('too-many-requests')) return 'Too many requests. Please wait a moment before trying again.';
    return apiErrorMessage(reason, reason?.message || 'Sign-in could not be completed. Please try again.');
  };
  const doGoogle = async () => { setBusy(true); setError(''); setNeedsVerification(false); clearSessionError(); try { go(await signInGoogle()); } catch (e) { setError(friendly(e)); } finally { setBusy(false); } };
  const doSubmit = async (event) => {
    event.preventDefault(); setBusy(true); setError(''); setNotice(''); clearSessionError();
    try {
      if (mode === 'create') {
        if (password !== confirm) throw new Error('Passwords do not match.');
        const composed = composeCustomerAddress(customerAddress);
        const profile = { fullName: fullName.trim(), mobileNumber: mobileNumber.trim(), address: composed };
        const validation = validateProfileDraft({ ...profile, requireMobile: true, requireAddress: true });
        if (validation) { setError(validation); return; }
        if (!customerAddress.street.trim()) { setError('Street / Barangay is required.'); return; }
        const coordinates = await resolveProfileCoordinates({
          address: composed,
          street: customerAddress.street,
          municipality: customerAddress.municipality,
          province: customerAddress.province,
          gps: customerAddress.gps,
          addressAtGps: customerAddress.addressAtGps,
          geocode: forwardGeocode,
        });
        await createEmailAccount(email.trim(), password, {
          ...profile,
          latitude: coordinates.latitude,
          longitude: coordinates.longitude,
          locationPrecision: coordinates.locationPrecision,
        });
        const noticeText = ['CITY', 'NONE'].includes(coordinates.locationPrecision)
          ? `${VERIFICATION_SENT_MESSAGE} ${APPROXIMATE_LOCATION_NOTE}`
          : VERIFICATION_SENT_MESSAGE;
        setNeedsVerification(false);
        setPassword(''); setConfirm('');
        setNotice(noticeText);
        navigate('/sign-in', { replace: true, state: { notice: noticeText } });
      } else {
        setNeedsVerification(false);
        go(await signInEmail(email.trim(), password));
      }
    } catch (e) {
      if (e?.code === 'auth/email-not-verified' || e?.message === VERIFY_BEFORE_SIGNIN_MESSAGE) {
        setNeedsVerification(true);
        setError(VERIFY_BEFORE_SIGNIN_MESSAGE);
      } else {
        setNeedsVerification(false);
        setError(friendly(e));
      }
    } finally { setBusy(false); }
  };
  return <PublicFrame auth><main className="auth-shell" style={mode === 'create' ? { alignItems: 'flex-start' } : undefined}><section className="bento-card auth-card w-full"><div className="mx-auto grid h-14 w-14 place-items-center"><BrandLogo variant="icon" size="lg" /></div><h1 className="mt-5 text-center text-2xl font-semibold text-ink">{mode === 'create' ? 'Create your account' : 'Welcome back'}</h1><p className="mt-2 text-center text-sm leading-6 text-slate-500">Sign in to your secure shop workspace. Email/password accounts must verify their email.</p><ErrorBanner error={error || sessionError} />{needsVerification && mode === 'signin' && <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2.5"><span className="text-xs text-amber-900">Need another verification link?</span><button type="button" disabled={verifyBusy || busy || cooldownLeft > 0} onClick={resendVerification} className="min-h-9 rounded-lg border border-amber-300 bg-white px-3 text-xs font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-50">{verifyBusy ? 'Sending\u2026' : cooldownLeft > 0 ? `Resend verification email (${cooldownLeft}s)` : 'Resend verification email'}</button></div>}{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<button type="button" onClick={doGoogle} disabled={busy} className="mt-6 inline-flex min-h-12 w-full items-center justify-center gap-3 rounded-xl border border-slate-200 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60">{busy ? <LoaderCircle size={18} className="animate-spin" /> : <span className="font-bold text-blue-600">G</span>}Continue with Google</button><div className="my-6 flex items-center gap-3 text-[10px] uppercase tracking-widest text-slate-400"><span className="h-px flex-1 bg-slate-200" />or email and password<span className="h-px flex-1 bg-slate-200" /></div><form className="space-y-4" onSubmit={doSubmit}>{mode === 'create' && <TextField label="Full name" required maxLength={160} autoComplete="name" value={fullName} onChange={(e) => setFullName(e.target.value)} />}<TextField label="Email address" type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />{mode === 'create' && <CustomerAddressFields value={customerAddress} onChange={setCustomerAddress} required />}{mode === 'create' && <TextField label="Phone number" type="tel" required autoComplete="tel" placeholder="09171234567" value={mobileNumber} onChange={(e) => setMobileNumber(e.target.value)} />}<PasswordField id="signin-password" label="Password" autoComplete={mode === 'create' ? 'new-password' : 'current-password'} value={password} onChange={(e) => setPassword(e.target.value)} />{mode === 'create' && <PasswordField id="signin-confirm-password" label="Confirm password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />}<button disabled={busy} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Please wait\u2026' : mode === 'create' ? 'Create account' : 'Sign in'}</button></form>{mode === 'signin' && <Link to="/forgot-password" className="mt-4 block text-center text-sm font-semibold text-brand">Forgot password?</Link>}{mode === 'create' ? <p className="mt-5 text-center text-sm text-slate-600">Already have an account? <Link to="/sign-in" className="font-semibold text-brand">Sign in</Link></p> : <p className="mt-5 text-center text-sm text-slate-600">New to SpindleTrack? <Link to="/create-account" onClick={() => { setError(''); setNotice(''); setNeedsVerification(false); }} className="font-semibold text-brand">Create an account</Link></p>}<p className="mt-3 text-center text-xs leading-5 text-slate-400">New accounts start as customers. A verified email is required to continue.</p></section></main></PublicFrame>;
}

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const { sendPasswordResetLink } = useAuth();
  const [email, setEmail] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [cooldownUntilMs, setCooldownUntilMs] = useState(0);
  const [cooldownLeft, setCooldownLeft] = useState(0);

  useEffect(() => {
    const update = () => setCooldownLeft(cooldownRemainingSeconds(cooldownUntilMs));
    update();
    if (!cooldownUntilMs || cooldownUntilMs <= Date.now()) return undefined;
    const timer = setInterval(update, 1000);
    return () => clearInterval(timer);
  }, [cooldownUntilMs]);

  const submit = async (event) => {
    event.preventDefault();
    const validation = validatePasswordResetEmail(email);
    if (validation) { setError(validation); setNotice(''); return; }
    if (cooldownLeft > 0 || busy) return;
    setBusy(true); setError(''); setNotice('');
    try {
      const message = await sendPasswordResetLink(email.trim());
      setNotice(message || PASSWORD_RESET_MESSAGE);
      setCooldownUntilMs(Date.now() + PASSWORD_RESET_COOLDOWN_SECONDS * 1000);
    } catch (reason) {
      setError(friendlyPasswordError(reason, 'We could not send the reset link. Please try again.'));
    } finally { setBusy(false); }
  };

  return <PublicFrame auth><main className="mx-auto flex w-full max-w-[440px] flex-1 items-center px-5 py-10"><section className="bento-card w-full"><h1 className="text-2xl font-semibold text-ink">Forgot password?</h1><p className="mt-2 text-sm leading-6 text-slate-500">Enter your email and we’ll send a password reset link.</p><div className="mt-5"><ErrorBanner error={error} /></div>{notice && <p role="status" className="mt-4 rounded-xl bg-emerald-50 p-3 text-sm leading-6 text-emerald-800">{notice}</p>}<form className="mt-5 space-y-4" onSubmit={submit}><TextField label="Email address" type="email" autoComplete="email" value={email} onChange={(event) => { setEmail(event.target.value); setError(''); }} aria-invalid={Boolean(error)} /><button type="submit" disabled={busy || cooldownLeft > 0} className="min-h-12 w-full rounded-xl bg-brand px-5 font-semibold text-white hover:bg-brand-700 disabled:opacity-60">{busy ? 'Sending…' : cooldownLeft > 0 ? `Send reset link (${cooldownLeft}s)` : 'Send reset link'}</button></form><button type="button" onClick={() => navigate('/sign-in')} className="mt-5 w-full text-center text-sm font-semibold text-brand">Back to sign in</button></section></main></PublicFrame>;
}

export function LegalPage({ kind }) {
  const isTerms = kind === 'terms';
  return <>
    <PageHeading eyebrow="Legal" title={isTerms ? 'Terms of Service' : 'Privacy Policy'} description={isTerms ? `Version ${TERMS_VERSION}. These terms apply when you create an account, order, or register a shop.` : `Version ${TERMS_VERSION}. How SpindleTrack collects, uses, and protects your information.`} />
    <Card className="max-w-4xl">
      <div className="prose-spindletrack space-y-5 text-sm leading-7 text-slate-700">
        {(isTerms ? [
          ['Accounts', 'You are responsible for the accuracy of your account details and for keeping your sign-in credentials secure. One person may hold only the role assigned to their account.'],
          ['Shop applications', 'A customer who applies to become a shop owner remains a customer until a platform administrator approves the application. Applications may be approved, rejected, or returned for changes with a reason. Verification documents must be genuine and belong to the applicant or business.'],
          ['Orders and payments', 'Order totals, pickup or delivery arrangements, and payment methods are shown before you confirm. Online payments are processed by PayPal; cash payments are settled directly with the shop at claim.'],
          ['Acceptable use', 'Do not misuse the service, submit false information, attempt to access another person’s documents or orders, or interfere with the platform.'],
          ['Verification documents', 'Documents you upload are private. Only you and platform administrators can open them through the authenticated API.'],
          ['Suspension and closure', 'Shops that violate these terms or submit invalid documents may be deactivated. You may withdraw a pending application at any time.'],
          ['Changes', 'We may update these terms and record the version you accepted when you submit an application. Continued use after an update means you accept the revised terms.'],
        ] : [
          ['Information we collect', 'Account details (name, email, mobile number), shop application details, verification documents, order history, ratings, and technical logs needed to operate the service.'],
          ['How we use it', 'To create and secure accounts, review shop applications, process orders, calculate reports, respond to support requests, and prevent fraud or abuse.'],
          ['Who can see it', 'Customers see their own orders. Shop owners and staff see orders and reports for their shop. Platform administrators see shop applications, attached documents, and aggregate counts. Verification files are never served from a public URL.'],
          ['Service providers', 'We use Firebase for authentication and data storage, PayPal for online payments, Brevo for transactional email, and OpenStreetMap/Nominatim for map search. Each provider processes only what is needed for its function.'],
          ['Retention', 'Application and review records and their documents are retained for audit purposes, including after withdrawal, unless a shorter period is required by law.'],
          ['Security', 'Access is enforced server-side by role. Private documents are stored outside the public web root and opened only through authenticated endpoints.'],
          ['Your choices', 'You may update your profile, withdraw a pending shop application, and contact the platform administrator to request correction of your information.'],
        ]).map(([title, body]) => (
          <section key={title}>
            <h2 className="text-base font-bold text-ink">{title}</h2>
            <p className="mt-1">{body}</p>
          </section>
        ))}
        <p className="rounded-xl bg-slate-50 p-4 text-xs leading-6 text-slate-500">This page is provided for transparency and does not replace legal advice. For questions, contact the platform administrator through your account.</p>
      </div>
    </Card>
  </>;
}
