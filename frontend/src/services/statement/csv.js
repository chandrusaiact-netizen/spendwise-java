/** Small CSV reader: quotes, line breaks inside quotes, and comma, semicolon, tab or pipe separators. */
export function readCsv(text) {
  const s = text.replace(/^﻿/, '');
  const sample = s.slice(0, 20000);
  const sep = [',', '\t', ';', '|'].map((c) => [c, sample.split(c).length]).sort((a, b) => b[1] - a[1])[0][0];
  const rows = [];
  let row = [];
  let cell = '';
  let quoted = false;
  for (let i = 0; i < s.length; i++) {
    const c = s[i];
    if (quoted) {
      if (c !== '"') cell += c;
      else if (s[i + 1] === '"') cell += s[++i];
      else quoted = false;
    } else if (c === '"' && !cell.trim()) {
      quoted = true;
      cell = '';
    } else if (c === sep || c === '\n' || c === '\r') {
      row.push(cell.trim());
      cell = '';
      if (c !== sep) {
        if (c === '\r' && s[i + 1] === '\n') i++;
        rows.push(row);
        row = [];
      }
    } else cell += c;
  }
  row.push(cell.trim());
  rows.push(row);
  return rows.filter((r) => r.some(Boolean));
}

/** Gives table cells fixed positions, so spreadsheets and PDFs can share one parser. */
export const gridToLines = (rows) =>
  rows.map((r, i) => ({ y: i, h: 1, page: 1, cells: r.map((text, c) => ({ text: String(text ?? ''), x0: c * 100, x1: c * 100 + 99 })).filter((c) => c.text.trim()) }));
