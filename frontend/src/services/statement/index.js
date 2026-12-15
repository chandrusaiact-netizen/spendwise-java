import { parseLines, StatementError } from './parse.js';
import { gridToLines, readCsv } from './csv.js';

export { StatementError };
export const MAX_FILE_MB = 10;
/** Shown to the user. */
export const FORMATS = 'PDF, Excel or CSV';
export const ACCEPT = '.pdf,.csv,.txt,.xls,.xlsx,application/pdf,text/csv';

const starts = (bytes, ...codes) => codes.every((c, i) => bytes[i] === c);

/** The content decides the type, because banks often give a text or web page file the name ".xls". */
export function kindOf(bytes) {
  const head = new TextDecoder('latin1').decode(bytes.subarray(0, 1024));
  if (head.includes('%PDF-')) return 'pdf';
  if (starts(bytes, 0x50, 0x4b) || starts(bytes, 0xd0, 0xcf, 0x11, 0xe0) || /<(html|table|\?xml|!doctype)/i.test(head)) return 'excel';
  return 'text';
}

function decode(bytes) {
  if (starts(bytes, 0xff, 0xfe)) return new TextDecoder('utf-16le').decode(bytes);
  if (starts(bytes, 0xfe, 0xff)) return new TextDecoder('utf-16be').decode(bytes);
  return new TextDecoder().decode(bytes);
}

/** Reads a statement on this device. The file and its password are never uploaded. */
export async function readStatement(file, password) {
  if (file.size > MAX_FILE_MB * 1024 * 1024) throw new StatementError(`The file is larger than ${MAX_FILE_MB} MB. Choose a shorter period.`);
  const bytes = new Uint8Array(await file.arrayBuffer());
  const kind = kindOf(bytes);
  // The PDF and Excel readers are big, so they load only when needed.
  if (kind === 'pdf') {
    const { pdfToLines } = await import('./pdf.js');
    return parseLines(await pdfToLines(bytes, password));
  }
  if (kind === 'text') return parseLines(gridToLines(readCsv(decode(bytes))), { grid: true });

  const { excelToGrids } = await import('./excel.js');
  let problem;
  for (const grid of excelToGrids(bytes)) {
    try {
      return parseLines(gridToLines(grid), { grid: true });
    } catch (err) {
      problem ||= err;
    }
  }
  throw problem || new StatementError('This Excel file is empty.');
}
