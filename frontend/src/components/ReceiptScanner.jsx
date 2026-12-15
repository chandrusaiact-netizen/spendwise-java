import { useEffect, useRef, useState } from 'react';
import { ScanLine, Upload, AlertTriangle, RotateCcw } from 'lucide-react';
import { Button, Field, Modal, Spinner } from './ui.jsx';
import { parseError, receiptsApi } from '../services/api.js';
import { readReceipt } from '../services/ocr.js';
import { useCategories } from '../context/CategoriesContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { money, toInputDate } from '../utils/format.js';

const MAX_MB = 5;

/**
 * Upload → OCR → review → confirm. Nothing is saved as a transaction until the
 * user checks the extracted values and presses "Save transaction".
 */
export default function ReceiptScanner({ open, onClose, onSaved }) {
  const { categories } = useCategories();
  const toast = useToast();
  const inputRef = useRef(null);
  const [step, setStep] = useState('upload'); // upload | scanning | review
  const [preview, setPreview] = useState(null);
  const [scan, setScan] = useState(null);
  const [form, setForm] = useState(null);
  const [error, setError] = useState('');
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [drag, setDrag] = useState(false);
  const [progress, setProgress] = useState(0);

  useEffect(() => {
    if (open) reset();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  useEffect(() => () => preview && URL.revokeObjectURL(preview), [preview]);

  function reset() {
    setStep('upload');
    setPreview(null);
    setScan(null);
    setForm(null);
    setError('');
    setErrors({});
    setProgress(0);
  }

  async function handleFile(file) {
    setError('');
    if (!file) return;
    if (!['image/jpeg', 'image/png'].includes(file.type)) return setError('Please choose a JPG, JPEG or PNG image.');
    if (file.size > MAX_MB * 1024 * 1024) return setError(`The image is larger than ${MAX_MB} MB.`);
    setPreview(URL.createObjectURL(file));
    setStep('scanning');
    try {
      // If the photo can't be read here, the server still keeps it and asks for manual entry.
      const read = await readReceipt(file, setProgress).catch(() => ({ text: '', confidence: null }));
      setProgress(100);
      const res = await receiptsApi.scan(file, read);
      const s = res.data;
      setScan(s);
      const x = s.extractedData || {};
      setForm({
        title: x.merchant || '',
        amount: x.total != null ? String(x.total) : '',
        category: x.suggestedCategory || 'Other Expenses',
        date: toInputDate(x.date || new Date()),
        paymentMethod: 'UPI',
        description: x.items?.length ? x.items.map((i) => `${i.name} ${i.amount}`).join(', ').slice(0, 480) : '',
      });
      if (s.status === 'failed') setError(s.error);
      setStep('review');
    } catch (err) {
      setError(parseError(err).message);
      setStep('upload');
    }
  }

  async function confirm(e) {
    e.preventDefault();
    const v = {};
    if (!form.title.trim()) v.title = 'Enter the merchant or a title';
    if (!form.amount || Number(form.amount) <= 0) v.amount = 'Enter the total amount';
    if (!form.date) v.date = 'Choose a date';
    setErrors(v);
    if (Object.keys(v).length) return;
    setSaving(true);
    try {
      await receiptsApi.confirm(scan._id, { ...form, amount: Number(form.amount) });
      toast.success('Expense saved from receipt');
      onSaved?.();
      onClose();
    } catch (err) {
      const p = parseError(err);
      setErrors(p.fields);
      setError(p.message);
    } finally {
      setSaving(false);
    }
  }

  async function discard() {
    if (scan?._id) receiptsApi.remove(scan._id).catch(() => {});
    onClose();
  }

  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value }));
  const x = scan?.extractedData;

  return (
    <Modal
      open={open}
      onClose={step === 'review' ? discard : onClose}
      title="Scan a receipt"
      size="lg"
      footer={
        step === 'review' ? (
          <>
            <button className="btn btn-ghost" onClick={() => { discard(); }}>
              Discard
            </button>
            <button className="btn btn-secondary" onClick={reset}>
              <RotateCcw size={15} /> Scan another
            </button>
            <Button type="submit" form="receipt-form" loading={saving}>
              Save transaction
            </Button>
          </>
        ) : null
      }
    >
      {error && (
        <div className="alert alert-warning" style={{ marginBottom: 16 }}>
          <AlertTriangle size={16} />
          <span>{error}</span>
        </div>
      )}

      {step === 'upload' && (
        <div
          className={`dropzone ${drag ? 'drag' : ''}`}
          onClick={() => inputRef.current?.click()}
          onDragOver={(e) => {
            e.preventDefault();
            setDrag(true);
          }}
          onDragLeave={() => setDrag(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDrag(false);
            handleFile(e.dataTransfer.files?.[0]);
          }}
          role="button"
          tabIndex={0}
          onKeyDown={(e) => e.key === 'Enter' && inputRef.current?.click()}
        >
          <Upload size={28} style={{ color: 'var(--accent)' }} />
          <p style={{ marginTop: 10, fontWeight: 600, color: 'var(--text)' }}>Drop a receipt photo here, or click to browse</p>
          <p className="muted" style={{ marginTop: 4 }}>JPG, JPEG or PNG · up to {MAX_MB} MB · flat, well-lit photos work best</p>
          <input ref={inputRef} type="file" accept="image/png,image/jpeg" hidden onChange={(e) => handleFile(e.target.files?.[0])} />
        </div>
      )}

      {step === 'scanning' && (
        <div className="grid grid-2">
          {preview && <img src={preview} alt="Receipt preview" className="receipt-preview" />}
          <div className="center" style={{ gap: 12, textAlign: 'center' }}>
            <ScanLine size={32} style={{ color: 'var(--accent)' }} />
            <Spinner />
            <p style={{ fontWeight: 600 }}>{progress < 100 ? `Reading your receipt… ${progress}%` : 'Finding the details…'}</p>
            <p className="muted">The photo is read on your device. The first scan takes a few seconds longer.</p>
          </div>
        </div>
      )}

      {step === 'review' && form && (
        <div className="grid grid-2">
          <div className="stack" style={{ gap: 12 }}>
            {preview && <img src={preview} alt="Uploaded receipt" className="receipt-preview" />}
            {x?.items?.length > 0 && (
              <div className="card" style={{ padding: 12 }}>
                <div style={{ fontWeight: 600, marginBottom: 6 }}>Items found</div>
                {x.items.map((it, i) => (
                  <div key={i} className="row between" style={{ fontSize: 13 }}>
                    <span className="text-2">{it.name}</span>
                    <span className="num">{money(it.amount)}</span>
                  </div>
                ))}
              </div>
            )}
          </div>
          <form id="receipt-form" onSubmit={confirm} noValidate className="stack" style={{ gap: 14 }}>
            <div className="alert alert-info">Check the details read from your receipt and correct anything that's wrong before saving.</div>
            <Field label="Merchant / title" error={errors.title} htmlFor="r-title">
              <input id="r-title" className={`input ${errors.title ? 'invalid' : ''}`} value={form.title} onChange={set('title')} maxLength={100} />
            </Field>
            <div className="form-grid">
              <Field label="Total amount" error={errors.amount} htmlFor="r-amount">
                <div className="input-prefix">
                  <span>₹</span>
                  <input id="r-amount" type="number" step="0.01" min="0" className={`input num ${errors.amount ? 'invalid' : ''}`} value={form.amount} onChange={set('amount')} />
                </div>
              </Field>
              <Field label="Date" error={errors.date} htmlFor="r-date">
                <input id="r-date" type="date" className="input" value={form.date} onChange={set('date')} />
              </Field>
              <Field label="Category" hint={x?.suggestedCategory ? `Suggested: ${x.suggestedCategory}` : undefined} htmlFor="r-cat">
                <select id="r-cat" className="select" value={form.category} onChange={set('category')}>
                  {(categories?.expense || [form.category]).map((c) => (
                    <option key={c}>{c}</option>
                  ))}
                </select>
              </Field>
              <Field label="Payment method" htmlFor="r-pm">
                <select id="r-pm" className="select" value={form.paymentMethod} onChange={set('paymentMethod')}>
                  {(categories?.paymentMethods || ['Cash']).map((m) => (
                    <option key={m}>{m}</option>
                  ))}
                </select>
              </Field>
            </div>
            <Field label="Notes" htmlFor="r-desc">
              <textarea id="r-desc" className="textarea" rows={3} value={form.description} onChange={set('description')} maxLength={500} />
            </Field>
            {x?.confidence != null && <p className="muted" style={{ fontSize: 12 }}>OCR confidence: {Math.round(x.confidence)}%</p>}
          </form>
        </div>
      )}
    </Modal>
  );
}
