import { useEffect, useId, useRef } from 'react';
import { createPortal } from 'react-dom';
import { X } from 'lucide-react';
import { handleDialogBackdropClick, handleDialogKeyDown } from '@shared/components/ConfirmDialog.jsx';

/**
 * Shared floating dialog for order actions: portals into document.body,
 * locks page scroll, traps focus, and restores focus on close.
 * Header and footer stay fixed; only the body scrolls.
 */
export default function DialogShell({
  title,
  busy = false,
  keysSuspended = false,
  onRequestClose,
  initialFocusRef = null,
  footer = null,
  bodyClassName = '',
  children,
}) {
  const dialogRef = useRef(null);
  const callbacksRef = useRef({ busy, keysSuspended, onRequestClose });
  callbacksRef.current = { busy, keysSuspended, onRequestClose };
  const titleId = useId();

  useEffect(() => {
    const previouslyFocused = typeof document !== 'undefined' ? document.activeElement : null;
    const body = typeof document !== 'undefined' ? document.body : null;
    const previousOverflow = body ? body.style.overflow : '';
    if (body) body.style.overflow = 'hidden';
    (initialFocusRef?.current || dialogRef.current)?.focus?.();
    const handleKeyDown = (event) => {
      if (callbacksRef.current.keysSuspended) return;
      handleDialogKeyDown(event, {
        loading: callbacksRef.current.busy,
        onCancel: callbacksRef.current.onRequestClose,
        dialogElement: dialogRef.current,
      });
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      if (body) body.style.overflow = previousOverflow;
      previouslyFocused?.focus?.();
    };
  }, [initialFocusRef]);

  const content = <div
    className="fixed inset-0 z-[70] flex items-end justify-center bg-slate-950/55 sm:items-center sm:p-6"
    onClick={(event) => {
      if (callbacksRef.current.keysSuspended) return;
      handleDialogBackdropClick(event, callbacksRef.current.busy, callbacksRef.current.onRequestClose);
    }}
  >
    <section
      ref={dialogRef}
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      tabIndex={-1}
      className="flex max-h-[92dvh] w-full flex-col overflow-hidden rounded-t-3xl border border-slate-100 bg-white text-ink shadow-2xl outline-none sm:max-h-[90vh] sm:max-w-[640px] sm:rounded-3xl"
    >
      <header className="flex shrink-0 items-center justify-between gap-3 border-b border-slate-100 px-5 py-3.5 sm:px-7 sm:py-4">
        <h2 id={titleId} className="truncate text-lg font-semibold tracking-tight text-ink sm:text-xl">{title}</h2>
        <button
          type="button"
          aria-label="Close dialog"
          disabled={busy}
          onClick={() => { if (!callbacksRef.current.keysSuspended) callbacksRef.current.onRequestClose?.(); }}
          className="grid h-9 w-9 shrink-0 place-items-center rounded-lg border border-slate-200 text-slate-600 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
        >
          <X size={18} aria-hidden="true" />
        </button>
      </header>
      <div className={`min-h-0 flex-1 overflow-y-auto px-5 py-4 sm:px-7 ${bodyClassName}`}>{children}</div>
      {footer && (
        <footer className="shrink-0 border-t border-slate-100 px-5 pt-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] sm:px-7 sm:py-4">
          {footer}
        </footer>
      )}
    </section>
  </div>;

  if (typeof document === 'undefined') return content;
  return createPortal(content, document.body);
}
