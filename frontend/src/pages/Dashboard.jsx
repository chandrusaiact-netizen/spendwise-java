import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowDownLeft, ArrowUpRight, PiggyBank, Plus, ScanLine, Sparkles, BarChart3, Flame, Target, Wallet, ArrowRight,
  Trophy, CalendarClock, FileUp, Radio, TrendingUp, TrendingDown, Coins,
} from 'lucide-react';
import { dashboardApi, goalsApi, progressApi } from '../services/api.js';
import { Card, EmptyState, ErrorState, ProgressBar, Skeleton } from '../components/ui.jsx';
import PeriodFilter, { periodParams } from '../components/PeriodFilter.jsx';
import TransactionForm from '../components/TransactionForm.jsx';
import UpcomingPayments from '../components/UpcomingPayments.jsx';
import ReceiptScanner from '../components/ReceiptScanner.jsx';
import { IncomeExpenseChart } from '../components/charts.jsx';
import { AnimatedMoney, ProgressRing } from '../components/motion.jsx';
import { CategoryIcon } from '../utils/categories.jsx';
import { formatDate, money, pct, signedMoney } from '../utils/format.js';
import { useLive, useOnLive } from '../context/LiveContext.jsx';
import { useAuth } from '../context/AuthContext.jsx';

function greeting() {
  const h = new Date().getHours();
  return h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening';
}

function Hero({ p }) {
  if (!p) return <Skeleton h={250} style={{ borderRadius: 28 }} />;
  const m = p.month;
  const hasTarget = m.target != null;
  return (
    <section className="hero" aria-label="Savings this month">
      <div style={{ position: 'relative' }}>
        <div className="eyebrow">Saved in {m.label}</div>
        <div className="hero-amount">
          <AnimatedMoney value={m.savings} />
        </div>
        <p className="hero-msg">
          {m.savings > 0
            ? hasTarget && m.savings >= m.target
              ? 'Target smashed. Every extra rupee now is a bonus.'
              : 'You’re building a better financial future.'
            : m.income > 0
              ? 'Spending is ahead of income this month. A few small cuts can turn this around.'
              : 'Add this month’s income to start tracking your savings.'}
        </p>
        <div className="hero-stats">
          <div>
            <div className="k">Monthly target</div>
            <div className="v num">{hasTarget ? money(m.target) : <Link to="/settings" style={{ color: '#fff', textDecoration: 'underline' }}>Set one</Link>}</div>
          </div>
          <div>
            <div className="k">Put into goals</div>
            <div className="v num">{money(p.totalContributed)}</div>
          </div>
          <div>
            <div className="k">Days left</div>
            <div className="v num">{m.daysLeft}</div>
          </div>
        </div>
        {hasTarget && (
          <div className="hero-bar">
            <div className="progress lg" style={{ background: 'rgba(255,255,255,.2)' }}>
              <span style={{ width: `${m.targetProgress}%`, background: 'linear-gradient(90deg,#ffe29a,#f5a524)' }} />
            </div>
            <div style={{ fontSize: 12, marginTop: 6, opacity: 0.8 }}>{Math.round(m.targetProgress)}% of your monthly target</div>
          </div>
        )}
      </div>
      {hasTarget && <ProgressRing value={m.targetProgress} />}
    </section>
  );
}

function QuickActions({ onIncome, onExpense, onScan }) {
  const navigate = useNavigate();
  const items = [
    { label: 'Add Income', icon: ArrowDownLeft, tone: 'tone-pos', onClick: onIncome },
    { label: 'Add Expense', icon: ArrowUpRight, tone: 'tone-accent', onClick: onExpense },
    { label: 'Add Savings', icon: PiggyBank, tone: 'tone-gold', onClick: () => navigate('/goals?contribute=1') },
    { label: 'Scan Receipt', icon: ScanLine, tone: 'tone-info', onClick: onScan },
  ];
  return (
    <div className="quick-actions">
      {items.map(({ label, icon: Icon, tone, onClick }) => (
        <button key={label} className="qa" onClick={onClick}>
          <span className={`qi ${tone}`}>
            <Icon size={19} />
          </span>
          {label}
        </button>
      ))}
      <button className="qa ai" onClick={() => navigate('/assistant')}>
        <span className="qi">
          <Sparkles size={19} />
        </span>
        Ask AI
      </button>
    </div>
  );
}

