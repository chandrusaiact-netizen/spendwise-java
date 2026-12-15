/**
 * Finds transactions in a statement. Works on plain lines of positioned text, so PDF, CSV and Excel share it.
 * A line is { cells: [{ text, x0, x1 }], y, h, page }.
 */
const MONTHS = ['jan', 'feb', 'mar', 'apr', 'may', 'jun', 'jul', 'aug', 'sep', 'oct', 'nov', 'dec'];
const AMOUNT = /^(?:₹|rs\.?|inr)?\s*([-+(]?)\s*(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d{1,10}(?:\.\d{1,2})?)\)?\s*([-+]|\(?(?:cr|dr)\.?\)?)?$/i;
const NOT_A_PAYMENT = /^(opening|closing|available)\s*balance|^(grand\s*)?total\b|brought\s*forward|carried\s*forward|^b\/f\b|^c\/f\b/i;
const FOOTER = /page\s*\d+|computer.generated|does not require|statement of account|registered office|generated on|customer care|\*\s*\*\s*\*|end of statement|statement summary|opening balance|closing balance/i;

export class StatementError extends Error {
  constructor(message, code = 'UNREADABLE') {
    super(message);
    this.code = code;
  }
}

const squash = (s) => String(s ?? '').replace(/\s+/g, ' ').trim();
const paise = (n) => Math.round(n * 100);
const iso = (y, m, d) => {
  const year = Number(y) < 100 ? 2000 + Number(y) : Number(y);
  const date = new Date(Date.UTC(year, m - 1, d));
  const real = date.getUTCMonth() === m - 1 && date.getUTCDate() === Number(d) && year >= 2000;
  return real && date.getTime() <= Date.now() + 864e5 ? date.toISOString().slice(0, 10) : null;
};

