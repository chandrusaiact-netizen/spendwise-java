import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, Info, Sparkles, Flame, Award, Lock, BarChart3, ArrowRight } from 'lucide-react';
import { aiApi, dashboardApi, progressApi } from '../services/api.js';
import { Card, EmptyState, ErrorState, ProgressBar, Skeleton } from '../components/ui.jsx';
import { CategoryDonut, CategoryLegend } from '../components/charts.jsx';
import { money } from '../utils/format.js';

const KIND = {
  positive: [CheckCircle2, 'tone-pos'],
  negative: [AlertTriangle, 'tone-neg'],
  warning: [AlertTriangle, 'tone-warn'],
  neutral: [Info, 'tone-info'],
};

function WeekCompare({ week }) {
  const max = Math.max(week.expenses, week.lastWeekExpenses, 1);
  const rows = [
    ['This week (so far)', week.expenses, 'var(--accent)'],
    ['Last week', week.lastWeekExpenses, 'var(--border-strong)'],
  ];
  return (
    <div className="stack" style={{ gap: 14 }}>
      {rows.map(([label, v, color]) => (
        <div key={label}>
          <div className="row between" style={{ fontSize: 13, marginBottom: 6 }}>
            <span className="text-2">{label}</span>
            <span className="num" style={{ fontWeight: 600 }}>{money(v)}</span>
          </div>
          <div className="progress lg">
            <span style={{ width: `${(v / max) * 100}%`, background: color }} />
          </div>
        </div>
      ))}
    </div>
  );
}

export default function Insights() {
  const [state, setState] = useState({ loading: true });

  async function load() {
    setState({ loading: true });
    try {
      const [ins, prog, charts] = await Promise.all([aiApi.insights(), progressApi.get(), dashboardApi.charts({ period: 'month' })]);
      setState({ insights: ins.data, progress: prog.data, categories: charts.data.expenseCategories });
    } catch (e) {
      setState({ error: e?.response?.data?.error?.message || 'Could not load your insights.' });
    }
  }
  useEffect(() => {
    load();
  }, []);

  const { loading, error, insights, progress: p, categories } = state;

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Insights</h1>
          <p>What your spending says, in plain language. Calculated from your actual transactions.</p>
        </div>
        <div className="page-actions">
          <Link to="/reports" className="btn btn-secondary">
            <BarChart3 size={16} /> Full reports
          </Link>
          <Link to="/assistant" className="btn btn-primary">
            <Sparkles size={16} /> Ask AI
          </Link>
        </div>
      </div>

      {error ? (
        <Card>
          <ErrorState message={error} onRetry={load} />
        </Card>
      ) : loading ? (
        <div className="stack">
          <div className="grid grid-3">{[1, 2, 3].map((i) => <Skeleton key={i} h={130} style={{ borderRadius: 20 }} />)}</div>
          <Skeleton h={280} style={{ borderRadius: 20 }} />
        </div>
      ) : (
        <div className="stack">
          <div className="grid grid-3">
            {insights.insights.map((ins, i) => {
              const [I, tone] = KIND[ins.kind] || KIND.neutral;
              return (
                <div className="insight-card" key={i} style={{ animation: `rise .5s ${i * 0.05}s var(--ease-out) both` }}>
                  <span className={`stat-icon ${tone}`}>
                    <I size={18} />
                  </span>
                  <div className="t">{ins.title}</div>
                  <div className="m">{ins.message}</div>
                </div>
              );
            })}
          </div>

          <div className="grid grid-main">
            <Card title="Where your money went" subtitle="This month">
              {categories?.length ? (
                <div className="grid grid-2" style={{ alignItems: 'center' }}>
                  <CategoryDonut data={categories} />
                  <CategoryLegend data={categories} limit={6} />
                </div>
              ) : (
                <EmptyState title="No expenses this month yet" />
              )}
            </Card>
            <Card title="Week vs last week" subtitle="Total spending">
              <WeekCompare week={p.week} />
              <div className="divider" />
              <div className="streak">
                <span className="flame" style={{ width: 44, height: 44, borderRadius: 14 }}>
                  <Flame size={22} />
                </span>
                <div>
                  <div style={{ fontWeight: 600 }}>
                    {p.streak.current}-day streak <span className="muted" style={{ fontWeight: 400 }}>· best {p.streak.best}</span>
                  </div>
                  <div className="muted" style={{ fontSize: 12 }}>{p.streak.dailyLimit ? `Days spending ≤ ${money(p.streak.dailyLimit)}` : 'Start recording to build a streak'}</div>
                </div>
              </div>
            </Card>
          </div>

          <Card
            title={
              <span className="row">
                <Award size={18} /> Achievements
              </span>
            }
            subtitle={`${p.earnedBadges} of ${p.badges.length} earned`}
          >
            <div className="badges">
              {p.badges.map((b) => (
                <div key={b.id} className={`badge-tile ${b.earned ? 'earned' : ''}`} title={b.description}>
                  <div className="badge-medal">{b.earned ? <Award size={26} /> : <Lock size={20} />}</div>
                  <div className="bt">{b.title}</div>
                  <div className="bd">{b.description}</div>
                  {!b.earned && b.progress != null && (
                    <div style={{ width: '100%' }}>
                      <ProgressBar value={b.progress} tone="gold" />
                    </div>
                  )}
                </div>
              ))}
            </div>
          </Card>

          <Link to="/assistant" className="motivation" style={{ textDecoration: 'none', color: 'inherit' }}>
            <span className="mi" style={{ background: 'var(--brand-grad)' }}>
              <Sparkles size={22} />
            </span>
            <div style={{ flex: 1 }}>
              <div className="mt">Want to dig deeper?</div>
              <div className="muted" style={{ fontSize: 13 }}>Ask “How can I save more?” or “Show my biggest expenses”.</div>
            </div>
            <ArrowRight size={18} className="muted" />
          </Link>
          <p className="muted" style={{ fontSize: 12 }}>{insights.disclaimer}</p>
        </div>
      )}
    </>
  );
}
