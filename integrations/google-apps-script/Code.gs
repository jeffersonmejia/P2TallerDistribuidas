const SHEET_NAME = 'CompletedOrders';
const HEADERS = ['orderId', 'paymentId', 'amount', 'occurredAt', 'requestId'];

function initializeOrderSync() {
  const spreadsheetId = PropertiesService.getScriptProperties().getProperty('SPREADSHEET_ID') || '';
  if (!spreadsheetId) throw new Error('Set SPREADSHEET_ID in Script Properties before initialization.');

  const spreadsheet = SpreadsheetApp.openById(spreadsheetId);
  const sheet = spreadsheet.getSheetByName(SHEET_NAME) || spreadsheet.insertSheet(SHEET_NAME);
  ensureHeaders(sheet);
  return { ok: true, sheetName: SHEET_NAME };
}

function doPost(event) {
  try {
    const input = JSON.parse(event.postData.contents || '{}');
    const properties = PropertiesService.getScriptProperties();
    const expectedToken = properties.getProperty('SYNC_TOKEN') || '';
    const spreadsheetId = properties.getProperty('SPREADSHEET_ID') || '';

    if (!expectedToken || !constantTimeEquals(String(input.token || ''), expectedToken)) {
      return jsonResponse({ ok: false, code: 'UNAUTHORIZED' });
    }
    if (input.eventType !== 'ORDER_COMPLETED' || !Number.isInteger(input.orderId) || input.orderId < 1 ||
        !Number.isInteger(input.paymentId) || input.paymentId < 1 || !isPositiveAmount(input.amount) ||
        typeof input.occurredAt !== 'string' || typeof input.requestId !== 'string') {
      return jsonResponse({ ok: false, code: 'INVALID_EVENT' });
    }
    if (!spreadsheetId) return jsonResponse({ ok: false, code: 'SPREADSHEET_NOT_CONFIGURED' });

    const lock = LockService.getScriptLock();
    lock.waitLock(10000);
    try {
      const spreadsheet = SpreadsheetApp.openById(spreadsheetId);
      const sheet = spreadsheet.getSheetByName(SHEET_NAME) || spreadsheet.insertSheet(SHEET_NAME);
      ensureHeaders(sheet);
      const orderId = String(input.orderId);
      const match = sheet.getLastRow() > 1
        ? sheet.getRange(2, 1, sheet.getLastRow() - 1, 1).createTextFinder(orderId).matchEntireCell(true).findNext()
        : null;
      const values = [orderId, String(input.paymentId), Number(input.amount), input.occurredAt, input.requestId];
      const action = match ? 'updated' : 'inserted';
      const row = match ? match.getRow() : sheet.getLastRow() + 1;
      sheet.getRange(row, 1, 1, HEADERS.length).setValues([values]);
      return jsonResponse({ ok: true, action: action, orderId: orderId });
    } finally {
      lock.releaseLock();
    }
  } catch (error) {
    console.error('Order sync failed: ' + String(error));
    return jsonResponse({ ok: false, code: 'SYNC_FAILED' });
  }
}

function ensureHeaders(sheet) {
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, HEADERS.length).setValues([HEADERS]);
  }
}

function isPositiveAmount(value) {
  const amount = Number(value);
  return Number.isFinite(amount) && amount > 0 && amount <= 9999.99;
}

function constantTimeEquals(left, right) {
  let difference = left.length ^ right.length;
  const length = Math.max(left.length, right.length);
  for (let index = 0; index < length; index += 1) {
    difference |= (left.charCodeAt(index) || 0) ^ (right.charCodeAt(index) || 0);
  }
  return difference === 0;
}

function jsonResponse(body) {
  return ContentService.createTextOutput(JSON.stringify(body))
    .setMimeType(ContentService.MimeType.JSON);
}
