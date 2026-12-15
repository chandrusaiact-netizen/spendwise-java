import { useEffect, useState } from 'react';
import { Paperclip } from 'lucide-react';
import { Button, Field, Modal } from './ui.jsx';
import { parseError, transactionsApi } from '../services/api.js';
import { useCategories } from '../context/CategoriesContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { toInputDate } from '../utils/format.js';

const empty = () => ({ title: '', amount: '', type: 'expense', category: '', date: toInputDate(), paymentMethod: 'UPI', description: '' });

export function validateTransaction(f) {
  const errors = {};
  if (!f.title.trim()) errors.title = 'Title is required';
  if (!f.amount || Number(f.amount) <= 0) errors.amount = 'Enter an amount greater than 0';
  if (!f.category) errors.category = 'Choose a category';
  if (!f.date) errors.date = 'Choose a date';
  return errors;
}

export default function TransactionForm({ open, onClose, onSaved, initial }) {
  const { categories } = useCategories();
  const toast = useToast();
  const [form, setForm] = useState(empty);
  const [file, setFile] = useState(null);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState('');
  const editing = Boolean(initial?._id);

  useEffect(() => {
    if (!open) return;
    setErrors({});
    setFormError('');
    setFile(null);
    setForm(initial ? { ...empty(), ...initial, amount: String(initial.amount ?? ''), date: toInputDate(initial.date) } : empty());
  }, [open, initial]);

  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value, ...(k === 'type' ? { category: '' } : {}) }));
  const options = categories?.[form.type] || [];

  async function submit(e) {
    e.preventDefault();
    // Title is optional in the UI: if left blank we use the category name.
    const filled = { ...form, title: form.title.trim() || form.category };
    const v = validateTransaction(filled);
    setErrors(v);
    if (Object.keys(v).length) return;
    setSaving(true);
    setFormError('');
    const body = {
      title: filled.title,
      amount: Number(form.amount),
      type: form.type,
      category: form.category,
      date: form.date,
      paymentMethod: form.paymentMethod,
      description: form.description,
    };
    try {
      const res = editing ? await transactionsApi.update(initial._id, body) : await transactionsApi.create(body);
      if (file) await transactionsApi.attachReceipt(res.data._id, file);
      toast.success(editing ? 'Transaction updated' : 'Transaction added');
      onSaved?.(res.data);
      onClose();
    } catch (err) {
      const p = parseError(err);
      setErrors(p.fields);
      setFormError(p.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={editing ? 'Edit transaction' : form.type === 'income' ? 'Add income' : 'Add expense'}
      footer={
        <>
          <button className="btn btn-secondary" type="button" onClick={onClose}>
            Cancel
          </button>
          <Button type="submit" form="tx-form" loading={saving}>
            {editing ? 'Save changes' : form.type === 'income' ? 'Add income' : 'Add expense'}
          </Button>
        </>
      }
    >
      <form id="tx-form" onSubmit={submit} noValidate className="stack" style={{ gap: 16 }}>
        {formError && <div className="alert alert-error">{formError}</div>}
        <div className="segmented full type" role="radiogroup" aria-label="Type">
          {['expense', 'income'].map((t) => (
            <button type="button" key={t} className={`${t} ${form.type === t ? 'active' : ''}`} onClick={() => set('type')({ target: { value: t } })} aria-pressed={form.type === t}>
              {t === 'expense' ? 'Expense' : 'Income'}
            </button>
          ))}
        </div>
        <Field label="Amount" error={errors.amount} htmlFor="tx-amount">
          <div className="input-prefix">
            <span>₹</span>
            <input id="tx-amount" type="number" inputMode="decimal" min="0" step="0.01" autoFocus={!editing} className={`input amount-input num ${errors.amount ? 'invalid' : ''}`} value={form.amount} onChange={set('amount')} placeholder="0" />
          </div>
        </Field>
        <Field label="Category" error={errors.category}>
          <div className="suggestions" role="radiogroup" aria-label="Category">
            {options.map((c) => (
              <button type="button" key={c} className={`chip row ${form.category === c ? 'active' : ''}`} style={{ gap: 6, display: 'inline-flex' }} aria-pressed={form.category === c} onClick={() => setForm((f) => ({ ...f, category: c }))}>
                {c}
              </button>
            ))}
          </div>
        </Field>
        <div className="form-grid">
          <Field label="Title (optional)" error={errors.title} htmlFor="tx-title" className="span-2">
            <input id="tx-title" className={`input ${errors.title ? 'invalid' : ''}`} value={form.title} onChange={set('title')} maxLength={100} placeholder={form.category ? `Defaults to "${form.category}"` : 'e.g. Lunch with friends'} />
          </Field>
          <Field label="Date" error={errors.date} htmlFor="tx-date">
            <input id="tx-date" type="date" className={`input ${errors.date ? 'invalid' : ''}`} value={form.date} onChange={set('date')} />
          </Field>
          <Field label="Payment method" htmlFor="tx-pm">
            <select id="tx-pm" className="select" value={form.paymentMethod} onChange={set('paymentMethod')}>
              {(categories?.paymentMethods || ['Cash']).map((m) => (
                <option key={m}>{m}</option>
              ))}
            </select>
          </Field>
        </div>
        <details open={Boolean(form.description || initial?.receiptUrl)}>
          <summary className="muted" style={{ cursor: 'pointer', fontSize: 13, fontWeight: 500 }}>Add a note or receipt</summary>
          <div className="stack" style={{ gap: 14, marginTop: 12 }}>
            <Field label="Note" htmlFor="tx-desc" error={errors.description}>
              <textarea id="tx-desc" className="textarea" value={form.description} onChange={set('description')} maxLength={500} rows={2} />
            </Field>
            <Field label="Receipt" hint={initial?.receiptUrl ? 'A receipt is already attached. Choosing a file replaces it.' : 'JPG or PNG, up to 5 MB'}>
              <label className="btn btn-secondary" style={{ justifyContent: 'flex-start', borderRadius: 12 }}>
                <Paperclip size={16} />
                <span style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>{file ? file.name : 'Attach receipt image'}</span>
                <input type="file" accept="image/png,image/jpeg" hidden onChange={(e) => setFile(e.target.files?.[0] || null)} />
              </label>
            </Field>
          </div>
        </details>
      </form>
    </Modal>
  );
}
