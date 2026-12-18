import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AuthContext } from './useAuth.js';
import ProfilePage from './ProfilePage.jsx';

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('ProfilePage (integration)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('displays federated profile details, picture, permissions, and provider links', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      jsonResponse({
        authenticated: true,
        principal: {
          subject: 'google-sub-123',
          provider: 'GOOGLE',
          protocol: 'Google OIDC',
          name: 'Jefferson Mejía',
          email: 'jpmejia10@espe.edu.ec',
          emailVerified: true,
          picture: 'https://lh3.googleusercontent.com/avatar.png',
          role: 'ADMIN',
          permissions: ['read:orders', 'write:orders', 'read:audit'],
          issuer: 'https://accounts.google.com',
          audience: 'client-id',
          authenticatedAt: '2026-12-18T21:00:00Z',
          expiresAt: '2026-12-18T22:00:00Z',
        },
      })
    );

    render(
      <MemoryRouter>
        <AuthContext.Provider value={{
          user: { name: 'Jefferson Mejía', provider: 'google' },
          providers: { google: true, github: true, auth0: true },
          logout: vi.fn(),
        }}>
          <ProfilePage />
        </AuthContext.Provider>
      </MemoryRouter>
    );

    expect(await screen.findByRole('heading', { name: 'Jefferson Mejía' })).toBeInTheDocument();
    expect(screen.getByText('jpmejia10@espe.edu.ec')).toBeInTheDocument();
    expect(screen.getByText('Verificado')).toBeInTheDocument();
    expect(screen.getByText('google-sub-123')).toBeInTheDocument();
    expect(screen.getByText('read:audit')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Jefferson Mejía' })).toHaveAttribute(
      'src',
      'https://lh3.googleusercontent.com/avatar.png'
    );
    expect(screen.getByRole('link', { name: /GitHub OAuth 2\.0/i })).toHaveAttribute('href', '/api/auth/github');
    expect(screen.getByRole('link', { name: /Auth0 Universal Login/i })).toHaveAttribute('href', '/api/auth/auth0');
  });
});
