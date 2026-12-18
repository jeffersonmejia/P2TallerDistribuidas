import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { AuthContext } from './useAuth.js';
import AuthPage from './AuthPage.jsx';

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('AuthPage (integration)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('issues local JWT, decodes claims, and inspects RBAC protected endpoint response', async () => {
    const loginWithLocalJwt = vi.fn(async (role) => ({
      accessToken: `token-${role}`,
      jti: 'jti-42',
      decoded: { header: { alg: 'HS256' }, payload: { role, sub: 'admin@local' } },
    }));

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const target = String(url);
      if (target === '/api/secure/orders') {
        return jsonResponse({ authenticatedAs: { role: 'admin' }, orders: [] }, 200);
      }
      if (target === '/api/auth/jwt/verify') {
        return jsonResponse({ valid: true, role: 'admin' }, 200);
      }
      return jsonResponse({}, 404);
    });

    const user = userEvent.setup();
    render(
      <MemoryRouter>
        <AuthContext.Provider value={{
          status: { authenticated: false, user: null },
          providers: { google: true, github: true, auth0: true },
          token: 'token-admin',
          applyToken: vi.fn(),
          refreshStatus: vi.fn(),
          loginWithLocalJwt,
          loginWithAuth0Token: vi.fn(),
          logout: vi.fn(),
        }}>
          <AuthPage />
        </AuthContext.Provider>
      </MemoryRouter>
    );

    await user.click(screen.getByRole('button', { name: /Tokens JWT/i }));
    await user.click(screen.getByRole('button', { name: 'Emitir JWT Admin' }));
    expect(loginWithLocalJwt).toHaveBeenCalledWith('admin');
    expect(await screen.findByText(/Token JWT emitido para rol "admin"/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Verificar firma/i }));
    expect(await screen.findByText(/Firma y vigencia verificadas correctamente/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Permisos API/i }));
    await user.click(screen.getByRole('button', { name: /Órdenes \(read:orders\)/i }));
    expect(await screen.findByText(/"endpoint": "GET \/api\/secure\/orders"/)).toBeInTheDocument();
  });
});
