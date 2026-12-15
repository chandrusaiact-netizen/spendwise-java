import { useEffect, useState } from 'react';
import { Plus, Pencil, Trash2, CalendarClock, CheckCircle2, Pause, Play } from 'lucide-react';
import { parseError, subscriptionsApi } from '../services/api.js';
import { useAsync } from '../hooks/useAsync.js';
import { Button, Card, ConfirmDialog, EmptyState, ErrorState, Field, Loading, Modal } from '../components/ui.jsx';
import { useCategories } from '../context/CategoriesContext.jsx';
import { useOnLive } from '../context/LiveContext.jsx';
import UpcomingPayments from '../components/UpcomingPayments.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { CategoryIcon } from '../utils/categories.jsx';
import { formatDate, money, toInputDate } from '../utils/format.js';

const CYCLES = { weekly: 'Weekly', monthly: 'Monthly', quarterly: 'Quarterly', yearly: 'Yearly' };
const daysUntil = (d) => Math.round((new Date(new Date(d).toDateString()) - new Date(new Date().toDateString())) / 86400000);

export default function Subscriptions() {
  const { data, loading, error, reload } = useAsync(() => subscriptionsApi.list({ days: 30 }), []);
  const [form, setForm] = useState(null);
  const [deleting, setDeleting] = useState(null);
  const [busy, setBusy] = useState(null);
  const toast = useToast();
  useOnLive(reload);
  const changed = () => { reload(); window.dispatchEvent(new Event('data:changed')); };

  async function run(id, fn, msg) {
    setBusy(id);
    try {
      const r = await fn();
      toast.success(msg || r.message);
      changed();
    } catch (err) {
      toast.error(parseError(err).message);
    } finally {
      setBusy(null);
    }
  }

  const items = data?.data || [];
  const meta = data?.meta;

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Subscriptions</h1>
          <p>Track recurring payments. SpendWise only tracks them; no payments are made.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setForm({})}><Plus size={16} /> Add subscription</button>
      </div>

      {error ? (
        <Card><ErrorState message={error} onRetry={reload} /></Card>
      ) : loading && !data ? (
        <Loading />
      ) : (
        <div className="stack">
          <div className="grid grid-3">
            <div className="card stat-card"><span className="stat-label">Monthly recurring</span><div className="stat-value num">{money(meta?.monthlyTotal)}</div><span className="stat-foot">Weekly, quarterly and yearly plans converted to a monthly average</span></div>
            <div className="card stat-card"><span className="stat-label">Yearly cost</span><div className="stat-value num">{money(meta?.yearlyTotal)}</div></div>
            <div className="card stat-card"><span className="stat-label">Active subscriptions</span><div className="stat-value num">{meta?.activeCount ?? 0}</div><span className="stat-foot">{meta?.upcoming?.length || 0} due in the next 30 days</span></div>
          </div>

          <UpcomingPayments foundOnly onChanged={changed} />

          <div className="card">
            {!items.length ? (
              <EmptyState icon={CalendarClock} title="No subscriptions yet" message="Add Netflix, Spotify, rent, insurance or any other recurring payment to get reminders." action={<button className="btn btn-primary" onClick={() => setForm({})}><Plus size={16} /> Add subscription</button>} />
            ) : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr><th>Subscription</th><th className="hide-sm">Cycle</th><th>Next payment</th><th className="hide-sm">Status</th><th className="right">Amount</th><th className="right"><span className="sr-only">Actions</span></th></tr>
                  </thead>
                  <tbody>
                    {items.map((s) => {
                      const d = daysUntil(s.nextPaymentDate);
                      const active = s.status === 'active';
                      return (
                        <tr key={s._id} style={{ opacity: active ? 1 : 0.6 }}>
                          <td><div className="row"><CategoryIcon name={s.category} size={16} /><div><div style={{ fontWeight: 500 }}>{s.name}</div><div className="muted" style={{ fontSize: 12 }}>{s.category}</div></div></div></td>
                          <td className="hide-sm">{CYCLES[s.billingCycle]}</td>
                          <td>
                            <div className="num">{formatDate(s.nextPaymentDate)}</div>
                            {active && <div style={{ fontSize: 12 }} className={d < 0 ? 'neg' : d <= 3 ? '' : 'muted'}>{d < 0 ? `Overdue by ${-d}d` : d === 0 ? 'Due today' : `In ${d} day${d === 1 ? '' : 's'}`}</div>}
                          </td>
                          <td className="hide-sm"><span className={`badge ${active ? 'pos' : s.status === 'paused' ? 'warn' : ''}`} style={{ textTransform: 'capitalize' }}>{s.status}</span></td>
                          <td className="right num" style={{ fontWeight: 600 }}>{money(s.amount)}</td>
                          <td className="right">
                            <div className="row" style={{ justifyContent: 'flex-end', gap: 2 }}>
                              {active && <button className="btn btn-ghost btn-sm" disabled={busy === s._id} onClick={() => run(s._id, () => subscriptionsApi.markPaid(s._id))} title="Record this payment as an expense and move to the next due date"><CheckCircle2 size={15} /> <span className="desktop-only">Mark paid</span></button>}
                              <button className="icon-btn sm" aria-label={active ? 'Pause' : 'Resume'} onClick={() => run(s._id, () => subscriptionsApi.update(s._id, { status: active ? 'paused' : 'active' }), active ? 'Subscription paused' : 'Subscription resumed')}>{active ? <Pause size={15} /> : <Play size={15} />}</button>
                              <button className="icon-btn sm" aria-label={`Edit ${s.name}`} onClick={() => setForm(s)}><Pencil size={15} /></button>
                              <button className="icon-btn sm danger" aria-label={`Delete ${s.name}`} onClick={() => setDeleting(s)}><Trash2 size={15} /></button>
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      <SubscriptionForm initial={form} onClose={() => setForm(null)} onSaved={changed} />
      <ConfirmDialog open={!!deleting} loading={busy === deleting?._id} title="Delete subscription?" message={deleting ? `Stop tracking ${deleting.name}? Past expense transactions are kept.` : ''}
        onConfirm={async () => { await run(deleting._id, () => subscriptionsApi.remove(deleting._id), 'Subscription deleted'); setDeleting(null); }} onClose={() => setDeleting(null)} />
    </>
  );
}

function SubscriptionForm({ initial, onClose, onSaved }) {
  const { categories } = useCategories();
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
    setF({
      name: initial.name || '',
      amount: initial.amount ? String(initial.amount) : '',
      billingCycle: initial.billingCycle || 'monthly',
      category: initial.category || 'Entertainment',
      nextPaymentDate: toInputDate(initial.nextPaymentDate),
      startDate: toInputDate(initial.startDate),
      status: initial.status || 'active',
      description: initial.description || '',
    });
  }, [initial]);

  async function submit(e) {
    e.preventDefault();
    const v = {};
    if (!f.name.trim()) v.name = 'Name is required';
    if (!f.amount || Number(f.amount) <= 0) v.amount = 'Enter an amount greater than 0';
    if (!f.nextPaymentDate) v.nextPaymentDate = 'Choose the next payment date';
    setErrors(v);
    if (Object.keys(v).length) return;
    setSaving(true);
    try {
      const body = { ...f, amount: Number(f.amount) };
      if (editing) await subscriptionsApi.update(initial._id, body);
      else await subscriptionsApi.create(body);
      toast.success(editing ? 'Subscription updated' : 'Subscription added');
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
    <Modal open={!!initial} onClose={onClose} title={editing ? 'Edit subscription' : 'Add subscription'}
      footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><Button type="submit" form="sub-form" loading={saving}>{editing ? 'Save' : 'Add subscription'}</Button></>}>
      <form id="sub-form" className="form-grid" onSubmit={submit} noValidate>
        {error && <div className="alert alert-error span-2">{error}</div>}
        <Field label="Name" error={errors.name} htmlFor="s-name" className="span-2"><input id="s-name" className={`input ${errors.name ? 'invalid' : ''}`} value={f.name || ''} onChange={set('name')} placeholder="e.g. Netflix" maxLength={80} /></Field>
        <Field label="Amount" error={errors.amount} htmlFor="s-amt"><div className="input-prefix"><span>₹</span><input id="s-amt" type="number" min="0" step="0.01" className={`input num ${errors.amount ? 'invalid' : ''}`} value={f.amount || ''} onChange={set('amount')} /></div></Field>
        <Field label="Billing cycle" htmlFor="s-cycle"><select id="s-cycle" className="select" value={f.billingCycle} onChange={set('billingCycle')}>{Object.entries(CYCLES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></Field>
        <Field label="Category" htmlFor="s-cat"><select id="s-cat" className="select" value={f.category} onChange={set('category')}>{(categories?.expense || [f.category]).map((c) => <option key={c}>{c}</option>)}</select></Field>
        <Field label="Status" htmlFor="s-status"><select id="s-status" className="select" value={f.status} onChange={set('status')}><option value="active">Active</option><option value="paused">Paused</option><option value="cancelled">Cancelled</option></select></Field>
        <Field label="Start date" htmlFor="s-start"><input id="s-start" type="date" className="input" value={f.startDate || ''} onChange={set('startDate')} /></Field>
        <Field label="Next payment date" error={errors.nextPaymentDate} htmlFor="s-next"><input id="s-next" type="date" className="input" value={f.nextPaymentDate || ''} onChange={set('nextPaymentDate')} /></Field>
        <Field label="Description (optional)" htmlFor="s-desc" className="span-2"><textarea id="s-desc" className="textarea" rows={2} maxLength={300} value={f.description || ''} onChange={set('description')} /></Field>
      </form>
    </Modal>
  );
}
