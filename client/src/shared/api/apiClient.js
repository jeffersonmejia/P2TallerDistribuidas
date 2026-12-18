const apiBaseUrl = import.meta.env.VITE_API_BASE_URL ?? '';
let labAuthorization = '';
let bearerToken = '';

export function setLabCredentials(username, password) {
  labAuthorization = username && password
    ? `Basic ${encodeBasicCredentials(username, password)}`
    : '';
}

export function setBearerToken(token) {
  bearerToken = token ? token.trim() : '';
}

export function getBearerToken() {
  return bearerToken;
}

function encodeBasicCredentials(username, password) {
  const bytes = new TextEncoder().encode(`${username}:${password}`);
  const binary = Array.from(bytes, (byte) => String.fromCharCode(byte)).join('');
  return btoa(binary);
}

export class ApiRequestError extends Error {
  constructor({ status, code, message, requestId, correlationId }) {
    super(message);
    this.name = 'ApiRequestError';
    this.status = status;
    this.code = code;
    this.correlationId = requestId ?? correlationId;
  }
}

export async function requestJson(path, options = {}) {
  const method = (options.method ?? 'GET').toUpperCase();
  const headers = { Accept: 'application/json', 'X-Requested-With': 'fetch', ...options.headers };
  const isFederatedRoute = path.startsWith('/api/auth') || path.startsWith('/api/secure');

  if (path.startsWith('/api/demo/laboratory') && labAuthorization) {
    headers.Authorization = labAuthorization;
  } else if ((isFederatedRoute || path.startsWith('/api/demo/laboratory')) && bearerToken && !headers.Authorization) {
    headers.Authorization = `Bearer ${bearerToken}`;
  }

  if (!['GET', 'HEAD', 'OPTIONS'].includes(method) && !isFederatedRoute) {
    // Spring's default CSRF handler expects the masked token returned by the endpoint.
    const csrfResponse = await fetch(`${apiBaseUrl}/api/csrf`, {
      headers: { Accept: 'application/json' },
      credentials: 'same-origin',
    });
    const csrfPayload = await csrfResponse.json().catch(() => ({}));
    if (!csrfResponse.ok || !csrfPayload.token) {
      throw new ApiRequestError({
        status: csrfResponse.status,
        code: 'CSRF_TOKEN_UNAVAILABLE',
        message: 'No se pudo preparar la solicitud segura. Intenta nuevamente.',
      });
    }
    headers['X-XSRF-TOKEN'] = csrfPayload.token;
  }
  const response = await fetch(`${apiBaseUrl}${path}`, {
    ...options,
    credentials: 'same-origin',
    headers,
  });

  if (!response.ok) {
    const payload = await response.json().catch(() => ({}));
    throw new ApiRequestError({
      status: response.status,
      code: payload.code ?? 'REQUEST_FAILED',
      message: payload.message ?? 'No se pudo completar la solicitud.',
      requestId: payload.requestId ?? payload.correlationId ?? response.headers.get('X-Correlation-ID'),
    });
  }

  if (response.status === 204) return null;
  return response.json();
}
