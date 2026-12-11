import { useId, useRef, useState } from 'react';
import { LoaderCircle } from 'lucide-react';
import DialogShell from '@shared/components/DialogShell.jsx';
import { executeConfirmDialogAction } from '@shared/components/ConfirmDialog.jsx';
import { buildDeleteOrderPayload, deleteOrderMessage } from '@shared/utils/orderActions.js';

export default function DeleteOrderDialog({ order, loading = false, onConfirm, onCancel, formatError, error = '' }) {
  const cancelRef = useRef(null);
  const [reason, setReason] = useState('');
  const [actionError, setActionError] = useState('');
  const errorId = useId();
  const reasonId = useId();

  const visibleError = actionError || error;
  const close = () => { if (!loading) onCancel?.(); };
  const confirm = async () => {
    if (loading) return;
    setActionError('');
    const result = await executeConfirmDialogAction(
      () => onConfirm(buildDeleteOrderPayload(reason)),
      formatError,
    );
    if (!result.ok) setActionError(result.errorMessage);
  };

  return <DialogShell
    title={`Delete ${order?.orderCode || 'this order'}?`}
    busy={loading}
    onRequestClose={close}
    initialFocusRef={cancelRef}
    footer={<div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
      <button ref={cancelRef} type="button" disabled={loading} data-autofocus="cancel" onClick={close} className="btn-secondary min-h-11 text-sm">Keep order</button>
      <button type="button" disabled={loading} onClick={confirm} className="interactive-base inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-rose-600 px-4 text-sm font-semibold text-white hover:bg-rose-700 active:scale-[0.97] disabled:cursor-not-allowed disabled:opacity-50">
        {loading && <LoaderCircle size={16} className="animate-spin" aria-hidden="true" />}{loading ? 'Deleting…' : 'Delete order'}
      </button>
    </div>}
  >
    <p className="whitespace-pre-line text-sm leading-6 text-slate-600">{deleteOrderMessage(order)}</p>
    <div className="mt-5">
      <label htmlFor={reasonId} className="block text-sm font-semibold text-ink">Reason <span className="font-normal text-slate-400">(optional)</span></label>
      <textarea
        id={reasonId}
        maxLength={300}
        rows={3}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
        placeholder="Why is this order being deleted?"
        className="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3.5 py-3 text-sm outline-none transition placeholder:text-slate-400 focus:border-brand focus:ring-4 focus:ring-brand-light/30"
      />
      <p className="mt-1 text-right text-xs text-slate-500">{reason.length}/300</p>
    </div>
    {visibleError && <p id={errorId} role="alert" aria-live="assertive" className="mt-4 rounded-xl border border-red-200 bg-red-50 p-3 text-sm leading-5 text-red-800">{visibleError}</p>}
  </DialogShell>;
}
