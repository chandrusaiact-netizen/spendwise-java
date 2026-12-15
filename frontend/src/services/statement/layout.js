/**
 * Turns the loose pieces of text on a PDF page into lines of cells.
 * item: { str, width, height, transform: [,,,, x, y] } as given by PDF.js (y grows upwards).
 */
export function itemsToLines(items, page = 1) {
  const pieces = items
    .filter((i) => i.str && i.str.trim())
    .map((i) => ({ text: i.str, x0: i.transform[4], x1: i.transform[4] + i.width, y: -i.transform[5], h: i.height || Math.abs(i.transform[3]) || 8 }))
    .sort((a, b) => a.y - b.y);
  const lines = [];
  for (const p of pieces) {
    const line = lines[lines.length - 1];
    if (line && Math.abs(p.y - line.y) <= 0.4 * Math.max(p.h, line.h)) {
      line.pieces.push(p);
      line.h = Math.max(line.h, p.h);
    } else lines.push({ y: p.y, h: p.h, page, pieces: [p] });
  }
  return lines.map(({ pieces: parts, ...line }) => {
    const cells = [];
    for (const p of parts.sort((a, b) => a.x0 - b.x0)) {
      const left = cells[cells.length - 1];
      const space = left ? p.x0 - left.x1 : Infinity;
      if (space < 0.55 * p.h) {
        left.text += (space > 0.12 * p.h && !/\s$/.test(left.text) ? ' ' : '') + p.text;
        left.x1 = Math.max(left.x1, p.x1);
      } else cells.push({ text: p.text, x0: p.x0, x1: p.x1 });
    }
    return { ...line, cells };
  });
}
