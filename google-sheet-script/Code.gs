/**
 * ATTI CAFE ATTENDANCE — Google Sheet script
 * Paste this whole file into Extensions > Apps Script, then Deploy > New deployment > Web app.
 */

// 1) Change this to your own secret word. Type the SAME word in the app's Admin screen.
const SECRET_KEY = 'change-this-secret';

// 2) Each person's shift (24-hour format). in = should come by, out = can leave after.
//    Name must match the app button exactly. Add new staff here too.
const SHIFTS = {
  'Jabed':  { in: '07:30', out: '19:30' },
  'Hassan': { in: '11:45', out: '23:45' },
  'Nahim':  { in: '11:45', out: '23:45' },
};
const DEFAULT_SHIFT = { in: '07:30', out: '23:45' };  // for anyone not listed above
const GRACE_MIN = 10;  // minutes allowed before marking LATE / EARLY

const TZ = 'Asia/Kolkata';
const PHOTO_FOLDER = 'Atti Attendance Photos';
const HEADERS = ['Punch ID', 'Name', 'IN/OUT', 'Phone Time', 'Google Server Time',
                 'Gap (min)', 'Photo', 'Time Warning', 'Date'];

function doGet() {
  return ContentService.createTextOutput('Atti Cafe attendance script is running ✓');
}

function doPost(e) {
  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const d = JSON.parse(e.postData.contents);
    if (d.key !== SECRET_KEY) return reply({ ok: false, error: 'bad key' });

    const sheet = punchSheet_();

    // Already saved? (the phone retries when internet drops) -> just say ok
    const found = sheet.getRange('A:A').createTextFinder(d.id).matchEntireCell(true).findNext();
    if (found) return reply({ ok: true, duplicate: true });

    let photoLink = '';
    if (d.photo) {
      const blob = Utilities.newBlob(Utilities.base64Decode(d.photo), 'image/jpeg',
        d.name + '_' + d.type + '_' + Utilities.formatDate(new Date(Number(d.epoch)), TZ, 'yyyy-MM-dd_HH-mm') + '.jpg');
      photoLink = photoFolder_().createFile(blob).getUrl();
    }

    const server = new Date();
    const phone = new Date(Number(d.epoch));
    const gapMin = Math.round((server - phone) / 60000);

    let warning = d.warning || '';
    if (gapMin < -5) warning = (warning ? warning + ' + ' : '') + 'PHONE TIME AHEAD OF GOOGLE';

    sheet.appendRow([
      d.id, d.name, d.type,
      "'" + Utilities.formatDate(phone, TZ, 'dd-MM-yyyy hh:mm:ss a'),   // ' keeps it as plain text
      "'" + Utilities.formatDate(server, TZ, 'dd-MM-yyyy hh:mm:ss a'),
      gapMin,
      photoLink,
      warning,
      "'" + Utilities.formatDate(phone, TZ, 'yyyy-MM-dd')
    ]);
    if (warning) sheet.getRange(sheet.getLastRow(), 1, 1, HEADERS.length).setBackground('#FDE2E1');

    return reply({ ok: true });
  } catch (err) {
    return reply({ ok: false, error: String(err) });
  } finally {
    lock.releaseLock();
  }
}

/** Builds the "Summary" tab: one row per person per day. Run from the menu "Attendance". */
function buildSummary() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const rows = punchSheet_().getDataRange().getValues().slice(1);
  const map = {};
  rows.forEach(r => {
    const name = r[1], type = r[2], date = String(r[8]);
    const t = parsePhoneTime_(r[3]);
    if (!name || !t) return;
    const k = date + '|' + name;
    if (!map[k]) map[k] = { date: date, name: name, firstIn: null, lastOut: null, warn: '' };
    const m = map[k];
    if (type === 'IN' && (!m.firstIn || t < m.firstIn)) m.firstIn = t;
    if (type === 'OUT' && (!m.lastOut || t > m.lastOut)) m.lastOut = t;
    if (r[7]) m.warn = '⚠️';
  });

  const mins = t => Number(Utilities.formatDate(t, TZ, 'H')) * 60 + Number(Utilities.formatDate(t, TZ, 'm'));
  const toMin = hm => { const [h, m] = hm.split(':').map(Number); return h * 60 + m; };
  const out = Object.values(map)
    .sort((a, b) => (a.date + a.name < b.date + b.name ? -1 : 1))
    .map(m => {
      const shift = SHIFTS[m.name] || DEFAULT_SHIFT;
      const fmt = t => t ? Utilities.formatDate(t, TZ, 'hh:mm a') : '';
      const hours = (m.firstIn && m.lastOut) ? Math.round((m.lastOut - m.firstIn) / 360000) / 10 : '';
      let late = '', early = '';
      if (m.firstIn) {
        const diff = mins(m.firstIn) - toMin(shift.in);
        if (diff > GRACE_MIN) late = 'LATE ' + diff + ' min';
      }
      if (m.lastOut) {
        const diff = toMin(shift.out) - mins(m.lastOut);
        if (diff > GRACE_MIN) early = 'EARLY ' + diff + ' min';
      }
      return ["'" + m.date, m.name, shift.in + ' - ' + shift.out, fmt(m.firstIn), fmt(m.lastOut), hours, late, early, m.warn];
    });

  let sh = ss.getSheetByName('Summary') || ss.insertSheet('Summary');
  sh.clear();
  const head = ['Date', 'Name', 'Shift', 'First IN', 'Last OUT', 'Hours', 'Late?', 'Left early?', 'Warning'];
  sh.appendRow(head);
  sh.getRange(1, 1, 1, head.length).setFontWeight('bold').setBackground('#F4A261');
  if (out.length) sh.getRange(2, 1, out.length, head.length).setValues(out);
  sh.setFrozenRows(1);
}

function onOpen() {
  SpreadsheetApp.getUi().createMenu('Attendance')
    .addItem('Refresh summary', 'buildSummary')
    .addToUi();
}

// ---------- helpers ----------
function punchSheet_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let sh = ss.getSheetByName('Punches');
  if (!sh) {
    sh = ss.insertSheet('Punches');
    sh.appendRow(HEADERS);
    sh.getRange(1, 1, 1, HEADERS.length).setFontWeight('bold').setBackground('#F4A261');
    sh.setFrozenRows(1);
  }
  return sh;
}

function photoFolder_() {
  const it = DriveApp.getFoldersByName(PHOTO_FOLDER);
  return it.hasNext() ? it.next() : DriveApp.createFolder(PHOTO_FOLDER);
}

function parsePhoneTime_(v) {
  if (v instanceof Date) return v;
  const m = String(v).match(/(\d+)-(\d+)-(\d+) (\d+):(\d+):(\d+) (AM|PM)/i);
  if (!m) return null;
  let h = Number(m[4]) % 12;
  if (m[7].toUpperCase() === 'PM') h += 12;
  const iso = `${m[3]}-${m[2]}-${m[1]}T${String(h).padStart(2, '0')}:${m[5]}:${m[6]}+05:30`;
  return new Date(iso);
}

function reply(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

/** Run this once by hand from the editor so Google asks for permissions. */
function setup() {
  punchSheet_();
  photoFolder_();
  buildSummary();
}
