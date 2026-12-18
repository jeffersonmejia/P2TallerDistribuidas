import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import AuditPage from './AuditPage.jsx';

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('AuditPage (integration)', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('renders audit events with mapped labels and correlation IDs', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      jsonResponse([
        {
          id: 1,
          occurredAt: '2026-12-18T18:00:00Z',
          action: 'ORDER_COMPLETED',
          result: 'COMMITTED',
          orderId: 77,
          amount: 25.0,
          actor: 'DEMO_OPERATOR',
          correlationId: 'corr-77-ok',
        },
        {
          id: 2,
          occurredAt: '2026-12-18T18:05:00Z',
          action: 'PAYMENT_ATTEMPT',
          result: 'REJECTED',
          orderId: 78,
          amount: 12.0,
          actor: 'DEMO_OPERATOR',
          correlationId: 'corr-78-rej',
        },
      ])
    );

    render(<AuditPage />);

    expect(await screen.findByText('Orden completada')).toBeInTheDocument();
    expect(screen.getByText('Confirmado en base de datos')).toBeInTheDocument();
    expect(screen.getByText('Rechazado')).toBeInTheDocument();
    expect(screen.getByText('corr-77-ok')).toBeInTheDocument();
    expect(screen.getByText('#77')).toBeInTheDocument();
  });

  it('displays safe error message when audit API fails', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      jsonResponse({ message: 'No se pudo consultar la auditoría.' }, 503)
    );

    render(<AuditPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo consultar la auditoría.');
  });
});
