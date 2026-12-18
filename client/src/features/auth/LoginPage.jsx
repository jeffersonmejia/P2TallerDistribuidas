import { useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  KeyRound,
  Lock,
  Sparkles,
} from 'lucide-react';
import { useAuth } from './useAuth.js';
import styles from './LoginPage.module.css';

function GoogleIcon() {
  return (
    <svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true">
      <path fill="#4285F4" d="M21.8 12.2c0-.7-.1-1.4-.2-2H12v3.8h5.5c-.2 1.2-.9 2.3-2 3v2.5h3.2c1.9-1.7 3.1-4.3 3.1-7.3z" />
      <path fill="#34A853" d="M12 22c2.7 0 5-.9 6.7-2.5l-3.2-2.5c-.9.6-2.1 1-3.5 1-2.7 0-5-1.8-5.8-4.3H2.9v2.6C4.6 19.7 8 22 12 22z" />
      <path fill="#FBBC05" d="M6.2 13.7c-.2-.6-.3-1.2-.3-1.7s.1-1.2.3-1.7V7.7H2.9C2.3 9 2 10.5 2 12s.3 3 .9 4.3l3.3-2.6z" />
      <path fill="#EA4335" d="M12 6c1.5 0 2.8.5 3.9 1.5l2.9-2.9C17 2.9 14.7 2 12 2 8 2 4.6 4.3 2.9 7.7l3.3 2.6C7 7.8 9.3 6 12 6z" />
    </svg>
  );
}

function GitHubIcon() {
  return (
    <svg viewBox="0 0 24 24" width="19" height="19" fill="currentColor" aria-hidden="true">
      <path d="M12 2C6.48 2 2 6.58 2 12.26c0 4.53 2.87 8.38 6.84 9.74.5.1.68-.22.68-.49 0-.24-.01-1.05-.01-1.9-2.78.62-3.37-1.21-3.37-1.21-.45-1.19-1.11-1.5-1.11-1.5-.91-.64.07-.63.07-.63 1 .07 1.53 1.06 1.53 1.06.9 1.57 2.35 1.12 2.92.85.09-.66.35-1.12.64-1.38-2.22-.26-4.56-1.14-4.56-5.08 0-1.12.39-2.04 1.03-2.76-.1-.26-.45-1.31.1-2.72 0 0 .84-.28 2.75 1.05A9.35 9.35 0 0 1 12 6.84c.85 0 1.71.12 2.51.35 1.91-1.33 2.75-1.05 2.75-1.05.55 1.41.2 2.46.1 2.72.64.72 1.03 1.64 1.03 2.76 0 3.95-2.34 4.82-4.57 5.07.36.32.68.94.68 1.9 0 1.37-.01 2.48-.01 2.82 0 .27.18.6.69.49A10.25 10.25 0 0 0 22 12.26C22 6.58 17.52 2 12 2z" />
    </svg>
  );
}

function Auth0Icon() {
  return (
    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" aria-hidden="true">
      <path
        d="M17.6 3.5H6.4L4.2 10.3c-1.1 3.4.2 7.1 3.2 9.1L12 22.5l4.6-3.1c3-2 4.3-5.7 3.2-9.1L17.6 3.5z"
        stroke="currentColor"
        strokeWidth="1.7"
        strokeLinejoin="round"
      />
      <path
        d="M12 8.2l1.1 3.3h3.4l-2.8 2 1.1 3.3-2.8-2-2.8 2 1.1-3.3-2.8-2h3.4L12 8.2z"
        fill="currentColor"
      />
    </svg>
  );
}

