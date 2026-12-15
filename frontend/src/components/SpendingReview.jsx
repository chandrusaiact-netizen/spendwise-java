import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, ArrowRight, CheckCircle2, FileUp, Info } from 'lucide-react';
import { aiApi, parseError } from '../services/api.js';
import { useOnLive } from '../context/LiveContext.jsx';
import { Card, EmptyState, ErrorState, Skeleton } from './ui.jsx';
import { CategoryLegend } from './charts.jsx';
import { formatDate, money } from '../utils/format.js';

const KIND = {
  positive: [CheckCircle2, 'tone-pos'],
  negative: [AlertTriangle, 'tone-neg'],
  warning: [AlertTriangle, 'tone-warn'],
  neutral: [Info, 'tone-info'],
};

/** Where each piece of advice can be acted on. */
const ACTION = {
  savings: ['/goals', 'Open goals'],
  reduce: ['/budgets', 'Set a budget'],
  recurring: ['/subscriptions', 'Open subscriptions'],
  sort: ['/transactions', 'Sort them'],
};

export function InsightCards({ items, actions = false }) {
  return (
    <div className="grid grid-3">
      {items.map((ins, i) => {
        const [I, tone] = KIND[ins.kind] || KIND.neutral;
        const action = actions && ACTION[ins.category];
        return (
          <div className="insight-card" key={i} style={{ animation: `rise .5s ${i * 0.05}s var(--ease-out) both` }}>
            <span className={`stat-icon ${tone}`}>
              <I size={18} />
            </span>
            <div className="t">{ins.title}</div>
            <div className="m">{ins.message}</div>
            {action && (
              <Link to={action[0]} className="row" style={{ gap: 4, marginTop: 'auto', fontSize: 13, fontWeight: 600 }}>
                {action[1]} <ArrowRight size={14} />
              </Link>
            )}
          </div>
        );
      })}
    </div>
  );
}

/** Advice for one statement (from/to), or for the latest 90 days that have transactions. */
export default function SpendingReview({ from, to }) {
  const [state, setState] = useState({ loading: true });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let live = true;
    setState({ loading: true });
    aiApi.review({ from, to }).then(
      ({ data }) => live && setState({ review: data }),
      (err) => live && setState({ error: parseError(err).message })
    );
    return () => {
      live = false;
    };
  }, [from, to, attempt]);

  useOnLive(() => aiApi.review({ from, to }).then(({ data }) => setState({ review: data }), () => {}));

  const { loading, error, review: r } = state;
  if (loading) return <Skeleton h={220} style={{ borderRadius: 20 }} />;
  if (error) return <Card><ErrorState message={error} onRetry={() => setAttempt((n) => n + 1)} /></Card>;
  if (!r.from) {
    return (
      <Card>
        <EmptyState
          icon={FileUp}
          title="Add your bank statement to get advice"
          message="SpendWise reads your money in and out, then shows where it went and what you could cut."
          action={<Link to="/import" className="btn btn-primary"><FileUp size={16} /> Add bank statement</Link>}
        />
      </Card>
    );
  }

  return (
    <section className="stack" aria-label="Advice from your transactions">
      <div>
        <h2 style={{ fontSize: 19 }}>Advice from your transactions</h2>
        <p className="muted" style={{ fontSize: 13, marginTop: 4 }}>{formatDate(r.from)} to {formatDate(r.to)}</p>
      </div>
      <div className="review-totals">
        {[['Money in', r.totals.totalIncome], ['Money out', r.totals.totalExpense], ['Left over', r.totals.netSavings]].map(([label, value]) => (
          <div className="overview-tile" key={label}>
            <div className="k">{label}</div>
            <div className={`v ${value < 0 ? 'neg' : ''}`}>{money(value)}</div>
          </div>
        ))}
      </div>
      {r.advice.length > 0 && <InsightCards items={r.advice} actions />}
      {r.categories.length > 0 && (
        <div className="grid grid-2">
          <Card title="Where it went">
            <CategoryLegend data={r.categories} limit={6} />
          </Card>
          <Card title="Who you paid most">
            <div className="stack" style={{ gap: 12 }}>
              {r.payees.map((p) => (
                <div className="row between" key={p.name}>
                  <span style={{ minWidth: 0, overflowWrap: 'anywhere' }}>
                    {p.name} <span className="muted" style={{ fontSize: 12 }}>· {p.count} payment{p.count === 1 ? '' : 's'}</span>
                  </span>
                  <span className="num" style={{ fontWeight: 600 }}>{money(p.total)}</span>
                </div>
              ))}
            </div>
          </Card>
        </div>
      )}
    </section>
  );
}
