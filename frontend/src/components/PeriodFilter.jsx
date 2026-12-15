import { toInputDate } from '../utils/format.js';

export const PERIODS = [
  { value: 'week', label: 'This week' },
  { value: 'month', label: 'This month' },
  { value: 'last_month', label: 'Last month' },
  { value: 'year', label: 'This year' },
  { value: 'custom', label: 'Custom' },
];

/** value: { period, from, to } */
export default function PeriodFilter({ value, onChange }) {
  const set = (patch) => onChange({ ...value, ...patch });
  return (
    <div className="row wrap">
      <select className="select" style={{ width: 'auto' }} value={value.period} onChange={(e) => {
        const period = e.target.value;
        if (period === 'custom' && !value.from) {
          const to = new Date();
          const from = new Date(to.getFullYear(), to.getMonth(), to.getDate() - 29);
          set({ period, from: toInputDate(from), to: toInputDate(to) });
        } else set({ period });
      }} aria-label="Date range">
        {PERIODS.map((p) => (
          <option key={p.value} value={p.value}>
            {p.label}
          </option>
        ))}
      </select>
      {value.period === 'custom' && (
        <>
          <input type="date" className="input" style={{ width: 'auto' }} value={value.from || ''} max={value.to || undefined} onChange={(e) => set({ from: e.target.value })} aria-label="From date" />
          <span className="muted">to</span>
          <input type="date" className="input" style={{ width: 'auto' }} value={value.to || ''} min={value.from || undefined} onChange={(e) => set({ to: e.target.value })} aria-label="To date" />
        </>
      )}
    </div>
  );
}

export const periodParams = (v) => (v.period === 'custom' ? { period: 'custom', from: v.from, to: v.to } : { period: v.period });
