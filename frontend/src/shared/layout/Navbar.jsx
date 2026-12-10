import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Menu, X } from 'lucide-react';
import BrandLogo from '@shared/layout/BrandLogo.jsx';
import NotificationBell from '@shared/layout/NotificationBell.jsx';
import UserMenu from '@shared/layout/UserMenu.jsx';

function isActive(item, location) {
  if (item.path === '/customer/orders') {
    return location.pathname === '/customer' || location.pathname === '/customer/orders' || location.pathname.startsWith('/customer/orders/');
  }
  if (item.path === '/shops') return location.pathname === '/shops' || location.pathname.startsWith('/shops/');
  return location.pathname === item.path || location.pathname.startsWith(`${item.path}/`);
}

function pillInitials(name, email) {
  return String(name || email || 'Customer').replace(/\s+/g, '').slice(0, 2).toUpperCase();
}

export default function Navbar({ menu = [], user, pendingInvitations = [], onSignOut }) {
  const location = useLocation();
  const [mobileOpen, setMobileOpen] = useState(false);
  const hamburgerRef = useRef(null);
  const name = user?.name || 'Customer';
  const email = user?.email || '';

  useEffect(() => { setMobileOpen(false); }, [location.pathname, location.search, location.hash]);

  useEffect(() => {
    if (!mobileOpen) return undefined;
    const onKeyDown = (event) => {
      if (event.key === 'Escape') {
        setMobileOpen(false);
        hamburgerRef.current?.focus();
      }
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [mobileOpen]);

  return (
    <header className="customer-navbar">
      <div className="customer-navbar-inner">
        <BrandLogo size="md" showTagline />

        <nav className="customer-primary-nav" aria-label="Primary">
          {menu.map((item) => {
            const active = isActive(item, location);
            const badge = item.invitationBadge ? pendingInvitations.length : 0;
            return (
              <Link key={item.label} to={item.to} className={`customer-primary-link ${active ? 'is-active' : ''}`} aria-current={active ? 'page' : undefined}>
                {item.label}
                {badge > 0 && <span className="customer-nav-badge">{badge > 9 ? '9+' : badge}</span>}
              </Link>
            );
          })}
        </nav>

        <div className="customer-navbar-user">
          <NotificationBell />
          <UserMenu
            variant="topbar"
            name={name}
            email={email}
            initials={pillInitials(name, email)}
            photoUrl={user?.photoUrl || null}
            roleLabel={user?.roleLabel || 'Customer'}
            onSignOut={onSignOut}
            profilePath="/customer/profile"
            minimal
          />
          <button
            ref={hamburgerRef}
            type="button"
            className="customer-hamburger"
            aria-label={mobileOpen ? 'Close menu' : 'Open menu'}
            aria-expanded={mobileOpen}
            aria-controls="customer-mobile-menu"
            onClick={() => setMobileOpen((value) => !value)}
          >
            {mobileOpen ? <X size={20} /> : <Menu size={20} />}
          </button>
        </div>
      </div>

      {mobileOpen && (
        <nav id="customer-mobile-menu" className="customer-mobile-menu" aria-label="Primary mobile">
          {menu.map((item) => {
            const active = isActive(item, location);
            const badge = item.invitationBadge ? pendingInvitations.length : 0;
            return (
              <Link key={item.label} to={item.to} className={active ? 'is-active' : ''} aria-current={active ? 'page' : undefined}>
                {item.label}
                {badge > 0 && <span className="customer-nav-badge">{badge > 9 ? '9+' : badge}</span>}
              </Link>
            );
          })}
        </nav>
      )}
    </header>
  );
}
