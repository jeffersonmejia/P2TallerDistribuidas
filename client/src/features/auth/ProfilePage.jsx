import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  BadgeCheck,
  CalendarClock,
  ChevronRight,
  KeyRound,
  LogOut,
  Mail,
  RefreshCw,
  ShieldCheck,
  UserRound,
} from 'lucide-react';
import { requestJson } from '../../shared/api/apiClient.js';
import { useAuth } from './useAuth.js';
import styles from './ProfilePage.module.css';

const dateTime = new Intl.DateTimeFormat('es-EC', { dateStyle: 'medium', timeStyle: 'short' });

function formatDate(value) {
  if (!value) return '—';
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? String(value) : dateTime.format(parsed);
}

export default function ProfilePage() {
  const { user, providers, logout } = useAuth();
  const navigate = useNavigate();
  const [principal, setPrincipal] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadProfile = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await requestJson('/api/secure/profile');
      setPrincipal(data?.principal ?? null);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  const handleLogout = async () => {
    await logout();
    navigate('/login?loggedOut=true', { replace: true });
  };

  const active = principal ?? user ?? {};
  const displayName = active.name || active.email || 'Usuario autenticado';
  const initials = displayName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join('') || 'U';
  const permissions = Array.isArray(active.permissions) ? active.permissions : [];

  return (
    <section className={styles.page} aria-labelledby="profile-title">
      <header className={styles.header}>
        <div>
          <h1 id="profile-title">Mi Perfil</h1>
          <p>Información de tu cuenta y accesos vinculados.</p>
        </div>
        <button type="button" className={styles.refreshButton} onClick={loadProfile} disabled={loading}>
          <RefreshCw size={15} strokeWidth={1.7} className={loading ? styles.spin : ''} />
          <span>Actualizar</span>
        </button>
      </header>

      {error && (
        <div className={styles.errorBanner} role="alert">
          <AlertCircle size={17} strokeWidth={1.7} />
          <span>{error}</span>
        </div>
      )}

      <div className={styles.grid}>
        <article className={styles.heroCard}>
          <div className={styles.identityRow}>
            {active.picture ? (
              <img
                src={active.picture}
                alt={displayName}
                className={styles.avatarImg}
                referrerPolicy="no-referrer"
              />
            ) : (
              <div className={styles.avatarFallback} aria-hidden="true">{initials}</div>
            )}
            <div className={styles.identityMeta}>
              <div className={styles.badgeRow}>
                <span className={styles.providerChip}>
                  <ShieldCheck size={14} strokeWidth={1.8} />
                  {active.protocol || active.provider || 'Sesión activa'}
                </span>
                {active.role && (
                  <span className={styles.roleChip}>{String(active.role).toUpperCase()}</span>
                )}
              </div>
              <h2>{displayName}</h2>
              <p className={styles.emailRow}>
                <Mail size={15} strokeWidth={1.7} aria-hidden="true" />
                <span>{active.email || 'Correo no provisto por el proveedor'}</span>
                {active.emailVerified && (
                  <span className={styles.verifiedTag}>
                    <BadgeCheck size={14} strokeWidth={1.8} /> Verificado
                  </span>
                )}
              </p>
            </div>
          </div>

          <dl className={styles.claimsGrid}>
            <div>
              <dt><UserRound size={14} strokeWidth={1.7} /> Subject (sub)</dt>
              <dd>{active.subject || '—'}</dd>
            </div>
            <div>
              <dt><ShieldCheck size={14} strokeWidth={1.7} /> Proveedor</dt>
              <dd>{active.provider || '—'}</dd>
            </div>
            <div>
              <dt><KeyRound size={14} strokeWidth={1.7} /> Emisor (iss)</dt>
              <dd>{active.issuer || '—'}</dd>
            </div>
            <div>
              <dt><KeyRound size={14} strokeWidth={1.7} /> Audiencia (aud)</dt>
              <dd>{active.audience || '—'}</dd>
            </div>
            <div>
              <dt><CalendarClock size={14} strokeWidth={1.7} /> Autenticado</dt>
              <dd>{formatDate(active.authenticatedAt)}</dd>
            </div>
            <div>
              <dt><CalendarClock size={14} strokeWidth={1.7} /> Expira</dt>
              <dd>{formatDate(active.expiresAt)}</dd>
            </div>
          </dl>

          <div className={styles.permissionsBlock}>
            <span className={styles.sectionLabel}>Permisos asignados (RBAC)</span>
            <div className={styles.permissionList}>
              {permissions.length ? permissions.map((perm) => (
                <span key={perm} className={styles.permissionChip}>{perm}</span>
              )) : <span className={styles.muted}>Sin permisos adicionales</span>}
            </div>
          </div>
        </article>

        <article className={styles.providersCard}>
          <h3>Cuentas vinculadas</h3>
          <p className={styles.muted}>
            Cambia de proveedor para iniciar sesión con otra cuenta.
          </p>

          <div className={styles.providerStack}>
            <a
              className={`${styles.providerLink} ${!providers.google ? styles.disabled : ''}`}
              href={providers.google ? '/api/auth/google' : undefined}
              aria-disabled={!providers.google}
            >
              <div>
                <strong>Google OIDC</strong>
                <small>{providers.google ? 'OAuth 2.0 + OpenID Connect' : 'No configurado'}</small>
              </div>
              <ChevronRight size={17} strokeWidth={1.7} />
            </a>

            <a
              className={`${styles.providerLink} ${!providers.github ? styles.disabled : ''}`}
              href={providers.github ? '/api/auth/github' : undefined}
              aria-disabled={!providers.github}
            >
              <div>
                <strong>GitHub OAuth 2.0</strong>
                <small>{providers.github ? 'Access Token + GitHub User API' : 'No configurado'}</small>
              </div>
              <ChevronRight size={17} strokeWidth={1.7} />
            </a>

            <a
              className={`${styles.providerLink} ${!providers.auth0 ? styles.disabled : ''}`}
              href={providers.auth0 ? '/api/auth/auth0' : undefined}
              aria-disabled={!providers.auth0}
            >
              <div>
                <strong>Auth0 Universal Login</strong>
                <small>{providers.auth0 ? 'OIDC + RS256 JWKS API' : 'No configurado'}</small>
              </div>
              <ChevronRight size={17} strokeWidth={1.7} />
            </a>
          </div>

          <button type="button" className={styles.logoutButton} onClick={handleLogout}>
            <LogOut size={16} strokeWidth={1.7} />
            <span>Cerrar sesión actual</span>
          </button>
        </article>
      </div>
    </section>
  );
}
