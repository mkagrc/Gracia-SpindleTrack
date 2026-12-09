import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ArrowRight, LoaderCircle, Mail } from 'lucide-react';
import { reload as reloadFirebaseUser, sendEmailVerification } from 'firebase/auth';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import { rememberInvitationReturn, takeInvitationReturn } from '@shared/utils/invitationReturn.js';
import { Card, PageHeader } from '@shared/components/BentoUI.jsx';

function ErrorBox({ message, onRetry }) {
  if (!message) return null;
  return <div role="alert" className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800"><span>{message}</span>{onRetry && <button type="button" onClick={onRetry} className="min-h-9 rounded-lg px-3 font-semibold hover:bg-rose-100">Try again</button>}</div>;
}

function InvitationVerificationState({ user }) {
  const { syncSession } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const resend = async () => {
    setBusy(true); setError(''); setNotice('');
    try { await sendEmailVerification(user, { url: window.location.href }); setNotice('Verification email sent. Open its link, then return here and check your status.'); }
    catch (reason) { setError(apiErrorMessage(reason, 'The verification email could not be resent.')); }
    finally { setBusy(false); }
  };
  const check = async () => {
    setBusy(true); setError(''); setNotice('');
    try {
      await reloadFirebaseUser(user);
      if (!user.emailVerified) { setError('Your email is still waiting for verification. Open the verification link, then try again.'); return; }
      await user.getIdToken(true);
      await syncSession(user);
    } catch (reason) { setError(apiErrorMessage(reason, 'Your verified session could not be refreshed.')); }
    finally { setBusy(false); }
  };
  return <main className="mx-auto flex w-full max-w-[440px] flex-1 items-center px-5 py-12"><section className="bento-card w-full"><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Staff invitation</p><h1 className="mt-2 text-2xl font-semibold text-ink">Waiting for email verification</h1><p className="mt-3 text-sm leading-6 text-slate-500">Verify the email address the shop owner invited. After verification, return here and refresh your verified session.</p><ErrorBox message={error} />{notice && <p role="status" className="mt-3 rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">{notice}</p>}<div className="mt-5 flex flex-wrap gap-3"><button type="button" disabled={busy} onClick={resend} className="btn-secondary min-h-11 px-4 text-sm">{busy ? <LoaderCircle size={16} className="animate-spin" /> : <Mail size={16} />}Resend verification email</button><button type="button" disabled={busy} onClick={check} className="btn-primary min-h-11 px-4 text-sm">{'I\u2019ve verified my email'}</button></div></section></main>;
}

export function AcceptInvitationPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const { firebaseUser, session, syncSession } = useAuth();
  const token = new URLSearchParams(location.search).get('token') || '';
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  useEffect(() => { if (session) takeInvitationReturn(); else rememberInvitationReturn(location); }, [location.pathname, location.search, session]);
  if (!session && firebaseUser && !firebaseUser.emailVerified) return <InvitationVerificationState user={firebaseUser} />;

  const invitationError = (reason) => {
    const message = apiErrorMessage(reason, 'The invitation could not be accepted.');
    const lower = message.toLowerCase();
    if (lower.includes('different email') || lower.includes('does not match')) return 'This invitation was sent to a different email address. Sign in with the invited email; the invited address is not displayed here.';
    if (lower.includes('verified') || lower.includes('verify')) return 'Verify your email address before accepting this invitation, then sign in again.';
    if (lower.includes('expired')) return 'This invitation has expired. Ask the shop owner to send a new invitation.';
    if (lower.includes('revoked') || lower.includes('no longer available')) return 'This invitation was revoked or is no longer available. Ask the shop owner for a new link.';
    if (lower.includes('already been used') || lower.includes('already accepted')) return 'This invitation has already been used.';
    if (lower.includes('cannot join another shop') || lower.includes('only an unassigned customer')) return 'This account is an owner, admin, or is already assigned to another shop and cannot accept this invitation.';
    if (lower.includes('invalid or no longer current')) return 'This invitation link is invalid or no longer current. Ask the shop owner for a new link.';
    return message;
  };

  const accept = async () => {
    if (!token) { setError('This invitation link is missing its token. Ask the shop owner to create a new one.'); return; }
    setBusy(true); setError('');
    try {
      const { data } = await api.post('/api/staff/invitations/accept', { token });
      await firebaseUser.getIdToken(true);
      await syncSession(firebaseUser);
      takeInvitationReturn();
      navigate('/staff', { replace: true, state: { toast: `You joined ${data.shopName || 'the shop'} as staff.` } });
    } catch (reason) { setError(invitationError(reason)); }
    finally { setBusy(false); }
  };

  if (!session) return <div className="mx-auto flex w-full max-w-[440px] flex-1 items-center px-5 py-12"><section className="bento-card w-full"><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Staff invitation</p><h1 className="mt-2 text-2xl font-semibold text-ink">{'You\u2019ve been invited to join a shop'}</h1><p className="mt-3 text-sm leading-6 text-slate-500">{'Sign in or create an account using the verified email address the shop owner invited. You\u2019ll return to this invitation after authentication.'}</p>{!token && <ErrorBox message="This invitation link is missing its token. Ask the shop owner for a new link." />}<div className="mt-5 flex flex-wrap gap-3"><Link to="/sign-in" state={{ from: { pathname: location.pathname, search: location.search } }} className="btn-primary min-h-11 px-4 text-sm">Sign in <ArrowRight size={16} /></Link><Link to="/sign-in?mode=create" state={{ from: { pathname: location.pathname, search: location.search } }} className="btn-secondary min-h-11 px-4 text-sm">Create account</Link></div></section></div>;

  return <>
    <PageHeader eyebrow="Staff invitation" title="Accept invitation" description="Only the verified email address invited by the owner can accept this link." />
    <Card className="max-w-[440px]"><ErrorBox message={error} />{!token && <ErrorBox message="This invitation link is missing its token. Ask the shop owner for a new link." />}<p className="text-sm leading-6 text-slate-600">Signed in as <strong className="break-all">{session.email}</strong>. Check that this is the invited account, then explicitly accept the invitation.</p><button type="button" disabled={busy || !token} onClick={accept} className="btn-primary mt-5 min-h-11 px-4 text-sm">{busy ? <LoaderCircle size={16} className="animate-spin" /> : <ArrowRight size={16} />}Accept invitation</button></Card>
  </>;
}
export default AcceptInvitationPage;
