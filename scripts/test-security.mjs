const baseUrl = (process.env.API_BASE_URL ?? 'http://localhost:3000').replace(/\/$/, '');

const results = [];

async function check(name, expectedStatus, expectedCode, fn) {
  try {
    const res = await fn();
    const raw = await res.text();
    let json = null;
    try { json = raw ? JSON.parse(raw) : null; } catch { /* non-JSON body */ }
    const statusOk = res.status === expectedStatus;
    const codeOk = !expectedCode || json?.code === expectedCode;
    const pass = statusOk && codeOk;
    results.push({ name, pass, status: res.status, expectedStatus, code: json?.code ?? '-', expectedCode: expectedCode ?? '-' });
    const icon = pass ? 'PASS' : 'FAIL';
    console.log(`[${icon}] ${name} -> HTTP ${res.status}${json?.code ? ` (${json.code})` : ''}`);
    if (!pass) {
      console.log(`       expected HTTP ${expectedStatus}${expectedCode ? ` (${expectedCode})` : ''}, body: ${raw.slice(0, 200)}`);
    }
    return { res, json, pass };
  } catch (err) {
    results.push({ name, pass: false, status: 'ERR', expectedStatus, code: err.message, expectedCode: expectedCode ?? '-' });
    console.log(`[FAIL] ${name} -> ${err.message}`);
    return { res: null, json: null, pass: false };
  }
}

async function run() {
  console.log(`\nRunning live API security suite against ${baseUrl}\n`);

  await check('1. Public auth status', 200, null, () => fetch(`${baseUrl}/api/auth/status`));

  await check('2. Protected orders without token -> 401', 401, 'AUTHENTICATION_REQUIRED', () =>
    fetch(`${baseUrl}/api/secure/orders`)
  );

  const { json: viewerData } = await check('3. Issue local JWT (viewer)', 200, null, () =>
    fetch(`${baseUrl}/api/auth/jwt/issue`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ role: 'viewer' }),
    })
  );
  const viewerToken = viewerData?.accessToken ?? '';

  await check('4. Viewer reads /api/secure/orders -> 200', 200, null, () =>
    fetch(`${baseUrl}/api/secure/orders`, { headers: { Authorization: `Bearer ${viewerToken}` } })
  );

  await check('5. Viewer blocked on /api/secure/audit-logs -> 403', 403, 'INSUFFICIENT_PERMISSIONS', () =>
    fetch(`${baseUrl}/api/secure/audit-logs`, { headers: { Authorization: `Bearer ${viewerToken}` } })
  );

  await check('6. Viewer blocked on /api/secure/orders/checkpoint -> 403', 403, 'INSUFFICIENT_PERMISSIONS', () =>
    fetch(`${baseUrl}/api/secure/orders/checkpoint`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${viewerToken}` },
    })
  );

  await check('7. Viewer reads /api/demo/laboratory/scenarios -> 200', 200, null, () =>
    fetch(`${baseUrl}/api/demo/laboratory/scenarios`, { headers: { Authorization: `Bearer ${viewerToken}` } })
  );

  const tampered = viewerToken.length > 4 ? `${viewerToken.slice(0, -2)}xx` : 'invalid.jwt.token';
  await check('8. Tampered JWT rejected -> 401', 401, 'TOKEN_INVALID', () =>
    fetch(`${baseUrl}/api/secure/orders`, { headers: { Authorization: `Bearer ${tampered}` } })
  );

  const { json: adminData } = await check('9. Issue local JWT (admin)', 200, null, () =>
    fetch(`${baseUrl}/api/auth/jwt/issue`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ role: 'admin' }),
    })
  );
  const adminToken = adminData?.accessToken ?? '';

  await check('10. Admin reads /api/secure/audit-logs -> 200', 200, null, () =>
    fetch(`${baseUrl}/api/secure/audit-logs`, { headers: { Authorization: `Bearer ${adminToken}` } })
  );

  await check('11. Admin executes /api/secure/orders/checkpoint -> 200', 200, null, () =>
    fetch(`${baseUrl}/api/secure/orders/checkpoint`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${adminToken}` },
    })
  );

  await check('12. Admin reads /api/demo/laboratory/state -> 200', 200, null, () =>
    fetch(`${baseUrl}/api/demo/laboratory/state`, { headers: { Authorization: `Bearer ${adminToken}` } })
  );

  await check('13. Logout revokes admin JWT -> 200', 200, null, () =>
    fetch(`${baseUrl}/api/auth/logout`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${adminToken}` },
    })
  );

  await check('14. Revoked JWT rejected on /api/secure/orders -> 401', 401, 'TOKEN_REVOKED', () =>
    fetch(`${baseUrl}/api/secure/orders`, { headers: { Authorization: `Bearer ${adminToken}` } })
  );

  await check('15. Revoked JWT rejected on /api/demo/laboratory/scenarios -> 401', 401, 'TOKEN_REVOKED', () =>
    fetch(`${baseUrl}/api/demo/laboratory/scenarios`, { headers: { Authorization: `Bearer ${adminToken}` } })
  );

  const passed = results.filter((r) => r.pass).length;
  const failed = results.length - passed;
  console.log(`\nSummary: ${passed}/${results.length} passed, ${failed} failed.\n`);
  process.exit(failed === 0 ? 0 : 1);
}

run();
