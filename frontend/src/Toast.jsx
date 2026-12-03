import { useEffect } from 'react';
import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react';

const tones = {
  success: { Icon: CheckCircle2, role: 'status', live: 'polite', border: 'border-emerald-200', text: 'text-emerald-900', icon: 'text-emerald-600' },
  error: { Icon: AlertCircle, role: 'alert', live: 'assertive', border: 'border-rose-200', text: 'text-rose-900', icon: 'text-rose-600' },
  info: { Icon: Info, role: 'status', live: 'polite', border: 'border-sky-200', text: 'text-sky-900', icon: 'text-sky-600' },
};

export default function Toast({ type = 'success', message, onDismiss, duration = 5000 }) {
  useEffect(() => {
    if (!message || !onDismiss || duration <= 0) return undefined;
    const timer = window.setTimeout(onDismiss, duration);
    return () => window.clearTimeout(timer);
  }, [message, onDismiss, duration]);

  if (!message) return null;
  const tone = tones[type] || tones.success;
  const { Icon } = tone;
  return <div
    className={`fixed right-4 top-4 z-toast flex w-[calc(100%-2rem)] max-w-md items-start gap-3 rounded-2xl border bg-white p-4 shadow-xl sm:right-6 sm:top-6 ${tone.border} ${tone.text}`}
    role={tone.role}
    aria-live={tone.live}
  >
    <Icon size={19} className={`mt-0.5 shrink-0 ${tone.icon}`} aria-hidden="true" />
    <p className="min-w-0 flex-1 text-sm leading-5">{message}</p>
    <button type="button" onClick={onDismiss} aria-label="Dismiss notification" className="btn-ghost btn-icon -mr-1 -mt-1 rounded-lg text-slate-500"><X size={16} /></button>
  </div>;
}
