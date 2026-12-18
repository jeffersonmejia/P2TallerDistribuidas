import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import App from '../../app/App.jsx';
import { setBearerToken } from '../../shared/api/apiClient.js';

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function createFetchStub({ authenticated = false, user = null } = {}) {
  let sessionAuthenticated = authenticated;
  let sessionUser = user;

  return vi.fn(async (input, init = {}) => {
    const url = typeof input === 'string' ? input : input.url;
    const method = (init.method ?? 'GET').toUpperCase();

    if (url.endsWith('/api/auth/status')) {
      return jsonResponse({
        authenticated: sessionAuthenticated,
        user: sessionUser,
        providers: { google: true, github: true, auth0: true, localJwt: true },
        revokedTokenCount: 0,
      });
    }

    if (url.endsWith('/api/auth/jwt/issue') && method === 'POST') {
      const { role } = JSON.parse(init.body ?? '{}');
      return jsonResponse({
        accessToken: `mock-jwt-${role}`,
        jti: `jti-${role}-1`,
        decoded: { header: { alg: 'HS256' }, payload: { role } },
      });
    }

    if (url.endsWith('/api/auth/logout') && method === 'POST') {
      sessionAuthenticated = false;
      sessionUser = null;
      return jsonResponse({ tokenRevoked: true, message: 'Sesión cerrada.' });
    }

    if (url.includes('/api/orders')) {
      return jsonResponse({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    }

    if (url.endsWith('/api/demo/laboratory/scenarios')) {
      return jsonResponse([]);
    }

    if (url.endsWith('/api/demo/laboratory/state')) {
      return jsonResponse({
        simulator: { available: true, callCount: 0, failuresRemaining: 0 },
        circuitBreaker: { state: 'CLOSED', notPermittedCalls: 0 },
        database: { laboratoryOrders: 0, payments: 0 },
      });
    }

    return jsonResponse({ message: `Unhandled mock route: ${method} ${url}` }, 404);
  });
}

describe('Login flow and route protection (integration)', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    setBearerToken('');
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('blocks protected routes when unauthenticated and redirects to login', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(createFetchStub({ authenticated: false }));

    render(
      <MemoryRouter initialEntries={['/orders']}>
        <App />
      </MemoryRouter>
    );

    expect(await screen.findByRole('heading', { name: 'Restaurant DBMS' })).toBeInTheDocument();
    expect(screen.getByText('Inicia sesión para acceder a esta sección.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Continuar con Google/i })).toHaveAttribute('href', '/api/auth/google');
    expect(screen.getByRole('link', { name: /Continuar con GitHub/i })).toHaveAttribute('href', '/api/auth/github');
    expect(screen.getByRole('link', { name: /Continuar con Auth0/i })).toHaveAttribute('href', '/api/auth/auth0');
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });

  it('displays OAuth callback errors cleanly on the login screen', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(createFetchStub({ authenticated: false }));

    render(
      <MemoryRouter initialEntries={['/security?authError=invalid_oauth_state']}>
        <App />
      </MemoryRouter>
    );

    expect(await screen.findByRole('alert')).toHaveTextContent('invalid_oauth_state');
  });

  it('authenticates with local JWT, unlocks orders and laboratory without a second login, and locks routes on logout', async () => {
    const fetchMock = createFetchStub({ authenticated: false });
    vi.spyOn(globalThis, 'fetch').mockImplementation(fetchMock);
    const user = userEvent.setup();

    render(
      <MemoryRouter initialEntries={['/']}>
        <App />
      </MemoryRouter>
    );

    await screen.findByRole('heading', { name: 'Restaurant DBMS' });

    await user.click(screen.getByRole('button', { name: /Ingresar con JWT local/i }));
    await user.click(screen.getByRole('button', { name: /Administrador \(Admin\)/i }));

    expect(await screen.findByRole('navigation')).toBeInTheDocument();
    expect(screen.getByText('Administrador Local')).toBeInTheDocument();

    // Navigate to Laboratory and confirm no duplicate credential form is rendered
    await user.click(screen.getByRole('link', { name: /Laboratorio/i }));
    expect(await screen.findByRole('heading', { name: 'Laboratorio' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Contraseña')).not.toBeInTheDocument();

    // Verify Bearer token is sent automatically to laboratory endpoints
    await waitFor(() => {
      const labCall = fetchMock.mock.calls.find(([url]) => String(url).includes('/api/demo/laboratory/state'));
      expect(labCall).toBeTruthy();
      expect(labCall[1].headers.Authorization).toBe('Bearer mock-jwt-admin');
    });

    // Logout locks routes again and returns to Login
    await user.click(screen.getByRole('button', { name: /Cerrar sesión/i }));
    expect(await screen.findByText('Sesión cerrada correctamente.')).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });

  it('redirects already authenticated federated OAuth users from /login directly into the app', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(createFetchStub({
      authenticated: true,
      user: { name: 'Jefferson Mejía', email: 'jefferson@example.com', provider: 'google', role: 'admin' },
    }));

    render(
      <MemoryRouter initialEntries={['/login']}>
        <App />
      </MemoryRouter>
    );

    expect(await screen.findByRole('heading', { name: 'Órdenes' })).toBeInTheDocument();
    expect(screen.getByText('Jefferson Mejía')).toBeInTheDocument();
  });
});
