/** Recharts needs concrete colours (not CSS variables) for SVG attributes. */
export function chartTheme(theme) {
  const dark = theme === 'dark';
  return {
    income: dark ? '#3ddc97' : '#0b9467',
    expense: dark ? '#f0346f' : '#b4003b',
    savings: dark ? '#f5b84b' : '#d98a12',
    grid: dark ? '#2a141c' : '#f1e6e9',
    axis: dark ? '#967780' : '#937f86',
    tooltipBg: dark ? '#220f16' : '#ffffff',
    tooltipBorder: dark ? '#482432' : '#efe3e7',
    text: dark ? '#fbeff2' : '#1c0a10',
  };
}

export function tooltipStyle(t) {
  return {
    contentStyle: { background: t.tooltipBg, border: `1px solid ${t.tooltipBorder}`, borderRadius: 10, fontSize: 13, color: t.text, boxShadow: '0 8px 24px rgba(0,0,0,.12)' },
    labelStyle: { color: t.text, fontWeight: 600, marginBottom: 4 },
    itemStyle: { color: t.text },
    cursor: { fill: t.grid, opacity: 0.5 },
  };
}
