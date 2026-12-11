import { useEffect, useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { LoaderCircle, Mail } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import { shouldRedirectEmptyInbox } from '@shared/utils/invitationInbox.js';
import { formatDateTime } from '@shared/utils/formatters.js';
import { Card, ListRow, PageHeader, StatusChip } from '@shared/components/BentoUI.jsx';

const dateTime = (value) => formatDateTime(value) === '\u2014' ? 'Not recorded' : formatDateTime(value);

function Loading({ label = 'Loading\u2026' }) {
  return <div role="status" className="flex min-h-40 items-center justify-center gap-3 text-sm text-slate-500"><LoaderCircle size={20} className="animate-spin text-brand" />{label}</div>;
}
function ErrorBox({ message, onRetry }) {
  if (!message) return null;
  return <div role="alert" className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800"><span>{message}</span>{onRetry && <button type="button" onClick={onRetry} className="min-h-9 rounded-lg px-3 font-semibold hover:bg-rose-100">Try again</button>}</div>;
}
function Empty({ icon: Icon = Mail, title, children }) {
  return <div className="rounded-2xl border border-dashed border-slate-200 bg-white px-6 py-10 text-center"><Icon size={23} className="mx-auto text-brand" /><h3 className="mt-3 font-semibold text-ink">{title}</h3>{children && <p className="mx-auto mt-2 max-w-lg text-sm leading-6 text-slate-500">{children}</p>}</div>;
}

export function CustomerInvitationsPage() {
  const { firebaseUser, syncSession } = useAuth();
  const navigate = useNavigate();
  const [invitations, setInvitations] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [busy, setBusy] = useState(false);
  const [confirmTarget, setConfirmTarget] = useState(null);
  const [toast, setToast] = useState(null);

  useEffect(() => {
    let active = true;
    setLoading(true); setError('');
    api.get('/api/me/invitations')
      .then(({ data }) => { if (active) setInvitations(Array.isArray(data) ? data : []); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  const performAction = async () => {
    const { action, invitation } = confirmTarget;
    setBusy(true); setError('');
    try {
      const { data } = await api.post(`/api/me/invitations/${encodeURIComponent(invitation.invitationId)}/${action}`);
      if (action === 'accept') {
        await firebaseUser.getIdToken(true);
        await syncSession(firebaseUser);
        setConfirmTarget(null);
        window.dispatchEvent(new Event('spindletrack:invitations-changed'));
        navigate('/staff', { replace: true, state: { toast: `Welcome to ${data?.shopName || invitation.shopName || 'the shop'} as staff.` } });
      } else {
        setConfirmTarget(null);
        setToast({ type: 'success', message: `Invitation to ${invitation.shopName} declined.` });
        window.dispatchEvent(new Event('spindletrack:invitations-changed'));
        setReload((value) => value + 1);
      }
    } catch (reason) {
      const message = apiErrorMessage(reason, `The invitation could not be ${action}ed.`);
      setToast({ type: 'error', message });
      throw new Error(message);
    } finally { setBusy(false); }
  };

  if (shouldRedirectEmptyInbox({ loading, error, invitations })) return <Navigate to="/customer/orders" replace />;

  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <PageHeader eyebrow="Customer" title="Invitations" description="Review shop invitations sent to your verified email address." />
    <ErrorBox message={error} onRetry={() => setReload((value) => value + 1)} />
    {loading ? <Loading label={'Loading your invitations\u2026'} /> : !invitations?.length ? <Empty icon={Mail} title="No pending invitations">New invitations sent to your verified email will appear here.</Empty> : <Card className="divide-y divide-line/70">{invitations.map((invitation) => <ListRow key={invitation.invitationId} primary={invitation.shopName} secondary={`Invited ${dateTime(invitation.invitedAt)} \u00b7 Expires ${dateTime(invitation.expiresAt)}`} status={<><StatusChip tone="warning">Pending</StatusChip><button type="button" disabled={busy} onClick={() => setConfirmTarget({ action: 'accept', invitation })} className="btn-primary min-h-9 px-3 text-xs">Accept</button><button type="button" disabled={busy} onClick={() => setConfirmTarget({ action: 'decline', invitation })} className="min-h-9 rounded-lg border border-rose-200 px-3 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50">Decline</button></>} />)}</Card>}
    {confirmTarget && <ConfirmDialog title={confirmTarget.action === 'accept' ? 'Accept shop invitation?' : 'Decline shop invitation?'} message={`${confirmTarget.action === 'accept' ? 'Join' : 'Decline the invitation to'} \u201c${confirmTarget.invitation.shopName}\u201d? ${confirmTarget.action === 'accept' ? 'Your account will become staff for this shop.' : 'The invitation will be removed from your pending inbox.'}`} confirmLabel={confirmTarget.action === 'accept' ? 'Accept invitation' : 'Decline invitation'} cancelLabel="Cancel" tone={confirmTarget.action === 'decline' ? 'danger' : 'default'} loading={busy} onConfirm={performAction} onCancel={() => setConfirmTarget(null)} formatError={apiErrorMessage} />}
  </>;
}
export default CustomerInvitationsPage;
