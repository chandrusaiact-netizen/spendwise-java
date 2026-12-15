import { useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, FileUp, Lock, RotateCcw, ShieldCheck } from 'lucide-react';
import { Button, Field, Loading } from '../components/ui.jsx';
import SpendingReview from '../components/SpendingReview.jsx';
import { parseError, statementsApi } from '../services/api.js';
import { ACCEPT, FORMATS, MAX_FILE_MB, readStatement } from '../services/statement/index.js';
import { useCategories } from '../context/CategoriesContext.jsx';
import { formatDate, money, toInputDate } from '../utils/format.js';

const MAX_ROWS = 1000;
const PAGE = 50;

const payload = ({ title, amount, type, date, category, paymentMethod, description, reference }) => ({
  title: title.trim(), amount: Number(amount), type, date, category, paymentMethod, description, reference,
});

export const rowProblem = (r) =>
  !r.title.trim() ? 'Enter a name' : !(Number(r.amount) > 0) ? 'Enter an amount' : !r.date ? 'Choose a date' : null;

/** Own transfers and payments that are already saved start unticked. */
export const prepareRows = (rows, checks) =>
  rows.map((r, id) => {
    const { category, duplicate } = checks[id];
    return { ...r, id, category, duplicate, amount: String(r.amount), selected: !duplicate && !r.selfTransfer };
  });

function note(r) {
  if (r.duplicate?.kind === 'same') return 'Already in SpendWise';
  if (r.duplicate) return `Looks like "${r.duplicate.title}" on ${formatDate(r.duplicate.date)}`;
  if (r.selfTransfer) return 'Transfer between your own accounts';
  if (r.unsure) return 'Check if this is money in or out';
  return null;
}

