import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bell, Check } from 'lucide-react';
import api from '@shared/services/api.js';
import { formatDateTime } from '@shared/utils/formatters.js';

export default function NotificationBell() {
  const [items, setItems] = useState([]);
  const [open, setOpen] = useState(false);
  const ref = useRef(null);
  const load = () => api.get('/api/me/notifications')
    .then(({ data }) => setItems(Array.isArray(data) ? data : []))
    .catch(() => { /* The bell stays quiet during transient failures. */ });

  useEffect(() => { void load(); }, []);
  useEffect(() => {
    const refresh = () => { void load(); };
    window.addEventListener('focus', refresh);
    const refreshVisible = () => {
      if (typeof document !== 'undefined' && document.visibilityState !== 'visible') return;
      void load();
    };
    const timer = window.setInterval(refreshVisible, 60_000);
    document.addEventListener('visibilitychange', refreshVisible);
    return () => {
      window.removeEventListener('focus', refresh);
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', refreshVisible);
    };
  }, []);
  useEffect(() => {
    const close = (event) => { if (ref.current && !ref.current.contains(event.target)) setOpen(false); };
    document.addEventListener('mousedown', close);
    return () => document.removeEventListener('mousedown', close);
  }, []);

  const unread = items.filter((item) => !item.read).length;
  const markRead = async (item) => {
    if (item.read) return;
    setItems((current) => current.map((row) => (row.id === item.id ? { ...row, read: true } : row)));
    try { await api.post(`/api/me/notifications/${encodeURIComponent(item.id)}/read`); } catch { void load(); }
  };
  const markAll = () => {
    items.filter((item) => !item.read).forEach((item) => { void markRead(item); });
  };

  return (
    <div ref={ref} className="relative">
      <button type="button" aria-label={`Notifications${unread ? ` (${unread} unread)` : ''}`} aria-expanded={open} onClick={() => setOpen((value) => !value)} className="relative grid h-10 w-10 place-items-center rounded-xl text-slate-600 transition hover:bg-slate-100">
        <Bell size={19} aria-hidden="true" />
        {unread > 0 && <span className="absolute right-1.5 top-1.5 grid h-4 min-w-4 place-items-center rounded-full bg-rose-600 px-1 text-[10px] font-bold leading-none text-white">{unread > 9 ? '9+' : unread}</span>}
      </button>
      {open && (
        <div className="absolute right-0 top-12 z-50 w-[min(20rem,calc(100vw-2rem))] overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xl" role="dialog" aria-label="Notifications">
          <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3">
            <p className="text-sm font-semibold text-ink">Notifications</p>
            {unread > 0 && <button type="button" onClick={markAll} className="inline-flex items-center gap-1 text-xs font-semibold text-cyan-700 hover:text-cyan-900"><Check size={13} aria-hidden="true" />Mark all read</button>}
          </div>
          {!items.length ? (
            <p className="px-4 py-6 text-center text-sm text-slate-500">No notifications yet.</p>
          ) : (
            <ul className="max-h-96 divide-y divide-slate-100 overflow-auto">
              {items.map((item) => (
                <li key={item.id} className={item.read ? 'bg-white' : 'bg-cyan-50/50'}>
                  <Link to={item.link || '/profile'} onClick={() => { void markRead(item); setOpen(false); }} className="block px-4 py-3 transition hover:bg-slate-50">
                    <div className="flex items-start justify-between gap-2">
                      <p className="text-sm font-semibold text-ink">{item.title}</p>
                      {!item.read && <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-cyan-500" aria-label="Unread" />}
                    </div>
                    <p className="mt-0.5 text-xs leading-5 text-slate-600">{item.body}</p>
                    <p className="mt-1 text-[11px] text-slate-400">{formatDateTime(item.createdAt)}</p>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
