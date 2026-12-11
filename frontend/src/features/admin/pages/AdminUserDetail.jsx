import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, BadgeCheck, Mail, MapPin, Phone, Store, UserX } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { Card } from '@shared/components/BentoUI.jsx';
import {
  dateLabel, ErrorBanner, humanRole, initialsOf, LoadingState, StatusPill,
} from '@shared/components/AppPrimitives.jsx';
import { ROLE_BADGE_CLASS } from '@features/admin/utils/adminUserRoles.js';

const NOT_SET = 'Not set';

function valueOrNotSet(value) {
  return value === null || value === undefined || value === '' ? NOT_SET : value;
}

function dateOrNotSet(value) {
  return value ? dateLabel(value) : NOT_SET;
}

function Field({ label, icon: Icon, children }) {
  return (
    <div>
      <dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">{label}</dt>
      <dd className="mt-1 flex items-start gap-2 text-sm text-slate-700">
        {Icon && <Icon size={15} className="mt-0.5 shrink-0 text-slate-400" aria-hidden="true" />}
        <span className="min-w-0 break-words">{children}</span>
      </dd>
    </div>
  );
}

export default function AdminUserDetail({ userId, onBack }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    api.get(`/api/admin/users/${encodeURIComponent(userId)}`)
      .then(({ data }) => { if (active) setUser(data || null); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason, 'User details could not be loaded.')); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [userId, reload]);

  const backButton = (
    <button type="button" onClick={onBack} className="admin-back-link mb-4">
      <ArrowLeft size={16} aria-hidden="true" />Back to users
    </button>
  );

  if (loading) {
    return <>{backButton}<LoadingState label="Loading user details…" /></>;
  }
  if (!user) {
    return <>
      {backButton}
      <ErrorBanner error={error || 'User details are unavailable.'} onRetry={() => setReload((value) => value + 1)} />
    </>;
  }

  return <>
    {backButton}
    <section className="bento-card mb-4">
      <div className="flex flex-wrap items-start gap-4">
        <span className="admin-initials is-lg" aria-hidden="true">{initialsOf(user.fullName)}</span>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="page-title">{valueOrNotSet(user.fullName)}</h1>
            <span className={`role-badge ${ROLE_BADGE_CLASS[user.role] || 'role-customer'}`}>{humanRole(user.role)}</span>
            <StatusPill status={user.active ? 'ACTIVE' : 'DEACTIVATED'} userFacing />
          </div>
          {user.deletionRequested && (
            <>
              <p className="mt-2 text-sm text-slate-500">This account has asked to be deleted.</p>
              <Link to="/admin/account-requests" className="badge badge-warning mt-3">
                <UserX size={13} aria-hidden="true" />Deletion requested
              </Link>
            </>
          )}
        </div>
      </div>
    </section>

    <div className="grid gap-4 xl:grid-cols-2">
      <Card>
        <h2 className="card-title">Account</h2>
        <dl className="mt-5 grid gap-5 sm:grid-cols-2">
          <Field label="Email" icon={Mail}>{valueOrNotSet(user.email)}</Field>
          <Field label="Phone number" icon={Phone}>{valueOrNotSet(user.mobileNumber)}</Field>
          <Field label="Email verified" icon={user.emailVerified ? BadgeCheck : undefined}>
            {user.emailVerified ? 'Verified' : 'Not verified'}
          </Field>
          <Field label="Created">{dateOrNotSet(user.createdAt)}</Field>
          <Field label="Last sign-in">{dateOrNotSet(user.lastSignInAt)}</Field>
        </dl>
      </Card>

      <div className="space-y-4">
        <Card>
          <h2 className="card-title">Address</h2>
          <p className="mt-4 flex items-start gap-2 text-sm text-slate-700">
            <MapPin size={15} className="mt-0.5 shrink-0 text-slate-400" aria-hidden="true" />
            <span className="min-w-0 break-words">{valueOrNotSet(user.address)}</span>
          </p>
          <p className="mt-3 rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-500">
            {user.hasMapPin ? 'A map pin is saved for this address.' : 'No map pin is saved.'}
          </p>
        </Card>

        {(user.role === 'OWNER' || user.role === 'STAFF') && (
          <Card>
            <h2 className="card-title">Shop</h2>
            <p className="mt-4 flex items-center gap-2 text-sm text-slate-700">
              <Store size={15} className="shrink-0 text-slate-400" aria-hidden="true" />
              <span className="min-w-0 break-words">{valueOrNotSet(user.shopName)}</span>
            </p>
          </Card>
        )}
      </div>
    </div>
  </>;
}
