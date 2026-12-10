import { Link, useLocation } from 'react-router-dom';
import Brand from '@shared/layout/Brand.jsx';
import UserMenu from '@shared/layout/UserMenu.jsx';

function itemIsActive(item, location) {
  const onPath = location.pathname === item.path || (item.altPaths || []).includes(location.pathname);
  if (item.hash) return location.pathname === item.path && location.hash === item.hash;
  if (item.path === '/customer/orders') return location.pathname === item.path && !location.hash;
  if (item.end) return location.pathname === item.path;
  return onPath || location.pathname.startsWith(`${item.path}/`);
}

export function SidebarLink({ item, pendingInvitations = [], onNavigate }) {
  const location = useLocation();
  const Icon = item.icon;
  const active = itemIsActive(item, location);
  const badgeCount = item.invitationBadge ? pendingInvitations.length : 0;
  return (
    <Link
      to={item.to}
      onClick={onNavigate}
      title={item.label}
      aria-label={item.label}
      aria-current={active ? 'page' : undefined}
      className={`sidebar-link ${active ? 'is-active' : ''}`}
    >
      <Icon size={18} aria-hidden="true" className="sidebar-link-icon" />
      <span className="sidebar-link-label">{item.label}</span>
      {badgeCount > 0 && (
        <span aria-label={`${badgeCount} pending invitations`} className="sidebar-badge">
          {badgeCount > 9 ? '9+' : badgeCount}
        </span>
      )}
    </Link>
  );
}

export default function Sidebar({ menu, pendingInvitations, name, email, initials, photoUrl, roleLabel, onSignOut, variant }) {
  const toned = variant === 'staff' || variant === 'owner' || variant === 'admin';
  const caption = variant === 'admin' ? 'Platform' : 'Manage';
  return (
    <aside className="app-sidebar" data-variant={variant} aria-label="Sidebar">
      <div className="sidebar-brand"><Brand onDark={toned} variant={variant} /></div>
      <nav aria-label="Main navigation" className="sidebar-nav">
        <p className="sidebar-caption">{caption}</p>
        {menu.map((item) => (
          <SidebarLink key={item.label} item={item} pendingInvitations={pendingInvitations} />
        ))}
      </nav>
      <div className="sidebar-user">
        <UserMenu name={name} email={email} initials={initials} photoUrl={photoUrl} roleLabel={roleLabel} onSignOut={onSignOut} />
      </div>
    </aside>
  );
}
