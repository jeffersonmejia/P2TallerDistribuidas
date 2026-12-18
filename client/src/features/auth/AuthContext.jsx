import { useCallback, useEffect, useMemo, useState } from 'react';
import { getBearerToken, requestJson, setBearerToken } from '../../shared/api/apiClient.js';
import { AuthContext } from './useAuth.js';
const TOKEN_STORAGE_KEY = 'restaurant_auth_bearer';
const LOCAL_USER_STORAGE_KEY = 'restaurant_auth_local_user';

function readStoredUser() {
  try {
    const raw = window.sessionStorage.getItem(LOCAL_USER_STORAGE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }) {
  const [status, setStatus] = useState(null);
  const [loading, setLoading] = useState(true);
  const [justLoggedOut, setJustLoggedOut] = useState(false);
  const [localUser, setLocalUser] = useState(() => readStoredUser());
  const [token, setTokenState] = useState(() => {
    try {
      const saved = window.sessionStorage.getItem(TOKEN_STORAGE_KEY) ?? '';
      if (saved) setBearerToken(saved);
      return saved;
    } catch {
      return getBearerToken();
    }
  });

  const applyToken = useCallback((nextToken, nextUser = undefined) => {
    const clean = nextToken ? nextToken.trim() : '';
    setTokenState(clean);
    setBearerToken(clean);
    try {
      if (clean) {
        window.sessionStorage.setItem(TOKEN_STORAGE_KEY, clean);
      } else {
        window.sessionStorage.removeItem(TOKEN_STORAGE_KEY);
      }
      if (nextUser !== undefined) {
        setLocalUser(nextUser);
        if (nextUser) {
          window.sessionStorage.setItem(LOCAL_USER_STORAGE_KEY, JSON.stringify(nextUser));
        } else {
          window.sessionStorage.removeItem(LOCAL_USER_STORAGE_KEY);
        }
      }
    } catch {
      if (nextUser !== undefined) setLocalUser(nextUser);
    }
  }, []);

  const refreshStatus = useCallback(async () => {
    try {
      const data = await requestJson('/api/auth/status');
      setStatus(data);
      return data;
    } catch {
      setStatus((prev) => prev ?? { authenticated: false, user: null, providers: {} });
      return null;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshStatus();
  }, [refreshStatus]);

  const loginWithLocalJwt = useCallback(async (role) => {
    const data = await requestJson('/api/auth/jwt/issue', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ role }),
    });
    const sessionUser = {
      name: role === 'admin' ? 'Administrador Local' : 'Operador Local',
      email: `${role}@restaurant.local`,
      provider: 'jwt-local',
      role,
    };
    applyToken(data.accessToken, sessionUser);
    setJustLoggedOut(false);
    await refreshStatus();
    return data;
  }, [applyToken, refreshStatus]);

  const loginWithAuth0Token = useCallback(async (role) => {
    const data = await requestJson('/api/auth/auth0/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ role }),
    });
    const sessionUser = {
      name: role === 'admin' ? 'Auth0 Admin' : 'Auth0 Viewer',
      email: `${role}@auth0.local`,
      provider: 'auth0',
      role,
    };
    applyToken(data.accessToken, sessionUser);
    setJustLoggedOut(false);
    await refreshStatus();
    return data;
  }, [applyToken, refreshStatus]);

  const logout = useCallback(async () => {
    let response = null;
    try {
      response = await requestJson('/api/auth/logout', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: token || undefined }),
      });
    } finally {
      setJustLoggedOut(true);
      applyToken('', null);
      await refreshStatus();
    }
    return response;
  }, [applyToken, refreshStatus, token]);

  const authenticated = Boolean(status?.authenticated || (token && localUser));
  const activeUser = status?.authenticated ? status.user : localUser;
  const providers = useMemo(() => status?.providers ?? {}, [status]);

  const value = useMemo(() => ({
    status,
    loading,
    authenticated,
    justLoggedOut,
    user: activeUser,
    providers,
    token,
    applyToken,
    refreshStatus,
    loginWithLocalJwt,
    loginWithAuth0Token,
    logout,
  }), [
    status,
    loading,
    authenticated,
    justLoggedOut,
    activeUser,
    providers,
    token,
    applyToken,
    refreshStatus,
    loginWithLocalJwt,
    loginWithAuth0Token,
    logout,
  ]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
