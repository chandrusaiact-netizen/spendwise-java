import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, BellPlus, CalendarClock, EyeOff } from 'lucide-react';
import { dashboardApi, parseError, subscriptionsApi } from '../services/api.js';
import { useAsync } from '../hooks/useAsync.js';
import { useOnLive } from '../context/LiveContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { Card, EmptyState, ErrorState, Skeleton } from './ui.jsx';
import { CategoryIcon } from '../utils/categories.jsx';
import { formatDate, money } from '../utils/format.js';

const when = (d) => (d < 0 ? `Overdue by ${-d} day${d === -1 ? '' : 's'}` : d === 0 ? 'Today' : d === 1 ? 'Tomorrow' : `In ${d} days`);

/** Payments due in the next 30 days. foundOnly shows just the ones worked out from past payments. */
export default function UpcomingPayments({ foundOnly = false, onChanged }) {
  const { data, loading, error, reload } = useAsync(() => dashboardApi.upcoming({ days: 30 }), []);
  const [busy, setBusy] = useState(null);
  const toast = useToast();
  useOnLive(reload);

  async function track(p, status) {
    setBusy(p.name);
    try {
      await subscriptionsApi.create({ name: p.name.slice(0, 80), amount: p.amount, billingCycle: 'monthly', category: p.category, nextPaymentDate: p.date, startDate: p.lastPaid, status });
      toast.success(status === 'active' ? `You'll get a reminder before ${p.name} is due` : `${p.name} won't be shown as upcoming`);
      await reload();
      onChanged?.();
    } catch (err) {
      toast.error(parseError(err).message);
    } finally {
      setBusy(null);
    }
  }

  const items = (data?.data.items || []).filter((p) => !foundOnly || !p.subscriptionId);
  if (foundOnly && !items.length) return null;
  const found = items.some((p) => !p.subscriptionId);

  return (
    <Card
      title={foundOnly ? 'Found in your transactions' : 'Upcoming payments'}
      subtitle={foundOnly ? 'These repeat every month. Add a reminder for the ones you want to track.' : data && items.length ? `${money(data.data.total)} expected in the next 30 days` : 'Next 30 days'}
      action={foundOnly ? undefined : <Link to="/subscriptions" className="btn btn-ghost btn-sm">All <ArrowRight size={14} /></Link>}
    >
      {error ? (
        <ErrorState message={error} onRetry={reload} />
      ) : loading && !data ? (
        <Skeleton h={120} />
      ) : !items.length ? (
        <EmptyState icon={CalendarClock} title="Nothing expected yet" message="SpendWise finds payments that repeat every month. It needs a bank statement covering at least two months." />
      ) : (
        <>
          <div className="upcoming">
            {items.map((p) => (
              <div className="upcoming-row" key={p.subscriptionId || p.name}>
                <CategoryIcon name={p.category} />
                <div className="who">
                  <b>{p.name}</b>
                  <div className="muted">{p.subscriptionId ? 'Reminder on' : `Paid ${p.timesSeen} months in a row, last on ${formatDate(p.lastPaid)}`}</div>
                </div>
                <div className="due">
                  <b className="num">{money(p.amount)}</b>
                  <div className={p.daysUntil < 0 ? 'neg' : 'muted'}>{p.subscriptionId ? '' : 'Around '}{formatDate(p.date)} · {when(p.daysUntil)}</div>
                </div>
                {!p.subscriptionId && (
                  <div className="acts">
                    <button className="btn btn-secondary btn-sm" disabled={busy === p.name} onClick={() => track(p, 'active')}><BellPlus size={14} /> Remind me</button>
                    <button className="icon-btn sm" disabled={busy === p.name} aria-label={`Hide ${p.name}`} title="This isn't a monthly payment" onClick={() => track(p, 'cancelled')}><EyeOff size={15} /></button>
                  </div>
                )}
              </div>
            ))}
          </div>
          {found && <p className="muted" style={{ fontSize: 12, marginTop: 12 }}>Dates and amounts with “Around” are estimates from your past payments.</p>}
        </>
      )}
    </Card>
  );
}
