import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import OrdersPage from './OrdersPage.jsx';

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('OrdersPage (integration)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('lists orders, opens order detail, and confirms simulated payment', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    let paid = false;
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init = {}) => {
      const target = String(url);
      const method = (init.method ?? 'GET').toUpperCase();

      if (target === '/api/csrf') return jsonResponse({ token: 'csrf-tok' });
      if (target.startsWith('/api/orders?')) {
        return jsonResponse({
          content: [{
            id: 101,
            customerName: 'Ana Torres',
            tableId: null,
            orderType: 'online',
            orderDate: '2026-12-18',
            status: paid ? 'completed' : 'pending',
            total: 18.5,
          }],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        });
      }
      if (target === '/api/orders/101' && method === 'GET') {
        return jsonResponse({
          id: 101,
          customerName: 'Ana Torres',
          tableId: null,
          orderType: 'online',
          orderDate: '2026-12-18',
          status: 'pending',
          total: 18.5,
          items: [{ detailId: 1, menuItemId: 1, name: 'Ceviche', quantity: 2, unitPrice: 9.25, lineTotal: 18.5 }],
        });
      }
      if (target === '/api/orders/101/payments' && method === 'POST') {
        paid = true;
        return jsonResponse({ paymentId: 500, status: 'CONFIRMED' });
      }
      if (target.startsWith('/api/customers')) return jsonResponse([]);
      if (target.startsWith('/api/catalog/menu-items')) return jsonResponse([]);
      return jsonResponse({ message: 'Not found' }, 404);
    });

    const user = userEvent.setup();
    render(<OrdersPage />);

    expect(await screen.findByText('Ana Torres')).toBeInTheDocument();
    expect(screen.getByText('Pendiente')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '#101' }));
    expect(await screen.findByText(/Ceviche/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Confirmar pago/i }));
    expect(await screen.findByText('Pago simulado confirmado para la orden #101.')).toBeInTheDocument();
    expect(await screen.findByText('Completada')).toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalledWith('/api/orders/101/payments', expect.objectContaining({ method: 'POST' }));
  });

  it('shows error banner when orders endpoint fails', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => jsonResponse(
      { code: 'DATABASE_UNAVAILABLE', message: 'Base de datos temporalmente no disponible.' },
      503
    ));

    render(<OrdersPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Base de datos temporalmente no disponible.');
  });
});
