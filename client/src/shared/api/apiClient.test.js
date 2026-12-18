import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { ApiRequestError, getBearerToken, requestJson, setBearerToken, setLabCredentials } from './apiClient.js';

function jsonResponse(body, status = 200, headers = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json', ...headers },
  });
}

describe('apiClient', () => {
  beforeEach(() => {
    setBearerToken('');
    setLabCredentials('', '');
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('attaches Bearer token on /api/secure and /api/demo/laboratory routes', async () => {
    setBearerToken('  jwt-token-123  ');
    expect(getBearerToken()).toBe('jwt-token-123');

    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async () => jsonResponse({ ok: true }));

    await requestJson('/api/secure/orders');
    expect(fetchSpy.mock.calls[0][1].headers.Authorization).toBe('Bearer jwt-token-123');

    await requestJson('/api/demo/laboratory/state');
    expect(fetchSpy.mock.calls[1][1].headers.Authorization).toBe('Bearer jwt-token-123');
  });

  it('fetches CSRF token before non-GET non-federated mutations and sends X-XSRF-TOKEN', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse({ token: 'csrf-masked-abc' }))
      .mockResolvedValueOnce(jsonResponse({ id: 42 }, 201));

    const created = await requestJson('/api/orders', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ customerId: 1 }),
    });

    expect(created).toEqual({ id: 42 });
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/csrf');
    expect(fetchSpy.mock.calls[1][0]).toBe('/api/orders');
    expect(fetchSpy.mock.calls[1][1].headers['X-XSRF-TOKEN']).toBe('csrf-masked-abc');
  });

  it('returns null on 204 No Content responses', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(jsonResponse({ token: 'csrf-1' }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));

    const result = await requestJson('/api/orders/7', { method: 'DELETE' });
    expect(result).toBeNull();
  });

  it('throws ApiRequestError with status, code, Spanish message and correlationId', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      jsonResponse(
        { code: 'ORDER_CONFLICT', message: 'La orden ya fue pagada.', requestId: 'req-99' },
        409
      )
    );

    await expect(requestJson('/api/orders/7')).rejects.toMatchObject({
      name: 'ApiRequestError',
      status: 409,
      code: 'ORDER_CONFLICT',
      message: 'La orden ya fue pagada.',
      correlationId: 'req-99',
    });

    const err = new ApiRequestError({ status: 500, code: 'ERR', message: 'Fallo', requestId: 'id-1' });
    expect(err.correlationId).toBe('id-1');
  });
});
