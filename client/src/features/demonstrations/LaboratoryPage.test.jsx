import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { AuthContext } from '../auth/useAuth.js';
import LaboratoryPage from './LaboratoryPage.jsx';

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function renderWithRole(role = 'admin') {
  return render(
    <AuthContext.Provider value={{ user: { name: 'Test User', role } }}>
      <LaboratoryPage />
    </AuthContext.Provider>
  );
}

describe('LaboratoryPage (integration)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('loads scenarios without asking for extra credentials and displays verified run evidence', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init = {}) => {
      const target = String(url);
      const method = (init.method ?? 'GET').toUpperCase();

      if (target === '/api/csrf') return jsonResponse({ token: 'csrf-lab' });
      if (target === '/api/demo/laboratory/scenarios') {
        return jsonResponse([{
          id: 'commit',
          concept: 'ACID',
          name: 'Commit completo',
          description: 'Persiste orden y pago en una transacción.',
        }]);
      }
      if (target === '/api/demo/laboratory/state') {
        return jsonResponse({
          simulator: { available: true, callCount: 2, failuresRemaining: 0 },
          circuitBreaker: { state: 'CLOSED', notPermittedCalls: 0 },
          database: { laboratoryOrders: 1, payments: 1 },
        });
      }
      if (target === '/api/demo/laboratory/runs/commit' && method === 'POST') {
        return jsonResponse({
          state: 'VERIFIED',
          name: 'Commit completo',
          message: 'Transacción confirmada en PostgreSQL.',
          concept: 'ACID',
          correlationId: 'lab-corr-1',
          httpStatus: 200,
          completedAt: '2026-12-18T18:10:00Z',
          parameters: { orderId: 301 },
          before: { orders: 10 },
          after: { orders: 11 },
          httpCalls: [],
          simulatorBefore: { callCount: 2 },
          simulatorAfter: { callCount: 3 },
          breakerBefore: { state: 'CLOSED' },
          breakerAfter: { state: 'CLOSED' },
        });
      }
      return jsonResponse({}, 404);
    });

    const user = userEvent.setup();
    renderWithRole('admin');

    expect(await screen.findByText('Commit completo')).toBeInTheDocument();
    expect(screen.getByText('CLOSED')).toBeInTheDocument();
    expect(screen.queryByLabelText('Contraseña')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Ejecutar escenario/i }));
    expect(await screen.findByText('VERIFIED')).toBeInTheDocument();
    expect(screen.getByText('Transacción confirmada en PostgreSQL.')).toBeInTheDocument();
  });

  it('shows 403 permission error when a viewer tries to execute a scenario', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init = {}) => {
      const target = String(url);
      if (target === '/api/csrf') return jsonResponse({ token: 'csrf-lab' });
      if (target === '/api/demo/laboratory/scenarios') {
        return jsonResponse([{ id: 'crud', concept: 'CRUD', name: 'Flujo CRUD', description: 'Prueba CRUD.' }]);
      }
      if (target === '/api/demo/laboratory/state') {
        return jsonResponse({
          simulator: { available: true, callCount: 0, failuresRemaining: 0 },
          circuitBreaker: { state: 'CLOSED', notPermittedCalls: 0 },
          database: { laboratoryOrders: 0, payments: 0 },
        });
      }
      if (target === '/api/demo/laboratory/runs/crud' && init.method === 'POST') {
        return jsonResponse({ code: 'INSUFFICIENT_PERMISSIONS', message: 'No tienes permisos para realizar esta operación.' }, 403);
      }
      return jsonResponse({}, 404);
    });

    const user = userEvent.setup();
    renderWithRole('viewer');

    await screen.findByText('Flujo CRUD');
    await user.click(screen.getByRole('button', { name: /Ejecutar escenario/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No tienes permisos para realizar esta operación.');
  });
});
