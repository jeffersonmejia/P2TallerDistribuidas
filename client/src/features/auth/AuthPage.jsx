import { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  KeyRound,
  LogIn,
  LogOut,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { requestJson } from '../../shared/api/apiClient.js';
import { useAuth } from './useAuth.js';
import styles from './AuthPage.module.css';

const PROTECTED_ENDPOINTS = [
  { id: 'profile', method: 'GET', path: '/api/secure/profile', label: 'Perfil federado (sesión o Bearer)' },
  { id: 'orders', method: 'GET', path: '/api/secure/orders', label: 'Órdenes protegidas (read:orders)' },
  { id: 'audit', method: 'GET', path: '/api/secure/audit-logs', label: 'Auditoría protegida (read:audit)' },
  { id: 'checkpoint', method: 'POST', path: '/api/secure/orders/checkpoint', label: 'Checkpoint admin (write:orders)' },
  { id: 'auth0-orders', method: 'GET', path: '/api/secure/auth0/orders', label: 'Auth0 RS256 JWKS: Órdenes' },
  { id: 'auth0-audit', method: 'GET', path: '/api/secure/auth0/audit-logs', label: 'Auth0 RS256 JWKS: Auditoría' },
];

export default function AuthPage() {
  const {
    status,
    providers,
    token,
    applyToken,
    refreshStatus,
    loginWithLocalJwt,
    loginWithAuth0Token,
    logout,
  } = useAuth();
  const navigate = useNavigate();

  const [decodedResult, setDecodedResult] = useState(null);
  const [apiResponse, setApiResponse] = useState(null);
  const [feedback, setFeedback] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const loginProvider = params.get('login');
    const authError = params.get('authError');
    if (loginProvider) {
      setFeedback(`Sesión federada iniciada correctamente con ${loginProvider}.`);
    } else if (authError) {
      setError(`Error en autenticación federada: ${authError}`);
    }
  }, []);

  const handleRefresh = async () => {
    setBusy(true);
    setError('');
    try {
      await refreshStatus();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleIssueLocalJwt = async (role) => {
    setBusy(true);
    setError('');
    setFeedback('');
    try {
      const data = await loginWithLocalJwt(role);
      setDecodedResult(data.decoded);
      setFeedback(`JWT local HS256 emitido para rol "${role}" (jti: ${data.jti}).`);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleAuth0RoleToken = async (role) => {
    setBusy(true);
    setError('');
    setFeedback('');
    try {
      const data = await loginWithAuth0Token(role);
      setDecodedResult(data.decodedAccessToken);
      setFeedback(`Token RS256 de Auth0 obtenido para rol "${role}".`);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleDecodeJwt = async () => {
    setBusy(true);
    setError('');
    try {
      const data = await requestJson('/api/auth/jwt/decode', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token }),
      });
      setDecodedResult(data.decoded);
      setFeedback(data.warning);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyJwt = async () => {
    setBusy(true);
    setError('');
    try {
      const data = await requestJson('/api/auth/jwt/verify', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token }),
      });
      setApiResponse({ endpoint: 'POST /api/auth/jwt/verify', status: 200, body: data });
      setFeedback('Firma criptográfica HS256 y claims verificados.');
    } catch (err) {
      setError(`${err.status ?? ''} ${err.code ?? ''}: ${err.message}`);
    } finally {
      setBusy(false);
    }
  };

  const handleLogout = async () => {
    setBusy(true);
    setError('');
    try {
      await logout();
      navigate('/login?loggedOut=true', { replace: true });
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleCallProtected = async (endpoint) => {
    setBusy(true);
    setError('');
    try {
      const data = await requestJson(endpoint.path, { method: endpoint.method });
      setApiResponse({ endpoint: `${endpoint.method} ${endpoint.path}`, status: 200, body: data });
    } catch (err) {
      setApiResponse({
        endpoint: `${endpoint.method} ${endpoint.path}`,
        status: err.status ?? 500,
        body: { code: err.code, message: err.message, requestId: err.correlationId },
      });
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className={styles.page} aria-labelledby="security-title">
      <header className={styles.header}>
        <div>
          <h1 id="security-title">Seguridad y Tokens</h1>
          <p>OAuth 2.0, OIDC, JWT local HS256, revocación y verificación RBAC en servidor.</p>
        </div>
        <button className={styles.secondaryButton} onClick={handleRefresh} disabled={busy}>
          <RefreshCw size={15} strokeWidth={1.7} /> Actualizar estado
        </button>
      </header>

      {feedback && (
        <div className={styles.successBanner} role="status">
          <CheckCircle2 size={17} strokeWidth={1.7} />
          <span>{feedback}</span>
        </div>
      )}
      {error && (
        <div className={styles.errorBanner} role="alert">
          <AlertCircle size={17} strokeWidth={1.7} />
          <span>{error}</span>
        </div>
      )}

      <div className={styles.grid}>
        <article className={styles.card}>
          <h2><LogIn size={17} strokeWidth={1.7} /> Proveedores Federados</h2>
          <p className={styles.muted}>
            Sesión OAuth: {status?.authenticated ? `${status.user?.name} (${status.user?.provider})` : 'Sesión por token local'}
          </p>
          <div className={styles.providerList}>
            <a
              className={`${styles.providerLink} ${!providers.google ? styles.disabledLink : ''}`}
              href={providers.google ? '/api/auth/google' : undefined}
              aria-disabled={!providers.google}
            >
              Google OIDC ({providers.google ? 'Configurado' : 'Pendiente .env'})
            </a>
            <a
              className={`${styles.providerLink} ${!providers.github ? styles.disabledLink : ''}`}
              href={providers.github ? '/api/auth/github' : undefined}
              aria-disabled={!providers.github}
            >
              GitHub OAuth 2.0 ({providers.github ? 'Configurado' : 'Pendiente .env'})
            </a>
            <a
              className={`${styles.providerLink} ${!providers.auth0 ? styles.disabledLink : ''}`}
              href={providers.auth0 ? '/api/auth/auth0' : undefined}
              aria-disabled={!providers.auth0}
            >
              Auth0 Universal Login ({providers.auth0 ? 'Configurado' : 'Pendiente .env'})
            </a>
          </div>
          <div className={styles.actions}>
            <button
              className={styles.secondaryButton}
              onClick={() => handleAuth0RoleToken('viewer')}
              disabled={busy || !providers.auth0}
            >
              Auth0 Token Viewer
            </button>
            <button
              className={styles.secondaryButton}
              onClick={() => handleAuth0RoleToken('admin')}
              disabled={busy || !providers.auth0}
            >
              Auth0 Token Admin
            </button>
            <button className={styles.dangerButton} onClick={handleLogout} disabled={busy}>
              <LogOut size={15} strokeWidth={1.7} /> Cerrar sesión y revocar
            </button>
          </div>
        </article>

        <article className={styles.card}>
          <h2><KeyRound size={17} strokeWidth={1.7} /> Consola JWT Local (HS256)</h2>
          <div className={styles.actions}>
            <button className={styles.primaryButton} onClick={() => handleIssueLocalJwt('viewer')} disabled={busy}>
              Emitir JWT Viewer
            </button>
            <button className={styles.primaryButton} onClick={() => handleIssueLocalJwt('admin')} disabled={busy}>
              Emitir JWT Admin
            </button>
            <button className={styles.secondaryButton} onClick={handleDecodeJwt} disabled={busy || !token.trim()}>
              Decodificar Base64URL
            </button>
            <button className={styles.secondaryButton} onClick={handleVerifyJwt} disabled={busy || !token.trim()}>
              <ShieldCheck size={15} strokeWidth={1.7} /> Verificar firma
            </button>
          </div>
          <label className={styles.label} htmlFor="bearer-token-input">Token Bearer activo</label>
          <textarea
            id="bearer-token-input"
            className={styles.textarea}
            rows={4}
            value={token}
            onChange={(event) => applyToken(event.target.value)}
            placeholder="Emite un JWT local, solicita uno de Auth0 o pega un token Bearer aquí..."
          />
        </article>
      </div>

      <article className={styles.card}>
        <h2><ShieldAlert size={17} strokeWidth={1.7} /> Matriz de Endpoints Protegidos (RBAC)</h2>
        <div className={styles.endpointGrid}>
          {PROTECTED_ENDPOINTS.map((endpoint) => (
            <button
              key={endpoint.id}
              className={styles.endpointButton}
              onClick={() => handleCallProtected(endpoint)}
              disabled={busy}
            >
              <span className={styles.method}>{endpoint.method}</span>
              <span>{endpoint.label}</span>
              <small>{endpoint.path}</small>
            </button>
          ))}
        </div>
      </article>

      <div className={styles.grid}>
        <article className={styles.card}>
          <h2>Estructura Decodificada (Header / Payload)</h2>
          <pre className={styles.codeBlock}>
            {decodedResult ? JSON.stringify(decodedResult, null, 2) : 'Aún no se ha decodificado ningún token.'}
          </pre>
        </article>
        <article className={styles.card}>
          <h2>Última Respuesta de API Protegida</h2>
          <pre className={styles.codeBlock}>
            {apiResponse ? JSON.stringify(apiResponse, null, 2) : 'Ejecuta un endpoint protegido para inspeccionar el código HTTP y payload.'}
          </pre>
        </article>
      </div>
    </section>
  );
}