/** Choose file → read on this device → review → save. Nothing is saved until the user presses "Save". */
export default function ImportStatement() {
  const { categories } = useCategories();
  const inputRef = useRef(null);
  const [step, setStep] = useState('upload'); // upload | reading | review | done
  const [drag, setDrag] = useState(false);
  const [error, setError] = useState('');
  const [locked, setLocked] = useState(null); // a file waiting for its password
  const [password, setPassword] = useState('');
  const [info, setInfo] = useState(null);
  const [rows, setRows] = useState([]);
  const [filter, setFilter] = useState('all');
  const [shown, setShown] = useState(PAGE);
  const [saving, setSaving] = useState(false);
  const [result, setResult] = useState(null);

  function reset() {
    setStep('upload');
    setError('');
    setLocked(null);
    setPassword('');
    setInfo(null);
    setRows([]);
    setFilter('all');
    setShown(PAGE);
    setResult(null);
  }

  async function handleFile(file, secret) {
    if (!file) return;
    setError('');
    setStep('reading');
    try {
      const read = await readStatement(file, secret);
      if (read.rows.length > MAX_ROWS) throw new Error(`This statement has ${read.rows.length} transactions. Download a shorter period, up to ${MAX_ROWS} at a time.`);
      const { data } = await statementsApi.check(read.rows.map(payload));
      setInfo(read);
      setRows(prepareRows(read.rows, data));
      setLocked(null);
      setStep('review');
    } catch (err) {
      setStep('upload');
      if (err.code === 'PASSWORD') setLocked(file);
      else setLocked(null);
      if (err.code !== 'PASSWORD' || secret) setError(parseError(err).message);
    } finally {
      setPassword('');
    }
  }

  const change = (id, patch) => setRows((all) => all.map((r) => (r.id === id ? { ...r, ...patch } : r)));
  const flip = (r, type) => type !== r.type && change(r.id, { type, unsure: false, category: type === 'income' ? 'Other Income' : 'Other Expenses' });

  const chosen = rows.filter((r) => r.selected);
  const sum = (type) => chosen.filter((r) => r.type === type).reduce((a, r) => a + (Number(r.amount) || 0), 0);
  const broken = chosen.filter(rowProblem);
  const visible = useMemo(() => rows.filter((r) => filter === 'all' || (filter === 'check' ? note(r) : !note(r))), [rows, filter]);
  const toCheck = rows.filter(note).length;
  const pickable = visible.filter((r) => r.duplicate?.kind !== 'same');
  const allOn = pickable.length > 0 && pickable.every((r) => r.selected);

  async function save() {
    setSaving(true);
    setError('');
    try {
      const { data } = await statementsApi.save(chosen.map(payload));
      const dates = chosen.map((r) => r.date).sort();
      setResult({ ...data, from: dates[0], to: dates.at(-1) });
      setStep('done');
      window.dispatchEvent(new Event('data:changed'));
    } catch (err) {
      setError(parseError(err).message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Bank statement</h1>
          <p>Add your bank{FORMATS.includes('PDF') ? ' or Google Pay' : ''} statement and get advice from your own money in and out.</p>
        </div>
        {step === 'review' && (
          <div className="page-actions">
            <button className="btn btn-secondary" onClick={reset} disabled={saving}>
              <RotateCcw size={15} /> Start over
            </button>
          </div>
        )}
      </div>

      {error && (
        <div className="alert alert-warning" role="alert" style={{ marginBottom: 16 }}>
          <AlertTriangle size={16} />
          <span>{error}</span>
        </div>
      )}

      {step === 'upload' && (
        <div className="card card-body stack" style={{ gap: 20 }}>
          {locked ? (
            <form className="stack" style={{ gap: 14, maxWidth: 420 }} onSubmit={(e) => { e.preventDefault(); if (password) handleFile(locked, password); }}>
              <div className="row" style={{ gap: 10 }}>
                <Lock size={18} />
                <b>{locked.name} is locked</b>
              </div>
              <Field label="Statement password" htmlFor="st-pw" hint="Your bank's email explains this password. It is not your net banking password or UPI PIN.">
                <input id="st-pw" type="password" className="input" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="off" autoFocus />
              </Field>
              <div className="row">
                <Button type="submit" disabled={!password}>Open statement</Button>
                <button type="button" className="btn btn-ghost" onClick={reset}>Choose another file</button>
              </div>
            </form>
          ) : (
            <div
              className={`dropzone ${drag ? 'drag' : ''}`}
              role="button"
              tabIndex={0}
              onClick={() => inputRef.current?.click()}
              onKeyDown={(e) => (e.key === 'Enter' || e.key === ' ') && (e.preventDefault(), inputRef.current?.click())}
              onDragOver={(e) => { e.preventDefault(); setDrag(true); }}
              onDragLeave={() => setDrag(false)}
              onDrop={(e) => { e.preventDefault(); setDrag(false); handleFile(e.dataTransfer.files?.[0]); }}
            >
              <FileUp size={28} style={{ color: 'var(--accent)' }} />
              <p style={{ marginTop: 10, fontWeight: 600, color: 'var(--text)' }}>Drop your statement here, or click to browse</p>
              <p className="muted" style={{ marginTop: 4 }}>{FORMATS} · up to {MAX_FILE_MB} MB</p>
              <input ref={inputRef} type="file" accept={ACCEPT} hidden aria-label="Statement file" onClick={(e) => e.stopPropagation()} onChange={(e) => { const f = e.target.files?.[0]; e.target.value = ''; handleFile(f); }} />
            </div>
          )}
          <div className="alert alert-info">
            <ShieldCheck size={16} />
            <span>Your file{FORMATS.includes('PDF') ? ' and its password stay' : ' stays'} on this device. Only the list of transactions is sent to SpendWise, and nothing is saved until you press Save. SpendWise never asks for your net banking password, UPI PIN or OTP.</span>
          </div>
          <div className="grid grid-2">
            <div>
              <b>From your bank</b>
              <p className="text-2" style={{ marginTop: 4 }}>Open your bank's website or app, find your account statement, choose the dates and download it. This covers everything in that account, so it's the best one to use.</p>
            </div>
            {FORMATS.includes('PDF') && (
              <div>
                <b>From Google Pay</b>
                <p className="text-2" style={{ marginTop: 4 }}>Open See transaction history, tap More next to the search bar, then Get statement. This covers only payments made with Google Pay.</p>
              </div>
            )}
          </div>
        </div>
      )}

      {step === 'reading' && <div className="card card-body"><Loading label="Reading your statement on this device…" /></div>}

      {step === 'review' && (
        <div className="stack" style={{ gap: 16 }}>
          <div className={`alert ${info.balance === 'mismatch' || info.unread ? 'alert-warning' : 'alert-info'}`}>
            {info.balance === 'mismatch' || info.unread ? <AlertTriangle size={16} /> : <CheckCircle2 size={16} />}
            <span>
              {rows.length} transaction{rows.length === 1 ? '' : 's'} found.{' '}
              {info.balance === 'ok' && 'The amounts match the running balance on your statement. '}
              {info.balance === 'mismatch' && "Some amounts don't match the running balance on your statement, so compare them with the original. "}
              {info.unread > 0 && `${info.unread} line${info.unread === 1 ? '' : 's'} could not be read; add ${info.unread === 1 ? 'it' : 'them'} by hand. `}
              Check the list, then save.
            </span>
          </div>

          <div className="card">
            <div className="toolbar">
              <div className="segmented" role="group" aria-label="Show">
                {[['all', `All (${rows.length})`], ['check', `Please check (${toCheck})`], ['new', `New (${rows.length - toCheck})`]].map(([k, label]) => (
                  <button key={k} className={filter === k ? 'active' : ''} aria-pressed={filter === k} onClick={() => { setFilter(k); setShown(PAGE); }}>{label}</button>
                ))}
              </div>
              <label className="row" style={{ gap: 8, marginLeft: 'auto', cursor: 'pointer' }}>
                <input type="checkbox" checked={allOn} disabled={!pickable.length} onChange={() => { const ids = new Set(pickable.map((r) => r.id)); setRows((all) => all.map((r) => (ids.has(r.id) ? { ...r, selected: !allOn } : r))); }} />
                Select all shown
              </label>
            </div>

            <div className="import-list">
              {visible.slice(0, shown).map((r) => {
                const problem = r.selected && rowProblem(r);
                const hint = problem || note(r);
                const options = categories?.[r.type] || [];
                return (
                  <div key={r.id} className={`import-row ${r.selected ? '' : 'off'}`}>
                    <input type="checkbox" checked={r.selected} disabled={r.duplicate?.kind === 'same'} onChange={(e) => change(r.id, { selected: e.target.checked })} aria-label={`Include ${r.title}`} />
                    <input type="date" className="input date" value={r.date} max={toInputDate()} onChange={(e) => change(r.id, { date: e.target.value })} aria-label="Date" />
                    <div className="name">
                      <input className="input" value={r.title} maxLength={100} onChange={(e) => change(r.id, { title: e.target.value })} aria-label="Name" title={r.description || r.title} />
                      {hint && <span className={problem ? 'field-error' : 'field-hint'}>{hint}</span>}
                    </div>
                    <select className="select cat" value={r.category} onChange={(e) => change(r.id, { category: e.target.value })} aria-label="Category">
                      {[...new Set([r.category, ...options])].map((c) => <option key={c}>{c}</option>)}
                    </select>
                    <select className={`select way ${r.type === 'income' ? 'pos' : 'neg'}`} value={r.type} onChange={(e) => flip(r, e.target.value)} aria-label="Money in or out">
                      <option value="expense">Money out</option>
                      <option value="income">Money in</option>
                    </select>
                    <div className="input-prefix amt">
                      <span>₹</span>
                      <input type="number" min="0" step="0.01" className="input num" value={r.amount} onChange={(e) => change(r.id, { amount: e.target.value })} aria-label="Amount" />
                    </div>
                  </div>
                );
              })}
              {!visible.length && <p className="muted" style={{ padding: 20 }}>Nothing here.</p>}
            </div>
            {visible.length > shown && (
              <div style={{ padding: 16, textAlign: 'center' }}>
                <button className="btn btn-secondary btn-sm" onClick={() => setShown((n) => n + PAGE)}>Show more ({visible.length - shown} left)</button>
              </div>
            )}
          </div>

          <div className="card import-save">
            <div>
              <b>{chosen.length} selected</b>
              <div className="muted">
                In <span className="num">{money(sum('income'))}</span> · Out <span className="num">{money(sum('expense'))}</span>
                {broken.length > 0 && <span className="field-error"> · {broken.length} need{broken.length === 1 ? 's' : ''} fixing</span>}
              </div>
            </div>
            <Button loading={saving} disabled={saving || !chosen.length || broken.length > 0} onClick={save}>
              Save {chosen.length} transaction{chosen.length === 1 ? '' : 's'}
            </Button>
          </div>
        </div>
      )}

      {step === 'done' && (
        <div className="stack" style={{ gap: 24 }}>
        <div className="card card-body">
          <div className="empty">
            <div className="icon"><CheckCircle2 size={22} /></div>
            <h4>{result.imported} transaction{result.imported === 1 ? '' : 's'} saved</h4>
            <p>{result.skipped > 0 ? `${result.skipped} already saved, so skipped. ` : ''}Your advice is below. You can always find it on the Insights page.</p>
            <div className="row" style={{ marginTop: 12, justifyContent: 'center' }}>
              <Link className="btn btn-secondary" to="/transactions">See transactions</Link>
              <button className="btn btn-secondary" onClick={reset}>Add another statement</button>
            </div>
          </div>
        </div>
        <SpendingReview from={result.from} to={result.to} />
        </div>
      )}
    </>
  );
}
