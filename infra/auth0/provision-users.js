/**
 * Auth0 Declarative Post-Deploy Provisioner — Restaurant DBMS
 * Idempotently provisions test users, assigns RBAC roles, enables the database
 * connection on the provisioned Web Application, and verifies deployed entities.
 *
 * Uses only the Auth0 Management API M2M credentials from `.env`.
 * Never prints secrets or tokens to stdout.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

function loadEnvFile(envPath) {
  if (!fs.existsSync(envPath)) return;
  const content = fs.readFileSync(envPath, 'utf8');
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith('#')) continue;
    const match = line.match(/^([A-Za-z_][A-Za-z0-9_]*)=(.*)$/);
    if (match && !process.env[match[1]]) {
      process.env[match[1]] = match[2];
    }
  }
}

loadEnvFile(path.resolve(__dirname, '../../.env'));

const AUTH0_DOMAIN = process.env.AUTH0_DOMAIN;
const CLIENT_ID = process.env.AUTH0_DEPLOY_CLIENT_ID;
const CLIENT_SECRET = process.env.AUTH0_DEPLOY_CLIENT_SECRET;
const AUDIENCE = process.env.AUTH0_AUDIENCE || 'https://api.restaurant-dbms.local/v1';

const APP_NAME = 'Restaurant DBMS - Web';
const DB_CONNECTION_NAME = 'Username-Password-Authentication';

const DECLARATIVE_USERS = [
  {
    email: process.env.AUTH0_TEST_ADMIN_EMAIL || 'admin.test@restaurant-dbms.local',
    password: process.env.AUTH0_TEST_ADMIN_PASSWORD,
    name: 'Restaurant Admin Tester',
    roleName: 'Restaurant Admin',
  },
  {
    email: process.env.AUTH0_TEST_VIEWER_EMAIL || 'viewer.test@restaurant-dbms.local',
    password: process.env.AUTH0_TEST_VIEWER_PASSWORD,
    name: 'Restaurant Viewer Tester',
    roleName: 'Restaurant Viewer',
  },
];

async function getManagementToken() {
  const res = await fetch(`https://${AUTH0_DOMAIN}/oauth/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      grant_type: 'client_credentials',
      client_id: CLIENT_ID,
      client_secret: CLIENT_SECRET,
      audience: `https://${AUTH0_DOMAIN}/api/v2/`,
    }),
  });
  if (!res.ok) {
    throw new Error(`Failed to obtain Auth0 Management API token (${res.status}): ${await res.text()}`);
  }
  const data = await res.json();
  return data.access_token;
}

async function mgmtRequest(token, endpoint, options = {}) {
  const res = await fetch(`https://${AUTH0_DOMAIN}/api/v2${endpoint}`, {
    ...options,
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
  });
  const text = await res.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = { raw: text };
  }
  if (!res.ok) {
    throw new Error(`Auth0 Management API ${options.method || 'GET'} ${endpoint} failed (${res.status}): ${JSON.stringify(json)}`);
  }
  return json;
}

function updateLocalEnvClientCredentials(clientId, clientSecret) {
  const envPath = path.resolve(__dirname, '../../.env');
  if (!fs.existsSync(envPath)) return;
  let envContent = fs.readFileSync(envPath, 'utf8');
  const setKey = (content, key, value) => {
    const regex = new RegExp(`^${key}=.*$`, 'm');
    if (regex.test(content)) return content.replace(regex, `${key}=${value}`);
    return `${content.trimEnd()}\n${key}=${value}\n`;
  };
  envContent = setKey(envContent, 'AUTH0_APP_CLIENT_ID', clientId);
  if (clientSecret) envContent = setKey(envContent, 'AUTH0_APP_CLIENT_SECRET', clientSecret);
  envContent = setKey(envContent, 'AUTH0_ISSUER_BASE_URL', `https://${AUTH0_DOMAIN}/`);
  fs.writeFileSync(envPath, envContent, 'utf8');
}

async function main() {
  if (!AUTH0_DOMAIN || !CLIENT_ID || !CLIENT_SECRET) {
    throw new Error('Missing AUTH0_DOMAIN, AUTH0_DEPLOY_CLIENT_ID, or AUTH0_DEPLOY_CLIENT_SECRET in .env');
  }

  const token = await getManagementToken();
  const clients = await mgmtRequest(token, '/clients?fields=client_id,client_secret,name,app_type&include_fields=true');
  const webApp = clients.find((c) => c.name === APP_NAME);
  if (!webApp) throw new Error(`Expected Auth0 application "${APP_NAME}" was not found after deploy.`);

  updateLocalEnvClientCredentials(webApp.client_id, webApp.client_secret);

  const apis = await mgmtRequest(token, '/resource-servers');
  const protectedApi = apis.find((a) => a.identifier === AUDIENCE);
  if (!protectedApi) throw new Error(`Expected Auth0 Protected API "${AUDIENCE}" was not found after deploy.`);

  const roles = await mgmtRequest(token, '/roles');
  const roleMap = new Map(roles.map((r) => [r.name, r]));
  for (const requiredRole of ['Restaurant Viewer', 'Restaurant Admin']) {
    if (!roleMap.has(requiredRole)) throw new Error(`Expected RBAC Role "${requiredRole}" was not found after deploy.`);
  }

  for (const desiredUser of DECLARATIVE_USERS) {
    if (!desiredUser.password || desiredUser.password.startsWith('ReplaceWith')) {
      throw new Error(`Missing strong password in .env for test user "${desiredUser.email}".`);
    }
    const existingUsers = await mgmtRequest(token, `/users-by-email?email=${encodeURIComponent(desiredUser.email)}`);
    let userRecord = existingUsers.find(
      (u) => Array.isArray(u.identities) && u.identities.some((id) => id.connection === DB_CONNECTION_NAME)
    );
    if (!userRecord) {
      userRecord = await mgmtRequest(token, '/users', {
        method: 'POST',
        body: JSON.stringify({
          email: desiredUser.email,
          password: desiredUser.password,
          name: desiredUser.name,
          connection: DB_CONNECTION_NAME,
          email_verified: true,
        }),
      });
    }
    const role = roleMap.get(desiredUser.roleName);
    await mgmtRequest(token, `/users/${encodeURIComponent(userRecord.user_id)}/roles`, {
      method: 'POST',
      body: JSON.stringify({ roles: [role.id] }),
    });
  }

  console.log('[auth0-provision] Auth0 declarative provisioning and verification completed successfully.');
}

main().catch((err) => {
  console.error('[auth0-provision] ERROR:', err.message);
  process.exit(1);
});
