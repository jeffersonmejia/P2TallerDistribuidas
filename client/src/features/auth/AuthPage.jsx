import { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  KeyRound,
  LogOut,
  RefreshCw,
  ShieldCheck,
  SlidersHorizontal,
  UserCheck,
} from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { requestJson } from '../../shared/api/apiClient.js';
import { useAuth } from './useAuth.js';
import styles from './AuthPage.module.css';

const TABS = [
  { id: 'accounts', label: 'Cuentas y sesión', Icon: UserCheck },
  { id: 'tokens', label: 'Tokens JWT', Icon: KeyRound },
  { id: 'access', label: 'Permisos API', Icon: SlidersHorizontal },
];

const PROVIDERS = [
  { id: 'google', label: 'Google' },
  { id: 'github', label: 'GitHub' },
  { id: 'auth0', label: 'Auth0' },
];

const PROTECTED_ENDPOINTS = [
  { id: 'profile', method: 'GET', path: '/api/secure/profile', label: 'Perfil de usuario' },
  { id: 'orders', method: 'GET', path: '/api/secure/orders', label: 'Órdenes (read:orders)' },
  { id: 'audit', method: 'GET', path: '/api/secure/audit-logs', label: 'Auditoría (read:audit)' },
  { id: 'checkpoint', method: 'POST', path: '/api/secure/orders/checkpoint', label: 'Checkpoint (write:orders)' },
  { id: 'auth0-orders', method: 'GET', path: '/api/secure/auth0/orders', label: 'Auth0 · Órdenes' },
  { id: 'auth0-audit', method: 'GET', path: '/api/secure/auth0/audit-logs', label: 'Auth0 · Auditoría' },
];

