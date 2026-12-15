/**
 * Reads the text in a receipt photo inside the browser with Tesseract.js.
 * The engine and English data are served from public/ocr, so nothing goes to a third party.
 */
export async function readReceipt(file, onProgress) {
  const { createWorker, OEM } = await import('tesseract.js');
  const base = new URL(`${import.meta.env.BASE_URL}ocr/`, window.location.origin).href;
  const worker = await createWorker('eng', OEM.LSTM_ONLY, {
    workerPath: `${base}worker.min.js`,
    corePath: `${base}core`,
    langPath: base.replace(/\/$/, ''),
    gzip: false,
    workerBlobURL: false,
    logger: (m) => m.status === 'recognizing text' && onProgress?.(Math.min(99, Math.round(m.progress * 100))),
  });
  try {
    const { data } = await worker.recognize(file);
    return { text: data.text || '', confidence: data.confidence ?? null };
  } finally {
    await worker.terminate();
  }
}
