import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { runInNewContext } from 'node:vm';

const source = readFileSync(new URL('./Code.gs', import.meta.url), 'utf8');

function createScriptHarness() {
  const rows = [];
  const properties = { SYNC_TOKEN: 'test-secret', SPREADSHEET_ID: 'test-sheet-id' };
  const sheet = {
    getLastRow: () => rows.length,
    getRange(row, column, rowCount = 1, columnCount = 1) {
      return {
        setValues(values) {
          values.forEach((valuesRow, offset) => {
            rows[row - 1 + offset] = [...(rows[row - 1 + offset] ?? [])];
            valuesRow.forEach((value, index) => { rows[row - 1 + offset][column - 1 + index] = value; });
          });
        },
        createTextFinder(value) {
          let exact = false;
          return {
            matchEntireCell(enabled) { exact = enabled; return this; },
            findNext() {
              const index = rows.slice(row - 1, row - 1 + rowCount)
                .findIndex((valuesRow) => exact ? String(valuesRow[column - 1]) === value : String(valuesRow[column - 1]).includes(value));
              return index < 0 ? null : { getRow: () => row + index };
            },
          };
        },
      };
    },
  };
  const context = {
    PropertiesService: { getScriptProperties: () => ({ getProperty: (name) => properties[name] ?? '' }) },
    SpreadsheetApp: {
      openById: (id) => {
        assert.equal(id, properties.SPREADSHEET_ID);
        return { getSheetByName: (name) => name === 'CompletedOrders' ? sheet : null, insertSheet: () => sheet };
      },
    },
    LockService: { getScriptLock: () => ({ waitLock() { }, releaseLock() { } }) },
    ContentService: {
      MimeType: { JSON: 'application/json' },
      createTextOutput(content) { return { content, setMimeType() { return this; } }; },
    },
    console: { error() { } },
  };
  runInNewContext(source, context);
  return { context, rows };
}

function post(context, payload) {
  return JSON.parse(context.doPost({ postData: { contents: JSON.stringify(payload) } }).content);
}

const event = {
  token: 'test-secret',
  eventType: 'ORDER_COMPLETED',
  orderId: 12,
  paymentId: 4,
  amount: '21.50',
  occurredAt: '2026-11-29T10:00:00Z',
  requestId: 'request-12',
};

test('authenticates, writes a completion row, and updates it idempotently on retry', () => {
  const { context, rows } = createScriptHarness();

  assert.deepEqual(post(context, event), { ok: true, action: 'inserted', orderId: '12' });
  assert.deepEqual(post(context, { ...event, amount: '22.00' }), { ok: true, action: 'updated', orderId: '12' });
  assert.equal(rows.length, 2);
  const savedRows = JSON.parse(JSON.stringify(rows));
  assert.deepEqual(savedRows[0], ['orderId', 'paymentId', 'amount', 'occurredAt', 'requestId']);
  assert.deepEqual(savedRows[1], ['12', '4', 22, event.occurredAt, event.requestId]);
});

test('rejects invalid credentials and malformed order events without writing rows', () => {
  const { context, rows } = createScriptHarness();

  assert.deepEqual(post(context, { ...event, token: 'wrong' }), { ok: false, code: 'UNAUTHORIZED' });
  assert.deepEqual(post(context, { ...event, paymentId: 0 }), { ok: false, code: 'INVALID_EVENT' });
  assert.equal(rows.length, 0);
});
