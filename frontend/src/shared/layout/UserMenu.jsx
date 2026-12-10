import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ChevronDown, ChevronUp, LogOut, ShieldCheck, UserRound } from 'lucide-react';

export default function UserMenu({ name, email, initials, photoUrl, roleLabel, onSignOut, variant = 'sidebar', profilePath = '/profile', minimal = false }) {
  const topbar = variant === 'topbar';
  const location = useLocation();
  const [open, setOpen] = useState(false);
  const wrapRef = useRef(null);
  const buttonRef = useRef(null);
  const menuRef = useRef(null);

  const close = (focusButton = true) => {
    setOpen(false);
    if (focusButton) window.setTimeout(() => buttonRef.current?.focus(), 0);
  };

  useEffect(() => {
    if (!open) return undefined;
    const onPointerDown = (event) => {
      if (!wrapRef.current?.contains(event.target)) close();
    };
    const onKeyDown = (event) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        close();
      }
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    menuRef.current?.querySelector('[role="menuitem"]')?.focus();
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  useEffect(() => { setOpen(false); }, [location.pathname, location.search, location.hash]);

  return (
    <div ref={wrapRef} className={topbar ? 'topbar-user-wrap' : 'sidebar-user-wrap'}>
      <button
        ref={buttonRef}
        type="button"
        aria-label="Account menu"
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => setOpen((value) => !value)}
        onKeyDown={(event) => { if (event.key === 'ArrowDown') { event.preventDefault(); setOpen(true); } }}
        className={topbar ? 'topbar-user-button' : 'sidebar-user-button'}
      >
        <span className={topbar ? 'topbar-avatar' : 'sidebar-avatar'} aria-hidden="true">
          {photoUrl ? <img src={photoUrl} alt="" loading="lazy" /> : initials}
        </span>
        <span className="sidebar-user-meta">
          <span className="block truncate text-sm font-semibold text-ink">{name}</span>
          <span className="block truncate text-[11px] font-medium text-slate-500">{roleLabel}</span>
        </span>
        {topbar
          ? <ChevronDown size={15} aria-hidden="true" className={`sidebar-user-chevron text-slate-400 transition-transform ${open ? 'rotate-180' : ''}`} />
          : <ChevronUp size={15} aria-hidden="true" className={`sidebar-user-chevron text-slate-400 transition-transform ${open ? 'rotate-180' : ''}`} />}
      </button>
      {open && (
        <div ref={menuRef} role="menu" aria-label="Account menu" className="user-menu-popover dropdown-in">
          <div className="border-b border-line px-4 py-3">
            <p className="truncate text-sm font-semibold text-ink">{name}</p>
            <p className="mt-0.5 truncate text-xs text-slate-500">{email}</p>
          </div>
          <div className="p-2">
            <Link role="menuitem" to={profilePath} onClick={() => close(false)} className="flex min-h-10 items-center gap-2 rounded-xl px-3 text-sm font-medium text-slate-700 hover:bg-slate-50">
              <UserRound size={16} aria-hidden="true" /> {minimal ? 'Profile' : 'View profile'}
            </Link>
            {!minimal && (
              <>
                <Link role="menuitem" to={`${profilePath}?changePassword=1`} onClick={() => close(false)} className="flex min-h-10 items-center gap-2 rounded-xl px-3 text-sm font-medium text-slate-700 hover:bg-slate-50">
                  <ShieldCheck size={16} aria-hidden="true" /> Change password
                </Link>
                <div className="mx-2 my-2 rounded-xl bg-brand-50 p-3 text-xs leading-5 text-brand-900">
                  <span className="flex items-center gap-1.5 font-semibold"><ShieldCheck size={14} /> Private by design</span>
                  <p className="mt-1 text-brand-800/80">Your access is limited to the role and shop assigned to your account.</p>
                </div>
              </>
            )}
            <button
              type="button"
              role="menuitem"
              onClick={async () => { setOpen(false); await onSignOut(); }}
              className="flex min-h-10 w-full items-center gap-2 rounded-xl px-3 text-left text-sm font-semibold text-rose-700 hover:bg-rose-50"
            >
              <LogOut size={16} aria-hidden="true" /> {minimal ? 'Logout' : 'Sign out'}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
