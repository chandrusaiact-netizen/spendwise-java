import { useState } from 'react';
import { Download, TrendingUp, TrendingDown } from 'lucide-react';
import { parseError, reportsApi } from '../services/api.js';
import { useAsync } from '../hooks/useAsync.js';
import { Card, EmptyState, ErrorState, Loading } from '../components/ui.jsx';
import PeriodFilter, { periodParams } from '../components/PeriodFilter.jsx';
import { BalanceLineChart, CategoryDonut, CategoryLegend, IncomeExpenseChart, SavingsChart, SpendingLineChart } from '../components/charts.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { formatDate, money, pct } from '../utils/format.js';
import { downloadBlob } from '../utils/download.js';

const TABS = [
  { id: 'overview', label: 'Overview' },
  { id: 'income', label: 'Income' },
  { id: 'expense', label: 'Expenses' },
  { id: 'yearly', label: 'Yearly & savings' },
];

function Delta({ value, invert }) {
  if (value == null) return <span className="muted">no prior data</span>;
  const good = invert ? value <= 0 : value >= 0;
  return <span className={`badge ${good ? 'pos' : 'neg'}`}>{value >= 0 ? <TrendingUp size={12} /> : <TrendingDown size={12} />}{pct(value)}</span>;
}

export default function Reports() {
  const [tab, setTab] = useState('overview');
  const [period, setPeriod] = useState({ period: 'month' });
  const [year, setYear] = useState(new Date().getFullYear());
  const toast = useToast();
  const ready = period.period !== 'custom' || (period.from && period.to);
  const summary = useAsync(() => (ready ? reportsApi.summary(periodParams(period)) : Promise.resolve(null)), [JSON.stringify(period)]);
  const monthly = useAsync(() => reportsApi.monthly({ year }), [year]);
  const s = summary.data?.data;
  const m = monthly.data?.data;

  async function exportCsv() {
    try {
      const p = periodParams(period);
      const range = s?.range;
      const params = range ? { from: range.start.slice(0, 10), to: new Date(new Date(range.end) - 1).toISOString().slice(0, 10) } : {};
      if (p.period === 'custom') Object.assign(params, { from: p.from, to: p.to });
      if (tab === 'income' || tab === 'expense') params.type = tab;
      const res = await reportsApi.exportCsv(params);
      downloadBlob(res.data, `spendwise-${tab}-report.csv`);
      toast.success('CSV downloaded');
    } catch (err) {
      toast.error(parseError(err).message);
    }
  }

  const years = Array.from({ length: 6 }, (_, i) => new Date().getFullYear() - i);

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Reports</h1>
          <p>Weekly, monthly and yearly analysis calculated from your transactions.</p>
        </div>
        <div className="page-actions">
          {tab === 'yearly' ? (
            <select className="select" style={{ width: 'auto' }} value={year} onChange={(e) => setYear(Number(e.target.value))} aria-label="Year">{years.map((y) => <option key={y}>{y}</option>)}</select>
          ) : (
            <PeriodFilter value={period} onChange={setPeriod} />
          )}
          <button className="btn btn-secondary" onClick={exportCsv}><Download size={16} /> Export CSV</button>
        </div>
      </div>

      <div className="segmented" style={{ marginBottom: 20, flexWrap: 'wrap' }} role="tablist">
        {TABS.map((t) => <button key={t.id} role="tab" aria-selected={tab === t.id} className={tab === t.id ? 'active' : ''} onClick={() => setTab(t.id)}>{t.label}</button>)}
      </div>

      {tab === 'yearly' ? (
        monthly.error ? <Card><ErrorState message={monthly.error} onRetry={monthly.reload} /></Card> : !m ? <Loading /> : (
          <div className="stack">
            <div className="grid grid-3">
              <div className="card stat-card"><span className="stat-label">Income in {year}</span><div className="stat-value num pos">{money(m.months.reduce((a, x) => a + x.income, 0))}</div></div>
              <div className="card stat-card"><span className="stat-label">Expenses in {year}</span><div className="stat-value num">{money(m.months.reduce((a, x) => a + x.expense, 0))}</div></div>
              <div className="card stat-card"><span className="stat-label">Net savings in {year}</span><div className="stat-value num">{money(m.months.reduce((a, x) => a + x.savings, 0))}</div><span className="stat-foot">Opening balance {money(m.openingBalance)}</span></div>
            </div>
            <div className="grid grid-2">
              <Card title="Income vs expenses by month" bodyClass="chart-box"><IncomeExpenseChart data={m.months} /></Card>
              <Card title="Monthly spending" bodyClass="chart-box"><SpendingLineChart data={m.months} /></Card>
              <Card title="Savings trend" subtitle="Net savings per month and running balance" bodyClass="chart-box"><SavingsChart data={m.months} /></Card>
              <Card title="Balance over the year" bodyClass="chart-box"><BalanceLineChart data={m.months} /></Card>
            </div>
            <Card title="Monthly breakdown" bodyClass="table-wrap">
              <table className="table" style={{ marginTop: 12 }}>
                <thead><tr><th>Month</th><th className="right">Income</th><th className="right">Expenses</th><th className="right">Savings</th><th className="right hide-sm">Rate</th></tr></thead>
                <tbody>{m.months.map((x) => (
                  <tr key={x.month}><td>{x.label}</td><td className="right num pos">{money(x.income)}</td><td className="right num">{money(x.expense)}</td><td className={`right num ${x.savings < 0 ? 'neg' : ''}`}>{money(x.savings)}</td><td className="right num hide-sm">{x.income ? `${x.savingsRate}%` : '—'}</td></tr>
                ))}</tbody>
              </table>
            </Card>
          </div>
        )
      ) : summary.error ? (
        <Card><ErrorState message={summary.error} onRetry={summary.reload} /></Card>
      ) : !s ? (
        <Loading />
      ) : (
        <div className="stack">
          <div className="grid grid-4">
            <div className="card stat-card"><span className="stat-label">Income</span><div className="stat-value num pos">{money(s.totals.totalIncome)}</div><div className="stat-foot"><Delta value={s.change.income} /> vs previous</div></div>
            <div className="card stat-card"><span className="stat-label">Expenses</span><div className="stat-value num">{money(s.totals.totalExpense)}</div><div className="stat-foot"><Delta value={s.change.expense} invert /> vs previous</div></div>
            <div className="card stat-card"><span className="stat-label">Net savings</span><div className={`stat-value num ${s.totals.netSavings < 0 ? 'neg' : ''}`}>{money(s.totals.netSavings)}</div><div className="stat-foot">{s.totals.savingsRate}% savings rate</div></div>
            <div className="card stat-card"><span className="stat-label">Avg. daily spend</span><div className="stat-value num">{money(s.averageDailyExpense)}</div><div className="stat-foot">{s.totals.transactionCount} transactions</div></div>
          </div>

          {tab === 'overview' && (
            <div className="grid grid-main">
              <Card title="Income vs expenses" bodyClass="chart-box"><IncomeExpenseChart data={s.trend} type={s.granularity === 'day' ? 'area' : 'bar'} /></Card>
              <Card title="Category-wise spending">{s.expenseCategories.length ? <div className="stack" style={{ gap: 16 }}><CategoryDonut data={s.expenseCategories} /><CategoryLegend data={s.expenseCategories} /></div> : <EmptyState title="No expenses in this period" />}</Card>
            </div>
          )}

          {(tab === 'income' || tab === 'expense') && (() => {
            const cats = tab === 'income' ? s.incomeCategories : s.expenseCategories;
            const total = tab === 'income' ? s.totals.totalIncome : s.totals.totalExpense;
            return (
              <div className="grid grid-main">
                <Card title={tab === 'income' ? 'Income over time' : 'Spending over time'} bodyClass="chart-box">
                  <SpendingLineChart data={s.trend} dataKey={tab} name={tab === 'income' ? 'Income' : 'Spending'} color={tab === 'income' ? '#059669' : undefined} />
                </Card>
                <Card title={`${tab === 'income' ? 'Income' : 'Expenses'} by category`}>
                  {cats.length ? <div className="stack" style={{ gap: 16 }}><CategoryDonut data={cats} /><CategoryLegend data={cats} limit={12} /></div> : <EmptyState title={`No ${tab} in this period`} />}
                  {cats.length > 0 && <p className="muted num" style={{ marginTop: 12, fontSize: 12 }}>Total {money(total)}</p>}
                </Card>
              </div>
            );
          })()}

          {tab !== 'income' && (
            <Card title="Largest expenses" bodyClass="">
              {s.largestExpenses.length ? (
                <div className="list" style={{ paddingTop: 8 }}>
                  {s.largestExpenses.map((t) => (
                    <div className="list-item" key={t._id}>
                      <div className="grow"><div className="title">{t.title}</div><div className="meta">{t.category} · {formatDate(t.date)}</div></div>
                      <div className="num" style={{ fontWeight: 600 }}>{money(t.amount)}</div>
                    </div>
                  ))}
                </div>
              ) : <EmptyState title="No expenses in this period" />}
            </Card>
          )}
        </div>
      )}
    </>
  );
}