/** Reads a date at the start of the text (day first, as Indian banks write it). Returns { date, rest } or null. */
export function leadingDate(text) {
  const s = squash(text);
  const word = (w) => MONTHS.indexOf(w.slice(0, 3).toLowerCase()) + 1;
  let m;
  let date = null;
  if ((m = s.match(/^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})(?!\d)/))) date = iso(m[1], Number(m[2]), m[3]);
  else if ((m = s.match(/^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})(?!\d)/))) date = iso(m[3], Number(m[2]), m[1]);
  else if ((m = s.match(/^(\d{1,2})[\s\-/]*([a-z]{3,9})[\s\-/,']*(\d{4}|\d{2})(?!\d)/i)) && word(m[2])) date = iso(m[3], word(m[2]), m[1]);
  else if ((m = s.match(/^([a-z]{3,9})\s+(\d{1,2}),?\s+(\d{4})(?!\d)/i)) && word(m[1])) date = iso(m[3], word(m[1]), m[2]);
  if (!date) return null;
  const rest = s.slice(m[0].length).replace(/^[\s,T]*\d{1,2}:\d{2}(?::\d{2})?(?:\.\d+)?(?:\s*[ap]\.?m\.?)?/i, '').trim();
  return { date, rest };
}

/** "1,250.50 Dr" → { value: 1250.5, sign: -1 }. sign is 0 when the text doesn't say. */
export function readAmount(text) {
  const m = squash(text).match(AMOUNT);
  if (!m) return null;
  const mark = `${m[1] || ''}${m[3] || ''}`.toLowerCase();
  const sign = /dr|-|\(/.test(mark.replace(/\(?cr\.?\)?/, 'c')) ? -1 : /cr|\+/.test(mark) ? 1 : 0;
  return { value: Number(m[2].replace(/,/g, '')), sign };
}

// ---- table statements (banks) ----

const COLUMN_WORDS = [
  ['type', /^(dr\.?\s*[/|]\s*cr\.?|cr\.?\s*[/|]\s*dr\.?|debit\s*[/|]\s*credit|credit\s*[/|]\s*debit|(transaction |txn )?type)$/i],
  ['balance', /balance/i],
  ['debit', /debit|withdraw|^dr\.?$|^dr\.? (amount|amt)|paid out|money out/i],
  ['credit', /credit|deposit|^cr\.?$|^cr\.? (amount|amt)|paid in|money in/i],
  ['amount', /amount|^amt/i],
  ['ref', /\bref\b|reference|ref\.?\s*no|cheque|chq|\butr\b|(transaction|txn|tran)\.?\s*(id|no)\b|instrument/i],
  ['date', /\bdate\b|\bdt\b/i],
  ['desc', /narration|particular|description|details|remark/i],
];

function columnsIn(cells) {
  const cols = [];
  for (const c of cells) {
    const text = squash(c.text);
    if (text.length > 45) continue;
    const hit = COLUMN_WORDS.find(([, re]) => re.test(text));
    if (!hit) {
      cols.push({ name: 'other', x0: c.x0, x1: c.x1 });
      continue;
    }
    // The first date column is the transaction date; "value date" comes second.
    const taken = cols.some((k) => k.name === hit[0]);
    cols.push({ name: taken ? 'other' : hit[0], x0: c.x0, x1: c.x1 });
  }
  const names = new Set(cols.map((c) => c.name));
  return names.has('date') && (names.has('debit') || names.has('credit') || names.has('amount')) ? cols : null;
}

/** Headings can be split over two or three lines ("Withdrawal" above "Amt"), so nearby lines are joined by position. */
function stack(lines) {
  const out = [];
  for (const line of lines) {
    for (const c of line.cells) {
      const above = out.find((o) => c.x0 < o.x1 && c.x1 > o.x0);
      if (above) {
        above.text += ` ${c.text}`;
        above.x0 = Math.min(above.x0, c.x0);
        above.x1 = Math.max(above.x1, c.x1);
      } else out.push({ ...c });
    }
  }
  return out.sort((a, b) => a.x0 - b.x0);
}

function findHeader(lines, i, grid) {
  // A heading row names at least two columns itself; account details above the table must not be mixed in.
  const named = lines[i].cells.filter((c) => c.text.length <= 45 && COLUMN_WORDS.some(([, re]) => re.test(squash(c.text))));
  if (named.length < 2) return null;
  let best = null;
  for (let n = 1; n <= (grid ? 1 : 3) && i + n <= lines.length; n++) {
    const part = lines.slice(i, i + n);
    if (part.some((l) => l.cells.some((c) => leadingDate(c.text)) || l.page !== part[0].page)) break;
    const cols = columnsIn(stack(part));
    const known = cols?.filter((c) => c.name !== 'other').length;
    if (cols && (!best || known > best.known)) best = { cols, known, length: n };
  }
  return best;
}

const gap = (cell, col) => Math.min(Math.abs(cell.x0 - col.x0), Math.abs(cell.x1 - col.x1), Math.abs((cell.x0 + cell.x1 - col.x0 - col.x1) / 2));
const nearest = (cell, cols) => cols.reduce((a, b) => (gap(cell, b) < gap(cell, a) ? b : a));
const isMoney = (col) => ['debit', 'credit', 'amount', 'balance'].includes(col.name);

function placeCells(line, cols, grid) {
  const row = {};
  const add = (name, text) => {
    row[name] = row[name] ? `${row[name]} ${text}` : text;
  };
  for (const c of line.cells) {
    const text = squash(c.text);
    if (!text) continue;
    if (grid) {
      const col = cols.find((k) => k.x0 === c.x0);
      if (col && col.name !== 'other') add(col.name, text);
      continue;
    }
    const money = readAmount(text) && cols.filter(isMoney);
    let col = nearest(c, cols);
    if (money?.length && !isMoney(col) && /\.\d{2}/.test(text)) col = nearest(c, money);
    // Words never belong in a money column: long narrations run underneath the next heading.
    if (!money && isMoney(col)) col = nearest(c, cols.filter((k) => !isMoney(k)));
    const d = leadingDate(text);
    if (d && !row.date && col.name !== 'desc') {
      row.date = text;
      if (d.rest) add('desc', d.rest);
    } else if (d && !d.rest && row.date) continue; // value date
    else if (col.name === 'other' || col.name === 'date') {
      if (/[a-z]{2}/i.test(text)) add('desc', text);
    } else add(col.name, text);
  }
  return row;
}

function tableRows(lines, grid) {
  const rows = [];
  let cols = null;
  let last = null;
  let unread = 0;
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const header = findHeader(lines, i, grid);
    if (header) {
      cols = header.cols;
      i += header.length - 1;
      last = null;
      continue;
    }
    if (!cols) continue;
    const r = placeCells(line, cols, grid);
    const start = r.date && leadingDate(r.date);
    if (start) {
      const debit = readAmount(r.debit ?? '');
      const credit = readAmount(r.credit ?? '');
      const single = readAmount(r.amount ?? '');
      const row = { date: start.date, desc: r.desc || '', ref: r.ref || '', balance: signed(readAmount(r.balance ?? '')), line };
      if (debit?.value > 0 && !(credit?.value > 0)) Object.assign(row, { amount: debit.value, sign: -1 });
      else if (credit?.value > 0 && !(debit?.value > 0)) Object.assign(row, { amount: credit.value, sign: 1 });
      else if (single?.value > 0) Object.assign(row, { amount: single.value, sign: typeSign(r.type) || single.sign });
      if (NOT_A_PAYMENT.test(row.desc)) {
        last = null;
        if (row.balance != null) rows.push({ opening: row.balance });
      } else if (row.amount) {
        rows.push(row);
        last = row;
      } else {
        unread++;
        last = null;
      }
    } else if (last && !grid) {
      const text = line.cells.map((c) => c.text).join(' ');
      const close = line.page === last.line.page && Math.abs(line.y - last.line.y) <= 2.6 * Math.max(line.h, last.line.h);
      if (!close || FOOTER.test(text) || r.debit || r.credit || r.balance || r.amount) last = null;
      else {
        if (r.desc) last.desc = `${last.desc} ${r.desc}`;
        if (r.ref) last.ref += r.ref.replace(/\s/g, '');
        last.line = { ...line, h: Math.max(line.h, last.line.h) };
      }
    }
  }
  return { rows, unread, found: !!cols };
}

const signed = (a) => (a ? (a.sign < 0 ? -a.value : a.value) : null);
const typeSign = (t) => (/^\s*(d|withdraw)/i.test(t || '') ? -1 : /^\s*(c|deposit)/i.test(t || '') ? 1 : 0);

/** For PDFs without usable headings: "date narration amount balance" on one line. */
function looseRows(lines) {
  const rows = [];
  for (const line of lines) {
    const text = squash(line.cells.map((c) => c.text).join(' '));
    const opening = text.match(/opening balance|brought forward|\bb\/f\b/i) && readAmount(text.split(' ').pop());
    if (opening) {
      rows.push({ opening: signed(opening) });
      continue;
    }
    const start = leadingDate(text);
    if (!start) continue;
    let rest = leadingDate(start.rest)?.rest ?? start.rest;
    const money = [];
    for (let m; money.length < 3 && (m = rest.match(/(?:^|\s)((?:₹\s*)?-?\d[\d,]*\.\d{2}(?:\s*\(?(?:cr|dr)\.?\)?)?)$/i)); rest = rest.slice(0, m.index).trim()) money.unshift(readAmount(m[1]));
    if (!money.length || NOT_A_PAYMENT.test(rest)) continue;
    const balance = money.length > 1 ? signed(money[money.length - 1]) : null;
    const amount = money.slice(0, money.length > 1 ? -1 : 1).find((a) => a?.value > 0);
    if (amount) rows.push({ date: start.date, desc: rest, ref: '', balance, amount: amount.value, sign: amount.sign });
  }
  return rows;
}

/** Uses the running balance to fill in missing debit/credit signs and to prove that the rows were read correctly. */
function checkBalance(all) {
  let opening = null;
  const rows = [];
  for (const r of all) {
    if ('opening' in r) {
      if (!rows.length) opening = r.opening;
    } else rows.push(r);
  }
  const withBalance = rows.length > 0 && rows.every((r) => r.balance != null);
  if (!withBalance) return { rows, balance: null };
  const run = (newestFirst) => {
    const order = newestFirst ? [...rows].reverse() : rows;
    let previous = newestFirst ? null : opening;
    let right = 0;
    let tested = 0;
    const signs = order.map((r) => {
      const step = previous == null ? null : paise(r.balance) - paise(previous);
      previous = r.balance;
      if (step == null) return 0;
      tested++;
      const fits = Math.abs(step) === paise(r.amount) && (!r.sign || Math.sign(step) === r.sign);
      if (fits) right++;
      return fits ? Math.sign(step) : 0;
    });
    return { order, signs, right, tested };
  };
  const down = run(false);
  const up = run(true);
  const best = up.right > down.right ? up : down;
  best.order.forEach((r, i) => {
    if (!r.sign) r.sign = best.signs[i];
  });
  return { rows, balance: best.tested === 0 ? null : best.right === best.tested ? 'ok' : 'mismatch' };
}

// ---- turning a narration into something readable ----

const CODES = /^(upi|upiout|upiin|dr|cr|p2m|p2a|p2p|p2v|neft|imps|rtgs|mmt|inb|mob|mb|tpt|ift|ach|nach|ecs|ecom|pos|pur|vps|vin|bil|onl|int|ft|to|by|transfer|payment|pay|collect|trf|wdl|tfr|dep|na|null|debit|credit|in|out|bank|yesb|ybl|hdfc|icic|sbin|utib|kkbk|paytm|okaxis|oksbi|okicici|okhdfcbank|axl|ibl)$/i;

export function cleanTitle(narration) {
  const text = squash(narration);
  if (/\b(atm|cash)\b.*\b(wdl|withdrawal|wd)\b|\bcash wdl\b|^(atw|nwd|eaw)\b/i.test(text)) return 'Cash withdrawal';
  let name = text;
  if (/\b(upi|neft|imps|rtgs|pos|ach|nach|mmt|tpt)\b/i.test(text.slice(0, 40)) || /^(upi|neft|imps|rtgs|pos)/i.test(text)) {
    const parts = text
      .split(/[-/:]/)
      .map((p) => squash(p).replace(/^(to|by) transfer\b\s*-?\s*/i, '').replace(/^(upi|neft|imps|rtgs|pos|ach)\s+(?:(cr|dr|d|c)\s+)?/i, '').replace(/^[\dx*]{6,}\s*/i, '').replace(/\s+[a-z]{0,6}\d{8,}.*$/i, '').trim())
      .filter((p) => (p.match(/[a-z]/gi) || []).length >= 3 && !CODES.test(p) && !p.includes('@') && !/^[a-z]{4}0[a-z0-9]{4,7}$/i.test(p) && !/^[a-z]{0,6}\d{6,}/i.test(p));
    if (parts.length) name = parts[0];
  }
  name = squash(name).slice(0, 100).trim() || 'Bank transaction';
  return name === name.toUpperCase() ? name.toLowerCase().replace(/(^|[\s.&('])([a-z])/g, (_, a, b) => a + b.toUpperCase()) : name;
}

function methodOf(text) {
  if (/upi|@(ok|ybl|ibl|axl|paytm)/i.test(text)) return 'UPI';
  if (/\batm\b|^(atw|nwd|eaw)\b|\bpos\b|\becom\b|debit card|visa|rupay|mastercard/i.test(text)) return 'Debit Card';
  if (/neft|imps|rtgs|\btpt\b|net ?banking|\binb\b|\bach\b|\bnach\b/i.test(text)) return 'Net Banking';
  return 'Other';
}

/** Only references that mean the same thing at every bank: a 12-digit UPI/IMPS number or a NEFT/RTGS UTR. */
export function referenceOf(ref, narration = '') {
  const r = squash(ref).replace(/\s/g, '');
  const digits = r.replace(/^0+/, '');
  if (/^\d{12}$/.test(digits)) return digits;
  if (/upi|imps/i.test(narration)) {
    // Second try: the number may be broken over two lines.
    const find = (s) => s.match(/(?<!\d)0*([1-9]\d{11})(?!\d)/);
    const m = find(narration) || find(narration.replace(/(\d)\s+(?=\d)/g, '$1'));
    if (m) return m[1];
  }
  const utr = `${r} ${narration}`.match(/\b[A-Z]{4}[A-Z0-9]?\d{11,17}\b/);
  return utr ? utr[0] : null;
}

const toRow = ({ date, amount, sign, title, description, method, reference, self }) => ({
  date,
  title: title.slice(0, 100),
  amount: paise(amount) / 100,
  type: sign > 0 ? 'income' : 'expense',
  paymentMethod: method,
  description: squash(description).slice(0, 500),
  reference: reference || null,
  selfTransfer: !!self,
  unsure: !sign,
});

// ---- Google Pay and similar UPI apps ----

const PAYMENT = /\b(paid to|money sent to|sent to|self transfer to|transfer to|received from)\s+(.+?)\s*(?:\b(?:debit|credit)\b\s*)?(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d{1,2})?)\s*$/i;

function upiAppRows(lines) {
  const rows = [];
  let unread = 0;
  let current = null;
  for (const line of lines) {
    const text = squash(line.cells.map((c) => c.text).join(' '));
    const start = leadingDate(text);
    const pay = (start?.rest ?? text).match(PAYMENT);
    if (start) {
      if (!pay && /paid to|received from|sent to|transfer to/i.test(text)) unread++;
      current = pay && { date: start.date, verb: pay[1].toLowerCase(), name: pay[2], amount: Number(pay[3].replace(/,/g, '')), more: '' };
      if (current) rows.push(current);
    } else if (current) current.more += ` ${text}`;
  }
  return {
    unread,
    rows: rows.filter((r) => r.amount > 0).map((r) => {
      const ref = r.more.match(/(?:upi transaction id|upi ref(?:erence)?(?: no\.?| id)?|utr(?: no\.?)?)\s*:?\s*(\d{12})/i);
      return toRow({
        date: r.date, amount: r.amount, sign: r.verb === 'received from' ? 1 : -1, title: cleanTitle(r.name), description: '', method: 'UPI', reference: ref?.[1], self: r.verb.includes('self'),
      });
    }),
  };
}

/** Main entry: lines in, reviewed-by-the-user rows out. */
export function parseLines(lines, { grid = false } = {}) {
  const everything = lines.map((l) => l.cells.map((c) => c.text).join(' ')).join('\n');
  let rows;
  let unread = 0;
  let balance = null;
  let source = 'bank';
  if (!grid && /upi transaction id|\butr no/i.test(everything) && /paid to|received from/i.test(everything)) {
    ({ rows, unread } = upiAppRows(lines));
    source = /google pay/i.test(everything) ? 'Google Pay' : 'UPI app';
  }
  if (!rows?.length) {
    source = 'bank';
    const table = tableRows(lines, grid);
    let raw = table.rows;
    unread = table.unread;
    if (!grid && !raw.some((r) => r.amount)) {
      raw = looseRows(lines);
      if (raw.some((r) => r.amount)) unread = 0;
    }
    const negatives = raw.some((r) => r.sign < 0);
    const checked = checkBalance(raw);
    balance = checked.balance;
    const marked = checked.rows.some((r) => r.sign);
    rows = checked.rows.map((r) => {
      // When only one side is marked ("Cr", or a minus), plain numbers are the other side.
      const sign = r.sign || (marked && balance == null ? (negatives ? 1 : -1) : 0);
      const narration = squash(r.desc);
      return toRow({
        date: r.date, amount: r.amount, sign, title: cleanTitle(narration), description: narration, method: methodOf(narration), reference: referenceOf(r.ref, narration),
        self: /\bself\b|own account/i.test(narration),
      });
    });
  }
  if (!rows.length) {
    throw new StatementError(everything.trim().length < 40
      ? 'This file has no readable text. It may be a scanned picture. Download the statement from your bank’s website or app instead.'
      : 'No transactions were found in this file. Check that it is an account statement, or try the CSV version from your bank.');
  }
  return { rows, unread, balance, source };
}
