import { useEffect, useRef, useState } from 'react';
import { Clipboard, LoaderCircle, Mail, Users } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import { formatDateTime } from '@shared/utils/formatters.js';
import { PageHeader } from '@shared/components/BentoUI.jsx';
const dateTime = (value) => formatDateTime(value) === '\u2014' ? 'Not recorded' : formatDateTime(value);

function Loading({ label = 'Loading\u2026' }) {
  return <div role="status" className="flex min-h-40 items-center justify-center gap-3 text-sm text-slate-500"><LoaderCircle size={20} className="animate-spin text-brand" />{label}</div>;
}
function ErrorBox({ message, onRetry }) {
  if (!message) return null;
  return <div role="alert" className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800"><span>{message}</span>{onRetry && <button type="button" onClick={onRetry} className="min-h-9 rounded-lg px-3 font-semibold hover:bg-rose-100">Try again</button>}</div>;
}
function Empty({ icon: Icon = Users, title, children }) {
  return <div className="rounded-2xl border border-dashed border-slate-200 bg-white px-6 py-10 text-center"><Icon size={23} className="mx-auto text-brand" /><h3 className="mt-3 font-semibold text-ink">{title}</h3>{children && <p className="mx-auto mt-2 max-w-lg text-sm leading-6 text-slate-500">{children}</p>}</div>;
}
function Panel({ title, count, countBadge = false, className = '', children }) {
  return <section className={`rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-6 ${className}`}><div className="mb-4 flex items-center justify-between gap-3"><h2 className="font-semibold text-ink">{title}</h2>{count !== undefined && (countBadge ? <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-600">{count}</span> : <span className="text-xs text-slate-400">{count}</span>)}</div>{children}</section>;
}

export function OwnerStaffPage({ embedded = false }) {
  const [staff, setStaff] = useState(null);
  const [invitations, setInvitations] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [busy, setBusy] = useState(false);
  const [email, setEmail] = useState('');
  const [inviteLinks, setInviteLinks] = useState({});
  const [confirmTarget, setConfirmTarget] = useState(null);
  const [toast, setToast] = useState(null);
  const [invitationTab, setInvitationTab] = useState('pending');
  const [showHistory, setShowHistory] = useState(false);
  const emailRef = useRef(null);

  useEffect(() => {
    let active = true;
    setLoading(true); setError('');
    Promise.all([api.get('/api/shops/mine/staff'), api.get('/api/shops/mine/staff/invitations')])
      .then(([staffResult, invitationResult]) => {
        if (!active) return;
        setStaff(Array.isArray(staffResult.data) ? staffResult.data : []);
        setInvitations(Array.isArray(invitationResult.data) ? invitationResult.data : []);
      })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  const focusInvite = () => {
    emailRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    window.setTimeout(() => emailRef.current?.focus(), 250);
  };
  const invite = async (event) => {
    event.preventDefault(); setBusy(true); setError('');
    try {
      const { data } = await api.post('/api/shops/mine/staff/invitations', { email: email.trim() });
      setInviteLinks((current) => ({ ...current, [data.invitation.id]: data.inviteLink }));
      setToast({ type: 'success', message: `Invitation link created for ${data.invitation.email}. Copy and share it with the invitee; no email was sent.` });
      setEmail(''); setReload((value) => value + 1);
    } catch (reason) {
      const message = apiErrorMessage(reason); setError(message); setToast({ type: 'error', message });
    } finally { setBusy(false); }
  };
  const copyLink = async (invitation) => {
    let link = inviteLinks[invitation.id];
    if (!link) {
      setBusy(true);
      try {
        const { data } = await api.post(`/api/shops/mine/staff/invitations/${invitation.id}/resend`);
        link = data.inviteLink;
        setInviteLinks((current) => ({ ...current, [invitation.id]: link }));
        setReload((value) => value + 1);
      } catch (reason) {
        const message = apiErrorMessage(reason); setError(message); setToast({ type: 'error', message }); return;
      } finally { setBusy(false); }
    }
    try {
      await navigator.clipboard.writeText(link);
      setToast({ type: 'success', message: `Invitation link copied for ${invitation.email}.` });
    } catch {
      setToast({ type: 'error', message: 'Clipboard access is unavailable. Select and copy the invitation link shown below.' });
    }
  };
  const confirmAction = async () => {
    setBusy(true); setError('');
    const { type, row } = confirmTarget;
    const path = type === 'revoke'
      ? `/api/shops/mine/staff/invitations/${row.id}/revoke`
      : `/api/shops/mine/staff/${row.id}/${type}`;
    try {
      await api.post(path);
      const description = type === 'revoke' ? 'invitation revoked' : type === 'deactivate' ? 'staff account deactivated' : 'staff member removed from this shop';
      setToast({ type: 'success', message: `${row.email || row.name || 'Staff member'}: ${description}.` });
      setConfirmTarget(null); setReload((value) => value + 1);
    } catch (reason) {
      const message = apiErrorMessage(reason); setToast({ type: 'error', message }); throw new Error(message);
    } finally { setBusy(false); }
  };
  const confirmCopy = confirmTarget?.type === 'revoke'
    ? { title: 'Revoke invitation?', message: `Revoke the pending staff invitation for ${confirmTarget.row.email}? Its link will stop working.`, confirmLabel: 'Revoke', tone: 'danger' }
    : confirmTarget?.type === 'deactivate'
      ? { title: 'Deactivate staff account?', message: `Deactivate ${confirmTarget.row.name || confirmTarget.row.email}? They will lose access immediately.`, confirmLabel: 'Deactivate', tone: 'danger' }
      : confirmTarget ? { title: 'Remove staff member?', message: `Remove ${confirmTarget.row.name || confirmTarget.row.email} from this shop? Their staff role will be revoked.`, confirmLabel: 'Remove', tone: 'danger' } : null;
  const pendingInvitations = (invitations || []).filter((row) => row.status === 'PENDING');
  const historyInvitations = (invitations || []).filter((row) => row.status !== 'PENDING');
  const filteredInvitations = invitationTab === 'pending' ? pendingInvitations : historyInvitations;
  const visibleInvitations = showHistory ? filteredInvitations : filteredInvitations.slice(0, 10);
  const initial = (value) => String(value || '').trim().charAt(0).toUpperCase() || 'S';

  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <PageHeader eyebrow="Owner workspace" title="Staff" description="Invite verified accounts and manage staff assigned to your shop." action={<button type="button" onClick={focusInvite} className="owner-gradient inline-flex min-h-11 items-center gap-2 rounded-xl px-4 text-sm font-semibold text-white shadow-sm transition hover:brightness-110"><Mail size={16} />Invite staff</button>} />
    <ErrorBox message={error} onRetry={() => setReload((value) => value + 1)} />
    <div className="staff-board">
      <div className="staff-column">
      <Panel className="staff-order-invite" title="Invite staff">
        <form onSubmit={invite} className="space-y-3">
          <label className="block text-sm font-medium text-slate-700">Verified email address
            <input ref={emailRef} required type="email" autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} placeholder="staff@example.com" className="mt-1.5 min-h-11 w-full rounded-xl border border-slate-300 px-3.5 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" />
          </label>
          <p className="text-xs leading-5 text-slate-500">{'No email is sent. You’ll receive a one-time invitation link to copy and share. It expires after seven days.'}</p>
          <button disabled={busy} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-700 disabled:opacity-50">{busy ? <LoaderCircle size={16} className="animate-spin" /> : <Mail size={16} />}Create invitation</button>
        </form>
      </Panel>
      <Panel className="staff-order-staff" title="Shop staff" count={staff?.length ?? '…'} countBadge>
        {loading ? <Loading label={'Loading staff…'} /> : !staff?.length ? <Empty icon={Users} title="No staff members yet">When an invite is accepted, the account will be listed here with its online status.</Empty> : (
          <div className="max-h-[420px] space-y-2 overflow-y-auto pr-1">
            {staff.map((member) => {
              const online = Boolean(member.online);
              const stateTone = !member.active ? 'bg-rose-50 text-rose-700' : online ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500';
              const dotTone = !member.active ? 'bg-rose-400' : online ? 'bg-emerald-500' : 'bg-slate-400';
              return (
                <article key={member.id} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-line p-3 transition hover:border-brand-200 hover:bg-slate-50/60">
                  <div className="flex min-w-0 items-center gap-3">
                    <span aria-hidden="true" className="grid h-10 w-10 shrink-0 place-items-center rounded-full bg-gradient-to-br from-[#14B8C4] to-[#1593A6] text-sm font-bold uppercase text-white">{initial(member.name || member.email)}</span>
                    <div className="min-w-0">
                      <p className="truncate font-semibold text-ink">{member.name || 'Staff member'}</p>
                      <p className="truncate text-xs text-slate-500">{member.email}</p>
                      <p className="mt-0.5 text-xs text-slate-400">{online ? 'Online now' : `Last seen ${dateTime(member.lastSeen)}`}</p>
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-semibold ${stateTone}`}><span className={`h-1.5 w-1.5 rounded-full ${dotTone}`} aria-hidden="true" />{!member.active ? 'Deactivated' : online ? 'Online' : 'Offline'}</span>
                    {member.active && <button type="button" disabled={busy} onClick={() => setConfirmTarget({ type: 'deactivate', row: member })} className="interactive-base inline-flex min-h-8 items-center gap-1.5 rounded-full border border-rose-200 bg-white px-3 text-xs font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50">Deactivate</button>}
                    <button type="button" disabled={busy} onClick={() => setConfirmTarget({ type: 'remove', row: member })} className="interactive-base inline-flex min-h-8 items-center gap-1.5 rounded-full border border-line bg-white px-3 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50">Remove</button>
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </Panel>
      </div>
      <div className="staff-column">
        <Panel className="staff-order-invitations" title="Invitations" count={invitations?.length ?? '…'} countBadge>
          <div className="mb-4 flex flex-wrap items-center gap-2">
            {['pending', 'history'].map((value) => <button key={value} type="button" onClick={() => { setInvitationTab(value); setShowHistory(false); }} className={`filter-chip ${invitationTab === value ? 'is-active' : ''}`}>{value === 'pending' ? 'Pending' : 'History'}<span className="filter-chip-count">{value === 'pending' ? pendingInvitations.length : historyInvitations.length}</span></button>)}
          </div>
          {loading ? <Loading label={'Loading invitations…'} /> : !visibleInvitations.length ? <Empty icon={Mail} title={invitationTab === 'pending' ? 'No pending invitations' : 'No invitation history'}>Invitations stay grouped here so the staff workspace remains easy to scan.</Empty> : (
            <div className="max-h-[420px] space-y-2 overflow-y-auto pr-1">
              {visibleInvitations.map((invitation) => (
                <article key={invitation.id} className="rounded-xl border border-slate-100 p-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold text-ink" title={invitation.email}>{invitation.email}</p>
                      <p className="mt-0.5 text-xs text-slate-500">{invitation.status === 'PENDING' ? 'Expires' : 'Updated'} {dateTime(invitation.status === 'PENDING' ? invitation.expiresAt : invitation.updatedAt || invitation.createdAt)}</p>
                    </div>
                    <span className={`rounded-full px-2.5 py-1 text-[11px] font-semibold ${invitation.status === 'PENDING' ? 'bg-amber-50 text-amber-800' : invitation.status === 'ACCEPTED' ? 'bg-emerald-50 text-emerald-800' : 'bg-slate-100 text-slate-600'}`}>{invitation.status}</span>
                  </div>
                  {invitation.status === 'PENDING' && <div className="mt-2 flex flex-wrap gap-2">
                    <button type="button" disabled={busy} onClick={() => copyLink(invitation)} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"><Clipboard size={13} />Copy link</button>
                    <button type="button" disabled={busy} onClick={() => setConfirmTarget({ type: 'revoke', row: invitation })} className="min-h-8 rounded-lg border border-rose-200 px-2.5 text-xs font-semibold text-rose-700 hover:bg-rose-50">Revoke</button>
                  </div>}
                  {inviteLinks[invitation.id] && <p className="mt-2 break-all rounded-lg bg-slate-50 p-2 text-xs text-slate-600">{inviteLinks[invitation.id]}</p>}
                </article>
              ))}
            </div>
          )}
          {!showHistory && filteredInvitations.length > 10 && <button type="button" onClick={() => setShowHistory(true)} className="mt-3 text-sm font-semibold text-brand">Show more</button>}
        </Panel>
      </div>
    </div>
    {confirmTarget && confirmCopy && <ConfirmDialog title={confirmCopy.title} message={confirmCopy.message} confirmLabel={confirmCopy.confirmLabel} cancelLabel="Cancel" tone={confirmCopy.tone} loading={busy} onConfirm={confirmAction} onCancel={() => setConfirmTarget(null)} formatError={apiErrorMessage} />}
  </>;
}
export default OwnerStaffPage;