function Habits({ p }) {
  if (!p) return <Skeleton h={160} />;
  const { streak, challenge, today } = p;
  return (
    <div className="grid grid-2">
      <div className="card card-body">
        <div className="streak">
          <span className="flame">
            <Flame size={26} />
          </span>
          <div style={{ flex: 1 }}>
            <div className="row" style={{ gap: 8, alignItems: 'baseline' }}>
              <span className="n num">{streak.current}</span>
              <span style={{ fontWeight: 600 }}>day{streak.current === 1 ? '' : 's'} of smart spending</span>
            </div>
            <div className="muted" style={{ fontSize: 12 }}>
              {streak.dailyLimit
                ? `Spend up to ${money(streak.dailyLimit)} a day${streak.basis === 'target' ? ' to stay on target' : ' (your 30-day average)'} · Best: ${streak.best}`
                : 'Add a few days of transactions to start a streak.'}
            </div>
          </div>
        </div>
        <div className="week-dots" aria-hidden="true">
          {Array.from({ length: 7 }, (_, i) => (
            <span key={i} className={i < Math.min(7, streak.current) ? 'on' : ''} />
          ))}
        </div>
        {today.limit != null && (
          <div className="row between" style={{ marginTop: 14, fontSize: 13 }}>
            <span className="text-2">Spent today</span>
            <span className={`num ${today.within ? 'pos' : 'neg'}`} style={{ fontWeight: 600 }}>
              {money(today.spent)} <span className="muted">/ {money(today.limit)}</span>
            </span>
          </div>
        )}
      </div>

      <div className="card card-body">
        <div className="row between" style={{ marginBottom: 10 }}>
          <div className="row">
            <span className="stat-icon tone-gold">
              <Trophy size={18} />
            </span>
            <div>
              <div className="eyebrow">Weekly challenge</div>
              <div style={{ fontFamily: 'var(--font-display)', fontWeight: 600, fontSize: 16 }}>{challenge ? challenge.title : 'Your first challenge is coming'}</div>
            </div>
          </div>
          {challenge && (
            <span className={`badge ${challenge.status === 'missed' ? 'neg' : challenge.status === 'completed' ? 'gold' : 'pos'}`}>
              {challenge.status === 'missed' ? 'Over limit' : challenge.status === 'completed' ? 'Completed' : `${challenge.daysRemaining}d left`}
            </span>
          )}
        </div>
        {challenge ? (
          <>
            <p className="muted" style={{ fontSize: 13, marginBottom: 12 }}>
              {challenge.description}
            </p>
            <ProgressBar value={challenge.progress} tone={challenge.status === 'missed' ? 'danger' : challenge.progress >= 85 ? 'warn' : undefined} />
            <div className="row between num" style={{ fontSize: 12, marginTop: 6 }}>
              <span className="text-2">{money(challenge.spent)} spent</span>
              <span className="muted">{challenge.status === 'missed' ? 'Try again next week' : `${money(Math.max(0, challenge.limit - challenge.spent))} left`}</span>
            </div>
          </>
        ) : (
          <p className="muted" style={{ fontSize: 13 }}>
            Once you’ve recorded a full week of spending, we’ll set a challenge to beat it.
          </p>
        )}
      </div>
    </div>
  );
}

function OverviewTile({ label, icon: Icon, tone, value, change, invert, loading }) {
  const good = change == null ? null : invert ? change <= 0 : change >= 0;
  return (
    <div className="overview-tile">
      <div className="k">
        <span className={`stat-icon ${tone}`} style={{ width: 28, height: 28, borderRadius: 9 }}>
          <Icon size={15} />
        </span>
        {label}
      </div>
      {loading ? <Skeleton h={28} w="70%" style={{ marginTop: 8 }} /> : <div className={`v ${value < 0 ? 'neg' : ''}`}>{value == null ? '—' : money(value)}</div>}
      {change != null && !loading && (
        <span className={`badge ${good ? 'pos' : 'neg'}`} style={{ marginTop: 6 }}>
          {change >= 0 ? <TrendingUp size={12} /> : <TrendingDown size={12} />}
          {pct(change)}
        </span>
      )}
    </div>
  );
}

