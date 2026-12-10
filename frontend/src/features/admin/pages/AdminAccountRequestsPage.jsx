import { useEffect, useState } from 'react';
import { Clock3, RotateCcw, ShieldAlert, UserCheck, UserX } from 'lucide-react';
import { apiErrorMessage } from '@shared/services/api.js';
import {
  approveAccountRequest,
  listAccountRequests,
  listDeactivatedAccounts,
  reactivateAccount,
  rejectAccountRequest,
} from '@shared/services/accountRequests.js';
import { Card, EmptyState, PageHeader } from '@shared/components/BentoUI.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import { accountRequestMessage, requestTypeLabel } from '@shared/utils/accountRequest.js';

const dateTime = (value) => {
  if (!value) return 'Unknown time';
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime())
    ? 'Unknown time'
    : new Intl.DateTimeFormat('en-PH', { dateStyle: 'medium', timeStyle: 'short' }).format(parsed);
};

const roleLabel = (role) => (role || 'Account').replaceAll('_', ' ').replace(/\b\w/g, (letter) => letter.toUpperCase());

function RequestRow({ request, busy, onApprove, onReject }) {
  return (
    <li className="rounded-2xl border border-[#E6EDF6] bg-white p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold text-ink">{request.fullName || request.email || 'Account'}</p>
          <p className="break-all text-xs text-slate-500">{request.email} · {roleLabel(request.role)}</p>
        </div>
        <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-bold ${
          request.type === 'DELETE' ? 'bg-rose-50 text-rose-700' : 'bg-amber-50 text-amber-800'
        }`}>
          {request.type === 'DELETE' ? <UserX size={13} aria-hidden="true" /> : <ShieldAlert size={13} aria-hidden="true" />}
          {requestTypeLabel(request.type)}
        </span>
      </div>
      {request.reason && <p className="mt-3 rounded-xl bg-slate-50 p-3 text-sm leading-6 text-slate-700">“{request.reason}”</p>}
      <p className="mt-2 flex items-center gap-1.5 text-xs text-slate-500">
        <Clock3 size={13} aria-hidden="true" />Requested {dateTime(request.createdAt)}
      </p>
      <div className="mt-3 flex flex-wrap gap-2">
        <button
          type="button"
          onClick={onApprove}
          disabled={busy}
          className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl bg-[#0A1F3C] px-4 text-sm font-semibold text-white transition hover:bg-[#123A6B] disabled:opacity-50"
        >
          <UserCheck size={16} aria-hidden="true" />Approve
        </button>
        <button type="button" onClick={onReject} disabled={busy} className="btn-secondary min-h-10 px-4 text-sm">Reject</button>
      </div>
    </li>
  );
}

export default function AdminAccountRequestsPage() {
  const [pending, setPending] = useState(null);
  const [deactivated, setDeactivated] = useState(null);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [approving, setApproving] = useState(null);
  const [rejecting, setRejecting] = useState(null);
  const [rejectReason, setRejectReason] = useState('');
  const [busy, setBusy] = useState('');
  const [toast, setToast] = useState(null);

  useEffect(() => {
    let active = true;
    setError('');
    Promise.all([listAccountRequests(), listDeactivatedAccounts()])
      .then(([requests, accounts]) => {
        if (!active) return;
        setPending(requests);
        setDeactivated(accounts);
      })
      .catch((reason) => {
        if (active) setError(apiErrorMessage(reason, 'Account requests could not be loaded.'));
      });
    return () => { active = false; };
  }, [reload]);

  const refresh = () => setReload((value) => value + 1);

  const approve = async () => {
    const request = approving;
    setBusy(request.userId);
    try {
      await approveAccountRequest(request.userId);
      setApproving(null);
      setToast({
        type: 'success',
        message: request.type === 'DELETE'
          ? `${request.fullName || request.email} was deleted.`
          : `${request.fullName || request.email} was deactivated.`,
      });
      refresh();
    } finally {
      setBusy('');
    }
  };

  const reject = async () => {
    const request = rejecting;
    setBusy(request.userId);
    try {
      await rejectAccountRequest(request.userId, rejectReason.trim());
      setRejecting(null);
      setRejectReason('');
      setToast({ type: 'success', message: `Request from ${request.fullName || request.email} was rejected.` });
      refresh();
    } finally {
      setBusy('');
    }
  };

  const reactivate = async (account) => {
    setBusy(account.userId);
    try {
      await reactivateAccount(account.userId);
      setToast({ type: 'success', message: `${account.fullName || account.email} can sign in again.` });
      refresh();
    } catch (reason) {
      setToast({ type: 'error', message: apiErrorMessage(reason, 'The account could not be reactivated.') });
    } finally {
      setBusy('');
    }
  };

  const loading = pending == null || deactivated == null;

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
      <PageHeader
        eyebrow="Platform administration"
        title="Account requests"
        description="Review deactivation and deletion requests, and re-enable accounts you previously deactivated."
      />

      {error && <div role="alert" className="mb-4 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">{error}</div>}

      <div className="grid gap-4 xl:grid-cols-2">
        <Card title={`Pending requests (${pending?.length ?? 0})`}>
          {loading ? (
            <p role="status" className="py-6 text-sm text-slate-500">Loading requests…</p>
          ) : pending.length === 0 ? (
            <EmptyState icon={UserCheck} title="No pending requests">Account requests appear here for review.</EmptyState>
          ) : (
            <ul className="mt-4 space-y-3">
              {pending.map((request) => (
                <RequestRow
                  key={request.userId}
                  request={request}
                  busy={busy === request.userId}
                  onApprove={() => setApproving(request)}
                  onReject={() => { setRejectReason(''); setRejecting(request); }}
                />
              ))}
            </ul>
          )}
        </Card>

        <Card title={`Deactivated accounts (${deactivated?.length ?? 0})`}>
          {loading ? (
            <p role="status" className="py-6 text-sm text-slate-500">Loading accounts…</p>
          ) : deactivated.length === 0 ? (
            <EmptyState icon={ShieldAlert} title="No deactivated accounts">Approved deactivations are listed here so you can reactivate them.</EmptyState>
          ) : (
            <ul className="mt-4 space-y-3">
              {deactivated.map((account) => (
                <li key={account.userId} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-[#E6EDF6] bg-white p-4">
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-ink">{account.fullName || account.email || 'Account'}</p>
                    <p className="break-all text-xs text-slate-500">{account.email} · {roleLabel(account.role)}</p>
                    <p className="mt-1 text-xs text-slate-500">Deactivated {dateTime(account.deactivatedAt)}</p>
                  </div>
                  <button
                    type="button"
                    onClick={() => reactivate(account)}
                    disabled={busy === account.userId}
                    className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 text-sm font-semibold text-emerald-800 transition hover:bg-emerald-100 disabled:opacity-50"
                  >
                    <RotateCcw size={16} aria-hidden="true" />Reactivate
                  </button>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>

      {approving && (
        <ConfirmDialog
          title={approving.type === 'DELETE' ? 'Delete this account?' : 'Deactivate this account?'}
          message={`${approving.fullName || approving.email}\n\n${accountRequestMessage(approving.type)}`}
          confirmLabel={approving.type === 'DELETE' ? 'Delete account' : 'Deactivate account'}
          tone="danger"
          loading={busy === approving.userId}
          onConfirm={approve}
          onCancel={() => { if (busy !== approving.userId) setApproving(null); }}
        />
      )}

      {rejecting && (
        <ConfirmDialog
          title="Reject this request?"
          message={`${rejecting.fullName || rejecting.email} keeps their account as it is.`}
          confirmLabel="Reject request"
          reasonRequired
          reasonValue={rejectReason}
          onReasonChange={(event) => setRejectReason(event.target.value)}
          loading={busy === rejecting.userId}
          onConfirm={reject}
          onCancel={() => { if (busy !== rejecting.userId) setRejecting(null); }}
        />
      )}
    </>
  );
}
