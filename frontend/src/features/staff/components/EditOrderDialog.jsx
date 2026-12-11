import { useState } from 'react';
import { createPortal } from 'react-dom';
import { LoaderCircle } from 'lucide-react';
import DialogShell from '@shared/components/DialogShell.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import EditOrderForm from '@features/staff/components/EditOrderForm.jsx';

const FORM_ID = 'edit-order-form';

export default function EditOrderDialog({ order, invoice, onSaved, onClose }) {
  const [formState, setFormState] = useState({ busy: false, canSubmit: false, dirty: false, error: '' });
  const [confirmDiscard, setConfirmDiscard] = useState(false);
  const requestClose = () => {
    if (formState.busy) return;
    if (formState.dirty) {
      setConfirmDiscard(true);
      return;
    }
    onClose?.();
  };
  const discard = () => {
    setConfirmDiscard(false);
    onClose?.();
  };

  return <>
    <DialogShell
      title={`Edit order ${order?.orderCode || ''}`.trim()}
      busy={formState.busy}
      keysSuspended={confirmDiscard}
      onRequestClose={requestClose}
      footer={<>
        {formState.error && (
          <p role="alert" aria-live="assertive" className="mb-3 rounded-xl border border-red-200 bg-red-50 p-3 text-sm leading-5 text-red-800">{formState.error}</p>
        )}
        <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          <button type="button" disabled={formState.busy} onClick={requestClose} className="btn-secondary min-h-11 text-sm">Cancel</button>
          <button
            type="submit"
            form={FORM_ID}
            disabled={formState.busy || !formState.canSubmit}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white disabled:cursor-not-allowed disabled:opacity-50"
          >
            {formState.busy && <LoaderCircle size={16} className="animate-spin" aria-hidden="true" />}
            {formState.busy ? 'Saving…' : 'Save changes'}
          </button>
        </div>
      </>}
    >
      <EditOrderForm formId={FORM_ID} order={order} invoice={invoice} onSaved={onSaved} onStateChange={setFormState} />
    </DialogShell>
    {confirmDiscard && typeof document !== 'undefined' && createPortal(
      <div className="fixed inset-0 z-[80]">
        <ConfirmDialog
          title="Discard changes?"
          message="Your unsaved order changes will be lost if you close this form."
          confirmLabel="Discard"
          cancelLabel="Keep editing"
          tone="danger"
          initialFocus="cancel"
          onConfirm={discard}
          onCancel={() => setConfirmDiscard(false)}
        />
      </div>,
      document.body,
    )}
  </>;
}