export default function AuthPage() {
  const {
    status,
    user,
    providers,
    token,
    applyToken,
    refreshStatus,
    loginWithLocalJwt,
    loginWithAuth0Token,
    logout,
  } = useAuth();
  const navigate = useNavigate();

  const [activeTab, setActiveTab] = useState('accounts');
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
      setFeedback(`Sesión iniciada con ${loginProvider}.`);
    } else if (authError) {
      setError(`Error de autenticación: ${authError}`);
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
      setFeedback(`Token JWT emitido para rol "${role}" (jti: ${data.jti}).`);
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
      setFeedback(`Token de Auth0 obtenido para rol "${role}".`);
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
      setFeedback('Firma y vigencia verificadas correctamente.');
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

  const activeProvider = String(status?.user?.provider ?? user?.provider ?? '').toLowerCase();

  const handleToggleProvider = async (providerId, isConnected) => {
    if (busy) return;
    if (isConnected) {
      await handleLogout();
      return;
    }
    window.location.assign(`/api/auth/${providerId}`);
  };

  const sessionSummary = status?.authenticated
    ? `${status.user?.name || user?.name} · ${status.user?.provider}`
    : user?.name
      ? `${user.name} · token activo`
      : 'Sesión activa';

  return (
    <section className={styles.page} aria-labelledby="security-title">
      <header className={styles.header}>
        <div>
          <h1 id="security-title">Seguridad</h1>
          <p>Administra tus inicios de sesión, tokens y permisos.</p>
        </div>
        <button className={styles.secondaryButton} onClick={handleRefresh} disabled={busy}>
          <RefreshCw size={15} strokeWidth={1.7} /> Actualizar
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

      <div className={styles.settingsShell}>
        <nav className={styles.subNav} aria-label="Secciones de seguridad">
          {TABS.map(({ id, label, Icon }) => (
            <button
              key={id}
              type="button"
              className={`${styles.subNavItem} ${activeTab === id ? styles.subNavActive : ''}`}
              onClick={() => setActiveTab(id)}
              aria-current={activeTab === id ? 'page' : undefined}
            >
              <Icon size={17} strokeWidth={1.7} aria-hidden="true" />
              <span>{label}</span>
            </button>
          ))}
        </nav>

        <div className={styles.panelArea}>
          {activeTab === 'accounts' && (
            <div className={styles.stack}>
              <article className={styles.card}>
                <div className={styles.cardHead}>
                  <h2>Sesión actual</h2>
                  <span className={styles.statusPill}>{sessionSummary}</span>
                </div>
                <div className={styles.listGroup}>
                  {PROVIDERS.map((provider) => {
                    const isConfigured = Boolean(providers[provider.id]);
                    const isConnected = activeProvider === provider.id;
                    return (
                      <div key={provider.id} className={`${styles.listRow} ${!isConfigured ? styles.disabledLink : ''}`}>
                        <div>
                          <strong>{provider.label}</strong>
                          <small className={isConnected ? styles.connectedNote : ''}>
                            {isConnected ? 'Conectado' : isConfigured ? 'Disponible' : 'No configurado'}
                          </small>
                        </div>
                        <button
                          type="button"
                          role="switch"
                          aria-checked={isConnected}
                          aria-label={`${provider.label}: ${isConnected ? 'Conectado' : 'Conectar'}`}
                          className={`${styles.toggle} ${isConnected ? styles.toggleOn : ''}`}
                          onClick={() => handleToggleProvider(provider.id, isConnected)}
                          disabled={busy || !isConfigured}
                        >
                          <span className={styles.toggleThumb} />
                        </button>
                      </div>
                    );
                  })}
                </div>
              </article>

              <article className={styles.card}>
                <h2>Sesión y revocación</h2>
                <div className={styles.actions}>
                  <button
                    className={styles.secondaryButton}
                    onClick={() => handleAuth0RoleToken('viewer')}
                    disabled={busy || !providers.auth0}
                  >
                    Auth0 Viewer
                  </button>
                  <button
                    className={styles.secondaryButton}
                    onClick={() => handleAuth0RoleToken('admin')}
                    disabled={busy || !providers.auth0}
                  >
                    Auth0 Admin
                  </button>
                  <button className={styles.dangerButton} onClick={handleLogout} disabled={busy}>
                    <LogOut size={15} strokeWidth={1.7} /> Cerrar sesión y revocar
                  </button>
                </div>
              </article>
            </div>
          )}

          {activeTab === 'tokens' && (
            <div className={styles.stack}>
              <article className={styles.card}>
                <h2>Gestión de JWT</h2>
                <div className={styles.actions}>
                  <button className={styles.primaryButton} onClick={() => handleIssueLocalJwt('viewer')} disabled={busy}>
                    Emitir JWT Viewer
                  </button>
                  <button className={styles.primaryButton} onClick={() => handleIssueLocalJwt('admin')} disabled={busy}>
                    Emitir JWT Admin
                  </button>
                  <button className={styles.secondaryButton} onClick={handleDecodeJwt} disabled={busy || !token.trim()}>
                    Decodificar
                  </button>
                  <button className={styles.secondaryButton} onClick={handleVerifyJwt} disabled={busy || !token.trim()}>
                    <ShieldCheck size={15} strokeWidth={1.7} /> Verificar firma
                  </button>
                </div>
                <label className={styles.label} htmlFor="bearer-token-input">Token activo</label>
                <textarea
                  id="bearer-token-input"
                  className={styles.textarea}
                  rows={4}
                  value={token}
                  onChange={(event) => applyToken(event.target.value)}
                  placeholder="Pega o emite un token Bearer..."
                />
              </article>

              {decodedResult && (
                <article className={styles.card}>
                  <h2>Contenido decodificado</h2>
                  <pre className={styles.codeBlock}>{JSON.stringify(decodedResult, null, 2)}</pre>
                </article>
              )}
            </div>
          )}

          {activeTab === 'access' && (
            <div className={styles.stack}>
              <article className={styles.card}>
                <h2>Verificación de permisos</h2>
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

              {apiResponse && (
                <article className={styles.card}>
                  <h2>Respuesta</h2>
                  <pre className={styles.codeBlock}>{JSON.stringify(apiResponse, null, 2)}</pre>
                </article>
              )}
            </div>
          )}
        </div>
      </div>
    </section>
  );
}