export default function LoginPage() {
  const { providers, justLoggedOut, loginWithLocalJwt } = useAuth();
  const [searchParams] = useSearchParams();
  const location = useLocation();
  const navigate = useNavigate();

  const [showLocalAccess, setShowLocalAccess] = useState(false);
  const [busyRole, setBusyRole] = useState('');
  const [error, setError] = useState(searchParams.get('authError') ?? '');

  const loggedOut = justLoggedOut || searchParams.get('loggedOut') === 'true';
  const redirectTarget = location.state?.from || '/orders';

  const handleLocalLogin = async (role) => {
    setBusyRole(role);
    setError('');
    try {
      await loginWithLocalJwt(role);
      navigate(redirectTarget, { replace: true });
    } catch (err) {
      setError(err.message || 'No se pudo iniciar sesión.');
    } finally {
      setBusyRole('');
    }
  };

  return (
    <div className={styles.stage}>
      <div className={styles.orbPrimary} aria-hidden="true" />
      <div className={styles.orbSecondary} aria-hidden="true" />

      <main className={styles.glassCard} aria-labelledby="login-title">
        <header className={styles.header}>
          <div className={styles.appIcon} aria-hidden="true">
            <Sparkles size={24} strokeWidth={1.6} />
          </div>
          <h1 id="login-title" className={styles.title}>Restaurant DBMS</h1>
          <p className={styles.subtitle}>
            Inicia sesión para gestionar órdenes, auditoría y laboratorio.
          </p>
        </header>

        {loggedOut && !error && (
          <div className={styles.notice} role="status">
            <CheckCircle2 size={17} strokeWidth={1.75} aria-hidden="true" />
            <span>Sesión cerrada correctamente.</span>
          </div>
        )}

        {location.state?.from && !loggedOut && !error && (
          <div className={styles.notice} role="status">
            <Lock size={16} strokeWidth={1.75} aria-hidden="true" />
            <span>Inicia sesión para acceder a esta sección.</span>
          </div>
        )}

        {error && (
          <div className={styles.errorBanner} role="alert">
            <AlertCircle size={17} strokeWidth={1.75} aria-hidden="true" />
            <span>{error}</span>
          </div>
        )}

        <div className={styles.providerStack}>
          <a
            className={`${styles.providerButton} ${styles.providerPrimary} ${!providers.google ? styles.disabled : ''}`}
            href={providers.google ? '/api/auth/google' : undefined}
            aria-disabled={!providers.google}
          >
            <span className={styles.providerBadge}><GoogleIcon /></span>
            <span className={styles.providerLabel}>Continuar con Google</span>
            <ChevronRight size={17} strokeWidth={1.7} className={styles.chevron} aria-hidden="true" />
          </a>

          <a
            className={`${styles.providerButton} ${!providers.github ? styles.disabled : ''}`}
            href={providers.github ? '/api/auth/github' : undefined}
            aria-disabled={!providers.github}
          >
            <span className={styles.providerBadge}><GitHubIcon /></span>
            <span className={styles.providerLabel}>Continuar con GitHub</span>
            <ChevronRight size={17} strokeWidth={1.7} className={styles.chevron} aria-hidden="true" />
          </a>

          <a
            className={`${styles.providerButton} ${!providers.auth0 ? styles.disabled : ''}`}
            href={providers.auth0 ? '/api/auth/auth0' : undefined}
            aria-disabled={!providers.auth0}
          >
            <span className={styles.providerBadge}><Auth0Icon /></span>
            <span className={styles.providerLabel}>Continuar con Auth0</span>
            <ChevronRight size={17} strokeWidth={1.7} className={styles.chevron} aria-hidden="true" />
          </a>
        </div>

        <div className={styles.divider} role="separator">
          <span>o acceso local</span>
        </div>

        <button
          type="button"
          className={styles.disclosureTrigger}
          onClick={() => setShowLocalAccess((prev) => !prev)}
          aria-expanded={showLocalAccess}
        >
          <span className={styles.disclosureLeft}>
            <KeyRound size={16} strokeWidth={1.7} aria-hidden="true" />
            <span>Ingresar con JWT local</span>
          </span>
          <ChevronDown
            size={16}
            strokeWidth={1.7}
            className={`${styles.chevronDown} ${showLocalAccess ? styles.rotated : ''}`}
            aria-hidden="true"
          />
        </button>

        {showLocalAccess && (
          <div className={styles.localPanel}>
            <button
              type="button"
              className={styles.rolePill}
              onClick={() => handleLocalLogin('viewer')}
              disabled={Boolean(busyRole)}
            >
              <span>{busyRole === 'viewer' ? 'Entrando…' : 'Operador (Viewer)'}</span>
            </button>
            <button
              type="button"
              className={`${styles.rolePill} ${styles.rolePillAccent}`}
              onClick={() => handleLocalLogin('admin')}
              disabled={Boolean(busyRole)}
            >
              <span>{busyRole === 'admin' ? 'Entrando…' : 'Administrador (Admin)'}</span>
            </button>
          </div>
        )}
      </main>
    </div>
  );
}
