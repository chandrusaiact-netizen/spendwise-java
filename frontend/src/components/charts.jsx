import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, ComposedChart, Legend, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useTheme } from '../context/ThemeContext.jsx';
import { chartTheme, tooltipStyle } from '../utils/chartTheme.js';
import { categoryColor } from '../utils/categories.jsx';
import { compactMoney, money } from '../utils/format.js';

const axisProps = (t) => ({ stroke: t.axis, fontSize: 12, tickLine: false, axisLine: false });

export function IncomeExpenseChart({ data, type = 'bar' }) {
  const { theme } = useTheme();
  const t = chartTheme(theme);
  const common = (
    <>
      <CartesianGrid stroke={t.grid} vertical={false} />
      <XAxis dataKey="label" {...axisProps(t)} interval="preserveStartEnd" minTickGap={16} />
      <YAxis {...axisProps(t)} tickFormatter={compactMoney} width={64} />
      <Tooltip {...tooltipStyle(t)} formatter={(v, n) => [money(v), n]} />
      <Legend iconType="circle" iconSize={8} wrapperStyle={{ fontSize: 13, paddingTop: 8 }} />
    </>
  );
  return (
    <ResponsiveContainer width="100%" height="100%">
      {type === 'area' ? (
        <AreaChart data={data}>
          <defs>
            <linearGradient id="gInc" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor={t.income} stopOpacity={0.25} />
              <stop offset="100%" stopColor={t.income} stopOpacity={0} />
            </linearGradient>
            <linearGradient id="gExp" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor={t.expense} stopOpacity={0.2} />
              <stop offset="100%" stopColor={t.expense} stopOpacity={0} />
            </linearGradient>
          </defs>
          {common}
          <Area type="monotone" dataKey="income" name="Income" stroke={t.income} strokeWidth={2} fill="url(#gInc)" />
          <Area type="monotone" dataKey="expense" name="Expenses" stroke={t.expense} strokeWidth={2} fill="url(#gExp)" />
        </AreaChart>
      ) : (
        <BarChart data={data} barGap={4}>
          {common}
          <Bar dataKey="income" name="Income" fill={t.income} radius={[4, 4, 0, 0]} maxBarSize={28} />
          <Bar dataKey="expense" name="Expenses" fill={t.expense} radius={[4, 4, 0, 0]} maxBarSize={28} />
        </BarChart>
      )}
    </ResponsiveContainer>
  );
}

export function SpendingLineChart({ data, dataKey = 'expense', name = 'Spending', color }) {
  const { theme } = useTheme();
  const t = chartTheme(theme);
  return (
    <ResponsiveContainer width="100%" height="100%">
      <LineChart data={data}>
        <CartesianGrid stroke={t.grid} vertical={false} />
        <XAxis dataKey="label" {...axisProps(t)} />
        <YAxis {...axisProps(t)} tickFormatter={compactMoney} width={64} />
        <Tooltip {...tooltipStyle(t)} formatter={(v) => [money(v), name]} />
        <Line type="monotone" dataKey={dataKey} name={name} stroke={color || t.expense} strokeWidth={2.5} dot={{ r: 3 }} activeDot={{ r: 5 }} />
      </LineChart>
    </ResponsiveContainer>
  );
}

export function SavingsChart({ data }) {
  const { theme } = useTheme();
  const t = chartTheme(theme);
  return (
    <ResponsiveContainer width="100%" height="100%">
      <ComposedChart data={data}>
        <CartesianGrid stroke={t.grid} vertical={false} />
        <XAxis dataKey="label" {...axisProps(t)} />
        <YAxis {...axisProps(t)} tickFormatter={compactMoney} width={64} />
        <Tooltip {...tooltipStyle(t)} formatter={(v, n) => [money(v), n]} />
        <Legend iconType="circle" iconSize={8} wrapperStyle={{ fontSize: 13, paddingTop: 8 }} />
        <Bar dataKey="savings" name="Net savings" radius={[4, 4, 0, 0]} maxBarSize={28}>
          {data.map((d) => (
            <Cell key={d.month || d.label} fill={d.savings >= 0 ? t.income : t.expense} />
          ))}
        </Bar>
        <Line type="monotone" dataKey="cumulativeBalance" name="Balance" stroke={t.savings} strokeWidth={2.5} dot={false} />
      </ComposedChart>
    </ResponsiveContainer>
  );
}

export function BalanceLineChart({ data }) {
  const { theme } = useTheme();
  const t = chartTheme(theme);
  return (
    <ResponsiveContainer width="100%" height="100%">
      <AreaChart data={data}>
        <defs>
          <linearGradient id="gBal" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor={t.savings} stopOpacity={0.25} />
            <stop offset="100%" stopColor={t.savings} stopOpacity={0} />
          </linearGradient>
        </defs>
        <CartesianGrid stroke={t.grid} vertical={false} />
        <XAxis dataKey="label" {...axisProps(t)} />
        <YAxis {...axisProps(t)} tickFormatter={compactMoney} width={64} />
        <Tooltip {...tooltipStyle(t)} formatter={(v) => [money(v), 'Balance']} />
        <Area type="monotone" dataKey="cumulativeBalance" stroke={t.savings} strokeWidth={2.5} fill="url(#gBal)" />
      </AreaChart>
    </ResponsiveContainer>
  );
}

export function CategoryDonut({ data, height = 220 }) {
  const { theme } = useTheme();
  const t = chartTheme(theme);
  const total = data.reduce((s, d) => s + d.total, 0);
  return (
    <div style={{ position: 'relative', height }}>
      <ResponsiveContainer width="100%" height="100%">
        <PieChart>
          <Pie data={data} dataKey="total" nameKey="category" innerRadius="62%" outerRadius="92%" paddingAngle={2} stroke="none">
            {data.map((d, i) => (
              <Cell key={d.category} fill={categoryColor(d.category, i)} />
            ))}
          </Pie>
          <Tooltip {...tooltipStyle(t)} formatter={(v, n) => [money(v), n]} />
        </PieChart>
      </ResponsiveContainer>
      <div style={{ position: 'absolute', inset: 0, display: 'grid', placeItems: 'center', pointerEvents: 'none', textAlign: 'center' }}>
        <div>
          <div className="muted" style={{ fontSize: 12 }}>Total</div>
          <div className="num" style={{ fontWeight: 700, fontSize: 18 }}>{compactMoney(total)}</div>
        </div>
      </div>
    </div>
  );
}

export function CategoryLegend({ data, limit = 6 }) {
  return (
    <div className="legend">
      {data.slice(0, limit).map((d, i) => (
        <div className="legend-row" key={d.category}>
          <span className="legend-swatch" style={{ background: categoryColor(d.category, i) }} />
          <span style={{ flex: 1 }}>{d.category}</span>
          <span className="num muted">{d.percentage}%</span>
          <span className="num" style={{ fontWeight: 600, minWidth: 90, textAlign: 'right' }}>{money(d.total)}</span>
        </div>
      ))}
    </div>
  );
}