export default function Dashboard() {
  const { user } = useAuth();
  const { status: live } = useLive();
  const [period, setPeriod] = useState({ period: 'month' });
  const [data, setData] = useState({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [progress, setProgress] = useState(null);
  const [goals, setGoals] = useState(null);
  const [txInitial, setTxInitial] = useState(null);
  const [scanOpen, setScanOpen] = useState(false);

  const load = useCallback(async (quiet) => {
    if (period.period === 'custom' && (!period.from || !period.to)) return;
    if (quiet !== true) setLoading(true);
    setError('');
    try {
      const p = periodParams(period);
      const [summary, charts, recent] = await Promise.all([dashboardApi.summary(p), dashboardApi.charts(p), dashboardApi.recent({ ...p, limit: 6 })]);
      setData({ summary: summary.data, charts: charts.data, recent: recent.data });
    } catch (e) {
      setError(e?.response?.data?.error?.message || 'Could not load your dashboard.');
    } finally {
      setLoading(false);
    }
  }, [period]);

  const loadProgress = useCallback(async () => {
    const [p, g] = await Promise.allSettled([progressApi.get(), goalsApi.list()]);
    if (p.status === 'fulfilled') setProgress(p.value.data);
    setGoals(g.status === 'fulfilled' ? g.value.data : []);
  }, []);

  useEffect(() => {
    load();
  }, [load]);
  useEffect(() => {
    loadProgress();
  }, [loadProgress]);

  useOnLive(() => {
    load(true);
    loadProgress();
  });

  const refreshAll = () => {
    load();
    loadProgress();
    window.dispatchEvent(new Event('data:changed'));
  };

  const s = data.summary;
  const isMonth = period.period === 'month';
  const empty = !loading && s && s.transactionCount === 0 && s.totalBalance === 0;

  return (
    <>
      <div className="page-header welcome">
        <div>
          <h1>
            {greeting()}, {user?.name?.split(' ')[0]}!
          </h1>
          <p>Ready to make every rupee count?</p>
        </div>
      </div>

      {error ? (
        <Card>
          <ErrorState message={error} onRetry={load} />
        </Card>
      ) : (
        <div className="stack">
          <Hero p={progress} />
          <QuickActions onIncome={() => setTxInitial({ type: 'income' })} onExpense={() => setTxInitial({ type: 'expense' })} onScan={() => setScanOpen(true)} />

          <div className="motivation statement-cta">
            <span className="mi">
              <FileUp size={22} />
            </span>
            <div style={{ flex: 1 }}>
              <div className="mt">Get advice from your bank statement</div>
              <div className="muted" style={{ fontSize: 13 }}>Add the file from your bank or Google Pay. SpendWise fills in your money in and out, then shows what to cut.</div>
            </div>
            <Link to="/import" className="btn btn-primary">Add bank statement</Link>
          </div>

          {progress && (
            <div className="motivation">
              <span className="mi">
                <Coins size={22} />
              </span>
              <div style={{ flex: 1 }}>
                <div className="mt">{progress.motivation.headline}</div>
                <div className="muted" style={{ fontSize: 13 }}>
                  {progress.earnedBadges} of {progress.badges.length} badges earned ·{' '}
                  <Link to="/insights">See your progress</Link>
                </div>
              </div>
            </div>
          )}

          {live && (
            <Link to="/live" className="live-strip">
              <Radio size={16} className={live.lastReceivedAt ? 'pos' : 'muted'} />
              <span>
                {live.lastReceivedAt
                  ? `Live updates on · ${live.lastPayment ? `Last: ${live.lastPayment}` : 'No payments yet'}`
                  : live.connected
                    ? 'Live updates: waiting for the first message from your iPhone'
                    : 'Want payments to appear as soon as you pay? Turn on live updates'}
              </span>
              <ArrowRight size={15} className="muted" />
            </Link>
          )}

          {!empty && <UpcomingPayments />}

          {empty ? (
            <Card>
              <EmptyState
                icon={Wallet}
                title="Your savings story starts here"
                message="Add your bank statement above, or enter your income and a few expenses. Everything on this screen is calculated from what you record."
                action={
                  <button className="btn btn-primary" onClick={() => setTxInitial({ type: 'income' })}>
                    <Plus size={16} /> Add your first income
                  </button>
                }
              />
            </Card>
          ) : (
            <>
              <Habits p={progress} />

              <div>
                <div className="row between wrap" style={{ marginBottom: 14 }}>
                  <h2 style={{ fontSize: 19 }}>Overview</h2>
                  <PeriodFilter value={period} onChange={setPeriod} />
                </div>
                <div className="grid grid-4 keep-2">
                  <OverviewTile label="Income" icon={ArrowDownLeft} tone="tone-pos" value={s?.totalIncome} change={s?.change?.income} loading={loading} />
                  <OverviewTile label="Expenses" icon={ArrowUpRight} tone="tone-accent" value={s?.totalExpenses} change={s?.change?.expenses} invert loading={loading} />
                  <OverviewTile label="Savings" icon={PiggyBank} tone="tone-gold" value={s?.totalSavings} loading={loading} />
                  <OverviewTile
                    label={isMonth ? 'Left to spend' : 'Balance'}
                    icon={Wallet}
                    tone="tone-info"
                    value={isMonth ? progress?.month.remainingBudget : s?.totalBalance}
                    loading={loading || (isMonth && !progress)}
                  />
                </div>
              </div>

              <div className="grid grid-main">
                <Card title="Income vs expenses" subtitle={s?.range?.label} bodyClass="chart-box" action={<Link to="/reports" className="btn btn-ghost btn-sm"><BarChart3 size={14} /> Reports</Link>}>
                  {loading ? <Skeleton h="100%" /> : <IncomeExpenseChart data={data.charts?.trend || []} type={data.charts?.granularity === 'day' ? 'area' : 'bar'} />}
                </Card>
                <Card title="Your goals" action={<Link to="/goals" className="btn btn-ghost btn-sm">All <ArrowRight size={14} /></Link>}>
                  {!goals ? (
                    <Skeleton h={160} />
                  ) : goals.length ? (
                    <div className="stack" style={{ gap: 18 }}>
                      {goals.slice(0, 3).map((g) => (
                        <div key={g._id}>
                          <div className="row between" style={{ marginBottom: 6 }}>
                            <span style={{ fontWeight: 600 }}>{g.name}</span>
                            <span className="num gold" style={{ fontWeight: 700 }}>{Math.round(g.progress)}%</span>
                          </div>
                          <ProgressBar value={g.progress} tone="gold" />
                          <div className="muted num" style={{ fontSize: 12, marginTop: 5 }}>
                            {money(g.currentAmount)} of {money(g.targetAmount)}
                          </div>
                        </div>
                      ))}
                    </div>
                  ) : (
                    <EmptyState icon={Target} title="Save towards something" message="A phone, a trip, an emergency fund. Goals make saving feel real." action={<Link to="/goals" className="btn btn-primary btn-sm">Create a goal</Link>} />
                  )}
                </Card>
              </div>

              <Card title="Recent transactions" action={<Link to="/transactions" className="btn btn-ghost btn-sm">View all <ArrowRight size={14} /></Link>} bodyClass="">
                {loading ? (
                  <div className="card-body stack" style={{ gap: 12 }}>
                    {[1, 2, 3, 4].map((i) => (
                      <Skeleton key={i} h={40} />
                    ))}
                  </div>
                ) : data.recent?.length ? (
                  <div className="list" style={{ paddingTop: 8 }}>
                    {data.recent.map((t) => (
                      <div className="list-item" key={t._id}>
                        <CategoryIcon name={t.category} />
                        <div className="grow">
                          <div className="title">{t.title}</div>
                          <div className="meta">
                            {t.category} · {formatDate(t.date)}
                          </div>
                        </div>
                        <div className={`amount ${t.type}`}>{signedMoney(t.amount, t.type)}</div>
                      </div>
                    ))}
                  </div>
                ) : (
                  <EmptyState icon={CalendarClock} title="No transactions in this period" />
                )}
              </Card>
            </>
          )}
        </div>
      )}

      <TransactionForm open={!!txInitial} initial={txInitial} onClose={() => setTxInitial(null)} onSaved={refreshAll} />
      <ReceiptScanner open={scanOpen} onClose={() => setScanOpen(false)} onSaved={refreshAll} />
    </>
  );
}
