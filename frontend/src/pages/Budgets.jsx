import { useEffect, useState } from 'react';
import { Plus, Pencil, Trash2, PiggyBank, ChevronLeft, ChevronRight, Copy, AlertTriangle } from 'lucide-react';
import { budgetsApi, parseError } from '../services/api.js';
import { useAsync } from '../hooks/useAsync.js';
import { Button, Card, ConfirmDialog, EmptyState, ErrorState, Field, Loading, Modal, ProgressBar } from '../components/ui.jsx';
import { useCategories } from '../context/CategoriesContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { CategoryIcon } from '../utils/categories.jsx';
import { MONTHS, money } from '../utils/format.js';

const LEVEL = {
  ok: ['On track', 'pos'],
  approaching: ['Approaching limit', 'warn'],
  warning: ['Warning: 90% used', 'neg'],
  exceeded: ['Budget exceeded', 'neg'],
};

export default function Budgets() {
  const now = new Date();
  const [ym, setYm] = useState({ month: now.getMonth() + 1, year: now.getFullYear() });
  const { data, loading, error, reload } = useAsync(() => budgetsApi.list(ym), [ym.month, ym.year]);
  const [form, setForm] = useState(null);
  const [deleting, setDeleting] = useState(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  const shift = (d) => setYm(({ month, year }) => {
    const m = month + d;
    return m < 1 ? { month: 12, year: year - 1 } : m > 12 ? { month: 1, year: year + 1 } : { month: m, year };
  });

  async function copyPrevious() {
    try {
      const r = await budgetsApi.copyPrevious(ym);
      toast.success(r.message);
      reload();
    } catch (err) {
      toast.error(parseError(err).message);
    }
  }

  async function remove() {
    setBusy(true);
    try {
      await budgetsApi.remove(deleting._id);
      toast.success('Budget deleted');
      setDeleting(null);
      reload();
    } catch (err) {
      toast.error(parseError(err).message);
    } finally {
      setBusy(false);
    }
  }

  const items = data?.data || [];
  const meta = data?.meta;
  const totalPct = meta?.totalLimit ? (meta.totalSpent / meta.totalLimit) * 100 : 0;
  const alerts = items.filter((b) => b.level !== 'ok');

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Budgets</h1>
          <p>Set monthly limits per category and track spending against them.</p>
        </div>
        <div className="page-actions">
          <div className="row" style={{ gap: 4 }}>
            <button className="icon-btn" onClick={() => shift(-1)} aria-label="Previous month"><ChevronLeft size={18} /></button>
            <span style={{ fontWeight: 600, minWidth: 130, textAlign: 'center' }}>{MONTHS[ym.month - 1]} {ym.year}</span>
            <button className="icon-btn" onClick={() => shift(1)} aria-label="Next month"><ChevronRight size={18} /></button>
          </div>
          <button className="btn btn-secondary" onClick={copyPrevious}><Copy size={16} /> Copy last month</button>
          <button className="btn btn-primary" onClick={() => setForm({})}><Plus size={16} /> New budget</button>
        </div>
      </div>

      {error ? (
        <Card><ErrorState message={error} onRetry={reload} /></Card>
      ) : loading && !data ? (
        <Loading />
      ) : !items.length ? (
        <Card>
          <EmptyState icon={PiggyBank} title={`No budgets for ${MONTHS[ym.month - 1]}`} message="Create a budget for a category, or copy last month's budgets." action={<button className="btn btn-primary" onClick={() => setForm({})}><Plus size={16} /> New budget</button>} />
        </Card>
      ) : (
        <div className="stack">
          <div className="grid grid-3">
            <div className="card stat-card"><span className="stat-label">Total budgeted</span><div className="stat-value num">{money(meta.totalLimit)}</div></div>
            <div className="card stat-card"><span className="stat-label">Spent so far</span><div className="stat-value num">{money(meta.totalSpent)}</div><ProgressBar value={totalPct} /></div>
            <div className="card stat-card"><span className="stat-label">Remaining</span><div className={`stat-value num ${meta.totalLimit - meta.totalSpent < 0 ? 'neg' : 'pos'}`}>{money(meta.totalLimit - meta.totalSpent)}</div></div>
          </div>

          {alerts.length > 0 && (
            <div className="alert alert-warning">
              <AlertTriangle size={16} />
              <span>{alerts.length} budget{alerts.length > 1 ? 's need' : ' needs'} attention: {alerts.map((b) => `${b.category} (${Math.round(b.percentage)}%)`).join(', ')}.</span>
            </div>
          )}

          <div className="grid grid-3">
            {items.map((b) => {
              const [label, tone] = LEVEL[b.level];
              return (
                <div className="card card-body stack" style={{ gap: 14 }} key={b._id}>
                  <div className="row">
                    <CategoryIcon name={b.category} />
                    <div style={{ flex: 1 }}>
                      <div style={{ fontWeight: 600 }}>{b.category}</div>
                      <span className={`badge ${tone}`}>{label}</span>
                    </div>
                    <button className="icon-btn sm" onClick={() => setForm(b)} aria-label={`Edit ${b.category} budget`}><Pencil size={15} /></button>
                    <button className="icon-btn sm danger" onClick={() => setDeleting(b)} aria-label={`Delete ${b.category} budget`}><Trash2 size={15} /></button>
                  </div>
                  <div>
                    <div className="row between" style={{ marginBottom: 8 }}>
                      <span className="num" style={{ fontSize: 20, fontWeight: 700 }}>{money(b.spent)}</span>
                      <span className="muted num">of {money(b.limit)}</span>
                    </div>
                    <ProgressBar value={b.percentage} />
                    <div className="row between" style={{ marginTop: 8, fontSize: 12 }}>
                      <span className="muted num">{Math.round(b.percentage)}% used</span>
                      <span className={`num ${b.remaining < 0 ? 'neg' : 'muted'}`}>{b.remaining < 0 ? `${money(-b.remaining)} over` : `${money(b.remaining)} left`}</span>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      <BudgetForm initial={form} ym={ym} existing={items.map((b) => b.category)} onClose={() => setForm(null)} onSaved={() => { reload(); window.dispatchEvent(new Event('data:changed')); }} />
      <ConfirmDialog open={!!deleting} loading={busy} title="Delete budget?" message={deleting ? `Delete the ${deleting.category} budget for ${MONTHS[ym.month - 1]}? Your transactions are not affected.` : ''} onConfirm={remove} onClose={() => setDeleting(null)} />
    </>
  );
}

function BudgetForm({ initial, ym, existing, onClose, onSaved }) {
  const { categories } = useCategories();
  const toast = useToast();
  const editing = Boolean(initial?._id);
  const [f, setF] = useState({ category: '', limit: '' });
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (initial) {
      setF({ category: initial.category || '', limit: initial.limit ? String(initial.limit) : '' });
      setErrors({});
      setError('');
    }
  }, [initial]);

  async function submit(e) {
    e.preventDefault();
    const v = {};
    if (!f.category) v.category = 'Choose a category';
    if (!f.limit || Number(f.limit) <= 0) v.limit = 'Enter a monthly limit greater than 0';
    setErrors(v);
    if (Object.keys(v).length) return;
    setSaving(true);
    try {
      const body = { category: f.category, limit: Number(f.limit), month: initial?.month || ym.month, year: initial?.year || ym.year };
      if (editing) await budgetsApi.update(initial._id, body);
      else await budgetsApi.create(body);
      toast.success(editing ? 'Budget updated' : 'Budget created');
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

  const options = (categories?.expense || []).filter((c) => c === initial?.category || !existing.includes(c));
  return (
    <Modal open={!!initial} onClose={onClose} title={editing ? 'Edit budget' : `New budget · ${MONTHS[ym.month - 1]} ${ym.year}`} size="sm"
      footer={<><button className="btn btn-secondary" onClick={onClose}>Cancel</button><Button type="submit" form="budget-form" loading={saving}>{editing ? 'Save' : 'Create budget'}</Button></>}>
      <form id="budget-form" onSubmit={submit} className="stack" style={{ gap: 16 }} noValidate>
        {error && <div className="alert alert-error">{error}</div>}
        <Field label="Expense category" error={errors.category} htmlFor="b-cat">
          <select id="b-cat" className={`select ${errors.category ? 'invalid' : ''}`} value={f.category} onChange={(e) => setF({ ...f, category: e.target.value })}>
            <option value="">Select…</option>
            {options.map((c) => <option key={c}>{c}</option>)}
          </select>
        </Field>
        <Field label="Monthly limit" error={errors.limit} htmlFor="b-limit" hint="You'll be alerted at 75%, 90% and 100%">
          <div className="input-prefix"><span>₹</span><input id="b-limit" type="number" min="1" step="1" className={`input num ${errors.limit ? 'invalid' : ''}`} value={f.limit} onChange={(e) => setF({ ...f, limit: e.target.value })} /></div>
        </Field>
      </form>
    </Modal>
  );
}
