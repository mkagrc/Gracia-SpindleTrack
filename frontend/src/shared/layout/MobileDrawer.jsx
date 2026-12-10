import { useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { LogOut, ShieldCheck, UserRound, X } from 'lucide-react';
import Brand from '@shared/layout/Brand.jsx';
import { SidebarLink } from '@shared/layout/Sidebar.jsx';

export default function MobileDrawer({ open, onClose, returnFocusRef, menu, pendingInvitations, name, email, initials, photoUrl, roleLabel, onSignOut }) {
  const closeRef = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const trigger = returnFocusRef?.current;
    closeRef.current?.focus();
    document.body.style.overflow = 'hidden';
    const onKeyDown = (event) => {
      if (event.key === 'Escape') onClose();
    };
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      document.body.style.overflow = '';
      trigger?.focus();
    };
  }, [open, onClose, returnFocusRef]);

  if (!open) return null;

  return (
    <div className="mobile-drawer fixed inset-0 z-40">
      <div className="absolute inset-0 bg-slate-950/45" onClick={onClose} aria-hidden="true" />
      <aside id="mobile-navigation" role="dialog" aria-modal="true" aria-label="Navigation menu" className="mobile-drawer-panel">
        <div className="flex min-h-[68px] items-center justify-between gap-3 border-b border-line px-4">
          <Brand compact />
          <button ref={closeRef} type="button" onClick={onClose} aria-label="Close navigation" className="grid h-11 w-11 shrink-0 place-items-center rounded-xl text-slate-500 hover:bg-slate-100">
            <X size={20} aria-hidden="true" />
          </button>
        </div>
        <nav aria-label="Mobile navigation" className="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto px-3 py-4">
          {menu.map((item) => (
            <SidebarLink key={item.label} item={item} pendingInvitations={pendingInvitations} onNavigate={onClose} />
          ))}
        </nav>
        <div className="border-t border-line p-3">
          <div className="flex items-center gap-3 px-2 py-2">
            <span className="sidebar-avatar" aria-hidden="true">
              {photoUrl ? <img src={photoUrl} alt="" loading="lazy" /> : initials}
            </span>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-ink">{name}</p>
              <p className="truncate text-xs text-slate-500">{roleLabel}</p>
              <p className="truncate text-xs text-slate-400">{email}</p>
            </div>
          </div>
          <div className="mt-2 flex flex-col gap-1">
            <Link to="/profile" onClick={onClose} className="mobile-drawer-link">
              <UserRound size={17} aria-hidden="true" /> View profile
            </Link>
            <Link to="/profile?changePassword=1" onClick={onClose} className="mobile-drawer-link">
              <ShieldCheck size={17} aria-hidden="true" /> Change password
            </Link>
            <p className="mx-2 my-2 rounded-xl bg-brand-50 p-3 text-xs leading-5 text-brand-900">
              <span className="flex items-center gap-1.5 font-semibold"><ShieldCheck size={14} /> Private by design</span>
              <span className="mt-1 block text-brand-800/80">Your access is limited to the role and shop assigned to your account.</span>
            </p>
            <button type="button" onClick={() => { onClose(); void onSignOut(); }} className="mobile-drawer-link text-rose-700 hover:bg-rose-50">
              <LogOut size={17} aria-hidden="true" /> Sign out
            </button>
          </div>
        </div>
      </aside>
    </div>
  );
}
