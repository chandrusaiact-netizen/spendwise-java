import { read, SSF, utils } from 'xlsx';
import { StatementError } from './parse.js';

function cellText(cell) {
  if (!cell || cell.v == null) return '';
  if (cell.t !== 'n') return String(cell.v);
  // Excel stores dates as day numbers; the cell's format tells them apart from amounts.
  if (cell.z && SSF.is_date(String(cell.z))) return SSF.format('yyyy-mm-dd', cell.v);
  return Number.isInteger(cell.v) ? String(cell.v) : cell.v.toFixed(2);
}

/** Returns one table of text per sheet. Opens .xlsx, old .xls, and web pages saved as .xls. */
export function excelToGrids(bytes) {
  let book;
  try {
    book = read(bytes, { type: 'array', raw: true, cellNF: true, cellHTML: false });
  } catch (err) {
    if (/password|encrypt/i.test(err.message)) throw new StatementError('This Excel file is locked. Open it, save a copy without a password, and choose the copy. You can also use the PDF or CSV version.');
    throw new StatementError('This Excel file could not be opened. Try the PDF or CSV version.');
  }
  return book.SheetNames.map((name) => {
    const sheet = book.Sheets[name];
    if (!sheet?.['!ref']) return [];
    const area = utils.decode_range(sheet['!ref']);
    const rows = [];
    for (let r = area.s.r; r <= Math.min(area.e.r, area.s.r + 5000); r++) {
      const row = [];
      for (let c = area.s.c; c <= Math.min(area.e.c, area.s.c + 60); c++) row.push(cellText(sheet[utils.encode_cell({ r, c })]));
      rows.push(row);
    }
    return rows;
  });
}
