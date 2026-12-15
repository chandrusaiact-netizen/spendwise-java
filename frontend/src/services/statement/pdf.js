import * as pdfjs from 'pdfjs-dist/legacy/build/pdf.mjs';
import workerUrl from 'pdfjs-dist/legacy/build/pdf.worker.min.mjs?url';
import { itemsToLines } from './layout.js';
import { StatementError } from './parse.js';

const MAX_PAGES = 200;

if (!pdfjs.GlobalWorkerOptions.workerSrc) pdfjs.GlobalWorkerOptions.workerSrc = workerUrl;

/** Reads the text of a PDF on this device. The password is used once to open the file and is not kept. */
export async function pdfToLines(bytes, password) {
  const task = pdfjs.getDocument({ data: bytes, password: password || undefined });
  try {
    const doc = await task.promise;
    if (doc.numPages > MAX_PAGES) throw new StatementError('This PDF is too long. Download a shorter period.');
    const lines = [];
    for (let n = 1; n <= doc.numPages; n++) {
      const page = await doc.getPage(n);
      const view = page.getViewport({ scale: 1 });
      const { items } = await page.getTextContent();
      // The viewport also straightens pages that are stored sideways.
      const placed = items.filter((i) => i.str).map((i) => {
        const t = pdfjs.Util.transform(view.transform, i.transform);
        return { ...i, transform: [t[0], t[1], t[2], t[3], t[4], -t[5]] };
      });
      lines.push(...itemsToLines(placed, n));
      page.cleanup();
    }
    return lines;
  } catch (err) {
    if (err instanceof StatementError) throw err;
    if (err?.name === 'PasswordException') throw new StatementError(password ? 'That password did not open the statement. Try again.' : 'This statement needs a password.', 'PASSWORD');
    if (err?.name === 'InvalidPDFException') throw new StatementError('This PDF is damaged or incomplete. Download it again.');
    throw err;
  } finally {
    await task.destroy();
  }
}
