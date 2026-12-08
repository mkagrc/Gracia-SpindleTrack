import { AlertCircle } from 'lucide-react';

export default function InlineAlert({ variant = 'error', children, message, action, className = '' }) {
  return (
    <div role="alert" className={`inline-alert inline-alert-${variant} ${className}`}>
      <AlertCircle size={17} aria-hidden="true" />
      <span className="inline-alert-copy">{children || message}</span>
      {action}
    </div>
  );
}
