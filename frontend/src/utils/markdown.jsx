/**
 * Tiny, safe markdown renderer for assistant replies: **bold**, bullet lists and
 * paragraphs. It builds React elements (no innerHTML), so nothing can inject HTML.
 */
function inline(text, key) {
  const parts = text.split(/(\*\*[^*]+\*\*)/g);
  return parts.map((p, i) => (p.startsWith('**') && p.endsWith('**') ? <strong key={`${key}-${i}`}>{p.slice(2, -2)}</strong> : p));
}

export function Markdown({ text }) {
  const blocks = String(text || '').split(/\n{2,}/);
  return blocks.map((block, bi) => {
    const lines = block.split('\n');
    const isList = lines.every((l) => /^\s*([-*•]|\d+\.)\s+/.test(l));
    if (isList) {
      return (
        <ul key={bi}>
          {lines.map((l, li) => <li key={li}>{inline(l.replace(/^\s*([-*•]|\d+\.)\s+/, ''), `${bi}-${li}`)}</li>)}
        </ul>
      );
    }
    // Mixed block: a heading line followed by list items.
    const listStart = lines.findIndex((l) => /^\s*([-*•]|\d+\.)\s+/.test(l));
    if (listStart > 0 && lines.slice(listStart).every((l) => /^\s*([-*•]|\d+\.)\s+/.test(l))) {
      return (
        <div key={bi}>
          <p>{inline(lines.slice(0, listStart).join(' '), `${bi}h`)}</p>
          <ul>{lines.slice(listStart).map((l, li) => <li key={li}>{inline(l.replace(/^\s*([-*•]|\d+\.)\s+/, ''), `${bi}-${li}`)}</li>)}</ul>
        </div>
      );
    }
    return <p key={bi}>{lines.map((l, li) => <span key={li}>{inline(l, `${bi}-${li}`)}{li < lines.length - 1 && <br />}</span>)}</p>;
  });
}
