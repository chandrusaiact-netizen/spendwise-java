import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Plus, Pencil, Trash2, Target, PlusCircle, CalendarDays, TrendingUp, Trophy } from 'lucide-react';
import { AnimatedMoney, Celebration, ProgressRing } from '../components/motion.jsx';
import { goalsApi, parseError } from '../services/api.js';
import { useAsync } from '../hooks/useAsync.js';
import { Button, Card, ConfirmDialog, EmptyState, ErrorState, Field, Modal, ProgressBar, Skeleton } from '../components/ui.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { formatDate, money, toInputDate } from '../utils/format.js';

const STATUS = {
  completed: ['Completed', 'pos'],
  on_track: ['On track', 'pos'],
  behind: ['Behind schedule', 'warn'],
  in_progress: ['In progress', 'info'],
  no_history: ['Just started', ''],
};

const MILESTONES = [
  [25, 'Great Start!'],
  [50, 'Halfway There!'],
  [75, 'Almost There!'],
  [100, 'Goal Achieved!'],
];
const milestoneLabel = (p) => [...MILESTONES].reverse().find(([m]) => p >= m)?.[1];

export default function Goals() {
  const { data, loading, error, reload } = useAsync(() => goalsApi.list(), []);
  const [params, setParams] = useSearchParams();
  const [form, setForm] = useState(null);
  const [contributing, setContributing] = useState(null);
  const [deleting, setDeleting] = useState(null);
  const [busy, setBusy] = useState(false);
  const [celebration, setCelebration] = useState(null);
  const toast = useToast();
  const changed = () => {
    reload();
    window.dispatchEvent(new Event('data:changed'));
  };
  const goals = data?.data || [];
  const active = goals.filter((g) => g.status !== 'completed');
  const saved = goals.reduce((s, g) => s + g.currentAmount, 0);
  const target = goals.reduce((s, g) => s + g.targetAmount, 0);

  // "Add Savings" from the dashboard opens the contribution form for the first active goal.
  useEffect(() => {
    if (params.get('contribute') !== '1' || !data) return;
    setParams({}, { replace: true });
    if (active.length) setContributing(active[0]);
    else setForm({});
  }, [params, data]); // eslint-disable-line react-hooks/exhaustive-deps

  /** After a contribution, celebrate the highest milestone it crossed (real amounts only). */
  function onContributed(goal, amount) {
    const before = (goal.currentAmount / goal.targetAmount) * 100;
    const after = ((goal.currentAmount + amount) / goal.targetAmount) * 100;
    const crossed = MILESTONES.filter(([m]) => before < m && after >= m).pop();
    if (crossed) {
      const [m, title] = crossed;
      setCelebration({
        title,
        message: m === 100 ? `You saved the full ${money(goal.targetAmount)} for "${goal.name}". That took real discipline.` : `"${goal.name}" is now ${m}% funded. Keep the momentum going.`,
      });
    }
    changed();
  }

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Savings goals</h1>
          <p>Every contribution brings something meaningful closer.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setForm({})}>
          <Plus size={16} /> New goal
        </button>
      </div>

      {error ? (
        <Card>
          <ErrorState message={error} onRetry={reload} />
        </Card>
      ) : loading && !data ? (
        <div className="grid grid-2">
          {[1, 2].map((i) => (
            <Skeleton key={i} h={300} style={{ borderRadius: 20 }} />
          ))}
        </div>
      ) : !goals.length ? (
        <Card>
          <EmptyState
            icon={Target}
            title="What are you saving for?"
            message="A new phone, a laptop, a bike, a trip or an emergency fund. Give your savings a purpose."
            action={
              <button className="btn btn-primary" onClick={() => setForm({})}>
                <Plus size={16} /> Create your first goal
              </button>
            }
          />
        </Card>
      ) : (
        <div className="stack">
          <section className="hero" style={{ gridTemplateColumns: '1fr auto' }}>
            <div style={{ position: 'relative' }}>
              <div className="eyebrow">Saved across {goals.length} goal{goals.length === 1 ? '' : 's'}</div>
              <div className="hero-amount">
                <AnimatedMoney value={saved} />
              </div>
              <p className="hero-msg">
                {money(Math.max(0, target - saved))} to go of {money(target)}. {goals.length - active.length > 0 ? `${goals.length - active.length} goal${goals.length - active.length === 1 ? '' : 's'} completed.` : ''}
              </p>
            </div>
            <ProgressRing value={target ? (saved / target) * 100 : 0} label="overall" />
          </section>

          <div className="grid grid-2">
            {goals.map((g) => {
              const [label, tone] = STATUS[g.status] || STATUS.in_progress;
              const done = g.progress >= 100;
              const ms = milestoneLabel(g.progress);
              return (
                <div className={`card card-body stack goal-card ${done ? 'complete' : ''}`} key={g._id} style={{ gap: 16 }}>
                  <div className="row">
                    <span className={`stat-icon ${done ? 'tone-gold' : 'tone-accent'}`}>{done ? <Trophy size={18} /> : <Target size={18} />}</span>
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div style={{ fontFamily: 'var(--font-display)', fontWeight: 600, fontSize: 17, letterSpacing: '-0.02em' }}>{g.name}</div>
                      <div className="row" style={{ gap: 6, marginTop: 2 }}>
                        <span className={`badge ${tone}`}>{label}</span>
                        {ms && !done && <span className="badge gold">{ms}</span>}
                      </div>
                    </div>
                    <button className="icon-btn sm" onClick={() => setForm(g)} aria-label={`Edit ${g.name}`}>
                      <Pencil size={15} />
                    </button>
                    <button className="icon-btn sm danger" onClick={() => setDeleting(g)} aria-label={`Delete ${g.name}`}>
                      <Trash2 size={15} />
                    </button>
                  </div>
                  {g.description && <p className="text-2" style={{ fontSize: 13 }}>{g.description}</p>}
                  <div>
                    <div className="row between" style={{ marginBottom: 10, alignItems: 'baseline' }}>
                      <span className="display-num" style={{ fontSize: 28 }}>{money(g.currentAmount)}</span>
                      <span className="display-num gold" style={{ fontSize: 22 }}>{Math.round(g.progress)}%</span>
                    </div>
                    <ProgressBar value={g.progress} tone="gold" />
                    <div className="milestones" aria-hidden="true">
                      {[0, 25, 50, 75, 100].map((m) => (
                        <span key={m} className={g.progress >= m && m > 0 ? 'hit' : ''}>
                          {m}%
                        </span>
                      ))}
                    </div>
                  </div>
                  <div className="grid grid-2" style={{ gap: 12, fontSize: 13 }}>
                    <div>
                      <div className="muted">Target</div>
                      <div className="num" style={{ fontWeight: 600 }}>{money(g.targetAmount)}</div>
                    </div>
                    <div>
                      <div className="muted">Remaining</div>
                      <div className="num" style={{ fontWeight: 600 }}>{money(g.remaining)}</div>
                    </div>
                    <div>
                      <div className="muted row" style={{ gap: 4 }}>
                        <CalendarDays size={13} /> Target date
                      </div>
                      <div style={{ fontWeight: 600 }}>{g.targetDate ? formatDate(g.targetDate) : 'Not set'}</div>
                    </div>
                    <div>
                      <div className="muted row" style={{ gap: 4 }}>
                        <TrendingUp size={13} /> Expected
                      </div>
                      <div style={{ fontWeight: 600 }}>
                        {done ? 'Done 🎉' : g.projectedDate ? formatDate(g.projectedDate, { month: 'short', year: 'numeric' }) : 'Needs more history'}
                      </div>
                    </div>
                    {g.monthlyRequired != null && !done && (
                      <div>
                        <div className="muted">Needed per month</div>
                        <div className="num" style={{ fontWeight: 600 }}>{money(g.monthlyRequired)}</div>
                      </div>
                    )}
                    {g.monthlyAverage != null && (
                      <div>
                        <div className="muted">Your average / month</div>
                        <div className="num" style={{ fontWeight: 600 }}>{money(g.monthlyAverage)}</div>
                      </div>
                    )}
                  </div>
                  {!done && (
                    <button className="btn btn-primary" onClick={() => setContributing(g)}>
                      <PlusCircle size={16} /> Add savings
                    </button>
                  )}
                  {g.contributions?.length > 0 && (
                    <details>
                      <summary className="muted" style={{ cursor: 'pointer', fontSize: 13 }}>
                        Recent contributions ({g.contributions.length})
                      </summary>
                      <div className="stack" style={{ gap: 6, marginTop: 8 }}>
                        {g.contributions.map((c) => (
                          <div className="row between" key={c._id} style={{ fontSize: 13 }}>
                            <span className="text-2">
                              {formatDate(c.contributionDate)}
                              {c.note ? ` · ${c.note}` : ''}
                            </span>
                            <span className="num pos">+{money(c.amount)}</span>
                          </div>
                        ))}
                      </div>
                    </details>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}

      <GoalForm initial={form} onClose={() => setForm(null)} onSaved={changed} />
      <ContributionForm goal={contributing} goals={active} onPick={setContributing} onClose={() => setContributing(null)} onSaved={onContributed} />
      <Celebration open={!!celebration} title={celebration?.title} message={celebration?.message} onClose={() => setCelebration(null)} />
      <ConfirmDialog
        open={!!deleting}
        loading={busy}
        title="Delete goal?"
        message={deleting ? `Delete "${deleting.name}" and its contribution history? This cannot be undone.` : ''}
        onConfirm={async () => {
          setBusy(true);
          try {
            await goalsApi.remove(deleting._id);
            toast.success('Goal deleted');
            setDeleting(null);
            changed();
          } catch (err) {
            toast.error(parseError(err).message);
          } finally {
            setBusy(false);
          }
        }}
        onClose={() => setDeleting(null)}
      />
    </>
  );
}

function GoalForm({ initial, onClose, onSaved }) {
  const toast = useToast();
  const editing = Boolean(initial?._id);
  const [f, setF] = useState({});
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  useEffect(() => {
    if (!initial) return;
    setErrors({});
    setError('');
    setF({ name: initial.name || '', targetAmount: initial.targetAmount ? String(initial.targetAmount) : '', currentAmount: initial.currentAmount != null ? String(initial.currentAmount) : '', targetDate: initial.targetDate ? toInputDate(initial.targetDate) : '', description: initial.description || '' });
  }, [initial]);

  async function submit(e) {
    e.preventDefault();
    const v = {};
    if (!f.name.trim()) v.name = 'Give your goal a name';
    if (!f.targetAmount || Number(f.targetAmount) <= 0) v.targetAmount = 'Enter a target amount';
    if (f.currentAmount && Number(f.currentAmount) < 0) v.currentAmount = 'Cannot be negative';
    setErrors(v);
    if (Object.keys(v).length) return;
    setSaving(true);
    try {
      const body = { name: f.name, targetAmount: Number(f.targetAmount), targetDate: f.targetDate || null, description: f.description };
      if (!editing) body.currentAmount = Number(f.currentAmount || 0);
      if (editing) await goalsApi.update(initial._id, body);
      else await goalsApi.create(body);
      toast.success(editing ? 'Goal updated' : 'Goal created');
      onSaved();
      onClose();
    } catch (err) {
      const p = parseError(err);
      setErrors(p.fields);
      setError(p.message);
    } finally {
      setSaving(false);
    }
  }
  const set = (k) => (e) => setF((x) => ({ ...x, [k]: e.target.value }));
  return (
    <Modal open={!!initial} onClose={onClose} title={editing ? 'Edit goal' : 'New savings goal'}
      footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><Button type="submit" form="goal-form" loading={saving}>{editing ? 'Save' : 'Create goal'}</Button></>}>
      <form id="goal-form" className="form-grid" onSubmit={submit} noValidate>
        {error && <div className="alert alert-error span-2">{error}</div>}
        <Field label="Goal name" error={errors.name} htmlFor="g-name" className="span-2"><input id="g-name" className={`input ${errors.name ? 'invalid' : ''}`} value={f.name || ''} onChange={set('name')} placeholder="e.g. New laptop" maxLength={80} /></Field>
        <Field label="Target amount" error={errors.targetAmount} htmlFor="g-target"><div className="input-prefix"><span>₹</span><input id="g-target" type="number" min="1" className={`input num ${errors.targetAmount ? 'invalid' : ''}`} value={f.targetAmount || ''} onChange={set('targetAmount')} /></div></Field>
        {!editing && <Field label="Already saved" error={errors.currentAmount} htmlFor="g-current"><div className="input-prefix"><span>₹</span><input id="g-current" type="number" min="0" className="input num" value={f.currentAmount || ''} onChange={set('currentAmount')} placeholder="0" /></div></Field>}
        <Field label="Target date (optional)" htmlFor="g-date"><input id="g-date" type="date" className="input" value={f.targetDate || ''} min={toInputDate()} onChange={set('targetDate')} /></Field>
        <Field label="Description (optional)" htmlFor="g-desc" className="span-2"><textarea id="g-desc" className="textarea" rows={2} maxLength={300} value={f.description || ''} onChange={set('description')} /></Field>
      </form>
    </Modal>
  );
}

function ContributionForm({ goal, goals = [], onPick, onClose, onSaved }) {
  const toast = useToast();
  const [f, setF] = useState({ amount: '', contributionDate: toInputDate(), note: '' });
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  useEffect(() => { if (goal) { setF((x) => ({ amount: x.amount && goal ? x.amount : '', contributionDate: toInputDate(), note: '' })); setError(''); } }, [goal]);
  async function submit(e) {
    e.preventDefault();
    if (!f.amount || Number(f.amount) <= 0) return setError('Enter an amount greater than 0');
    setSaving(true);
    try {
      await goalsApi.contribute(goal._id, { ...f, amount: Number(f.amount) });
      toast.success(`Added ${money(f.amount)} to ${goal.name}`);
      onSaved(goal, Number(f.amount));
      onClose();
    } catch (err) {
      setError(parseError(err).message);
    } finally {
      setSaving(false);
    }
  }
  return (
    <Modal open={!!goal} onClose={onClose} title="Add savings" size="sm"
      footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><Button type="submit" form="contrib-form" loading={saving}>Save</Button></>}>
      <form id="contrib-form" className="stack" style={{ gap: 14 }} onSubmit={submit} noValidate>
        {error && <div className="alert alert-error">{error}</div>}
        {goals.length > 1 && (
          <Field label="Goal" htmlFor="c-goal">
            <select id="c-goal" className="select" value={goal?._id || ''} onChange={(e) => onPick(goals.find((g) => g._id === e.target.value))}>
              {goals.map((g) => (
                <option key={g._id} value={g._id}>{g.name}</option>
              ))}
            </select>
          </Field>
        )}
        {goal && <p className="muted">{money(goal.remaining)} to go</p>}
        <Field label="Amount" htmlFor="c-amt"><div className="input-prefix"><span>₹</span><input id="c-amt" type="number" min="0" step="0.01" className="input amount-input num" autoFocus value={f.amount} onChange={(e) => setF({ ...f, amount: e.target.value })} /></div></Field>
        <div className="suggestions">
          {[100, 500, 1000, 2000].map((v) => (
            <button type="button" key={v} className={`chip ${Number(f.amount) === v ? 'active' : ''}`} onClick={() => setF({ ...f, amount: String(v) })}>{money(v)}</button>
          ))}
        </div>
        <Field label="Date" htmlFor="c-date"><input id="c-date" type="date" className="input" value={f.contributionDate} max={toInputDate()} onChange={(e) => setF({ ...f, contributionDate: e.target.value })} /></Field>
        <Field label="Note (optional)" htmlFor="c-note"><input id="c-note" className="input" maxLength={200} value={f.note} onChange={(e) => setF({ ...f, note: e.target.value })} /></Field>
      </form>
    </Modal>
  );
}
