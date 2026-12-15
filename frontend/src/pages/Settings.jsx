import { useEffect, useState } from 'react';
import { User, Lock, Palette, Tags, Trash2, Plus, Wallet, Mic, Bell, ShieldCheck, Download } from 'lucide-react';
import { downloadBlob } from '../utils/download.js';
import { authApi, parseError, reportsApi, transactionsApi } from '../services/api.js';
import { useAuth } from '../context/AuthContext.jsx';
import { useTheme } from '../context/ThemeContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { useCategories } from '../context/CategoriesContext.jsx';
import { Button, Card, Field } from '../components/ui.jsx';
import { formatDate, initials } from '../utils/format.js';

const GOAL_LABELS = { save: 'Save money', buy: 'Buy something', emergency: 'Emergency fund', invest: 'Start investing', manage: 'Manage expenses' };

export default function Settings() {
  return (
    <>
      <div className="page-header">
        <div>
          <h1>Profile</h1>
          <p>Your details, money preferences, voice, notifications and privacy.</p>
        </div>
      </div>
      <div className="grid grid-2" style={{ alignItems: 'start' }}>
        <div className="stack">
          <ProfileCard />
          <MoneyCard />
          <VoiceCard />
          <AppearanceCard />
        </div>
        <div className="stack">
          <NotificationsCard />
          <PrivacyCard />
          <PasswordCard />
          <CategoriesCard />
        </div>
      </div>
    </>
  );
}

function useSavePrefs() {
  const { setUser } = useAuth();
  const toast = useToast();
  return async (body, message = 'Saved') => {
    try {
      const r = await authApi.updateProfile(body);
      setUser(r.data.user);
      toast.success(message);
      return true;
    } catch (err) {
      toast.error(parseError(err).message);
      return false;
    }
  };
}

function Toggle({ checked, onChange, label }) {
  return (
    <label className="toggle">
      <input type="checkbox" checked={checked} onChange={(e) => onChange(e.target.checked)} aria-label={label} />
      <span />
    </label>
  );
}

/** Edit onboarding answers any time, without redoing onboarding. */
function MoneyCard() {
  const { user } = useAuth();
  const save = useSavePrefs();
  const fp = user.financialProfile || {};
  const [f, setF] = useState({
    monthlyIncome: fp.monthlyIncome ?? '',
    monthlySavingsTarget: fp.monthlySavingsTarget ?? '',
    primaryGoal: fp.primaryGoal || '',
    investingInterest: fp.investingInterest || '',
    interactionMode: fp.interactionMode || '',
  });
  const [saving, setSaving] = useState(false);
  const num = (v) => (v === '' ? null : Number(v));
  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    await save(
      {
        financialProfile: {
          monthlyIncome: num(f.monthlyIncome),
          monthlySavingsTarget: num(f.monthlySavingsTarget),
          primaryGoal: f.primaryGoal || null,
          investingInterest: f.investingInterest || null,
          interactionMode: f.interactionMode || null,
        },
      },
      'Money preferences updated'
    );
    setSaving(false);
  }
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  return (
    <Card title={<span className="row"><Wallet size={17} /> Money preferences</span>} subtitle="Used for your savings target, daily limit and streaks">
      <form className="form-grid" onSubmit={submit} noValidate>
        <Field label="Monthly income" htmlFor="m-inc">
          <div className="input-prefix"><span>₹</span><input id="m-inc" type="number" min="0" className="input num" value={f.monthlyIncome} onChange={set('monthlyIncome')} /></div>
        </Field>
        <Field label="Monthly savings target" htmlFor="m-target">
          <div className="input-prefix"><span>₹</span><input id="m-target" type="number" min="0" className="input num" value={f.monthlySavingsTarget} onChange={set('monthlySavingsTarget')} /></div>
        </Field>
        <Field label="Main goal" htmlFor="m-goal">
          <select id="m-goal" className="select" value={f.primaryGoal} onChange={set('primaryGoal')}>
            <option value="">Not set</option>
            {Object.entries(GOAL_LABELS).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </Field>
        <Field label="Interested in investing" htmlFor="m-inv">
          <select id="m-inv" className="select" value={f.investingInterest} onChange={set('investingInterest')}>
            <option value="">Not set</option>
            <option value="yes">Yes</option>
            <option value="maybe">Maybe later</option>
            <option value="no">Not right now</option>
          </select>
        </Field>
        <Field label="I prefer to use SpendWise by" htmlFor="m-mode" className="span-2">
          <select id="m-mode" className="select" value={f.interactionMode} onChange={set('interactionMode')}>
            <option value="">Not set</option>
            <option value="typing">Typing</option>
            <option value="voice">Voice</option>
            <option value="both">Both</option>
          </select>
        </Field>
        <div className="span-2"><Button type="submit" loading={saving}>Save preferences</Button></div>
      </form>
    </Card>
  );
}

function VoiceCard() {
  const { user } = useAuth();
  const save = useSavePrefs();
  const p = user.preferences || {};
  const [rate, setRate] = useState(p.voiceRate || 1);
  return (
    <Card title={<span className="row"><Mic size={17} /> Voice</span>}>
      <div className="setting-row">
        <div>
          <div className="t">Read answers aloud</div>
          <div className="d">When you ask by voice, SpendWise speaks the reply</div>
        </div>
        <Toggle checked={p.voiceReplies !== false} label="Read answers aloud" onChange={(v) => save({ preferences: { voiceReplies: v } }, v ? 'Voice replies on' : 'Voice replies off')} />
      </div>
      <div className="setting-row" style={{ flexWrap: 'wrap' }}>
        <div>
          <div className="t">Speaking speed</div>
          <div className="d num">{rate.toFixed(1)}×</div>
        </div>
        <input type="range" min="0.6" max="1.6" step="0.1" value={rate} aria-label="Speaking speed" style={{ accentColor: 'var(--accent)', flex: '1 1 160px', maxWidth: 220 }}
          onChange={(e) => setRate(Number(e.target.value))} onMouseUp={() => save({ preferences: { voiceRate: rate } }, 'Speaking speed saved')} onTouchEnd={() => save({ preferences: { voiceRate: rate } }, 'Speaking speed saved')} onKeyUp={() => save({ preferences: { voiceRate: rate } }, 'Speaking speed saved')} />
      </div>
    </Card>
  );
}

function NotificationsCard() {
  const { user } = useAuth();
  const save = useSavePrefs();
  const p = user.preferences || {};
  const rows = [
    ['notifyBudgets', 'Budget alerts', 'At 75%, 90% and 100% of a budget'],
    ['notifySubscriptions', 'Payment reminders', 'Before subscriptions and bills are due'],
    ['notifyGoals', 'Goal milestones', 'When a goal hits 25%, 50%, 75% and 100%'],
  ];
  return (
    <Card title={<span className="row"><Bell size={17} /> Notifications</span>}>
      {rows.map(([k, t, d]) => (
        <div className="setting-row" key={k}>
          <div>
            <div className="t">{t}</div>
            <div className="d">{d}</div>
          </div>
          <Toggle checked={p[k] !== false} label={t} onChange={(v) => save({ preferences: { [k]: v } }, `${t} ${v ? 'on' : 'off'}`)} />
        </div>
      ))}
    </Card>
  );
}

function PrivacyCard() {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  async function exportAll() {
    setBusy(true);
    try {
      const res = await reportsApi.exportCsv({});
      downloadBlob(res.data, `spendwise-all-transactions-${new Date().toISOString().slice(0, 10)}.csv`);
    } catch (err) {
      toast.error(parseError(err).message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <Card title={<span className="row"><ShieldCheck size={17} /> Privacy & data</span>}>
      <div className="stack" style={{ gap: 12, fontSize: 13 }}>
        <p className="text-2">
          Your data is only visible to your account. When an AI service is configured, SpendWise sends it monthly totals, category totals, goal progress and your five largest recent expenses. Never your name, email or account details.
        </p>
        <p className="text-2">Voice questions are turned into text by your browser; only that text reaches SpendWise.</p>
        <div>
          <Button className="btn-secondary" loading={busy} onClick={exportAll}>
            <Download size={16} /> Export all my transactions (CSV)
          </Button>
        </div>
      </div>
    </Card>
  );
}

function ProfileCard() {
  const { user, setUser } = useAuth();
  const toast = useToast();
  const [f, setF] = useState({ name: user.name, email: user.email });
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setErrors({});
    try {
      const r = await authApi.updateProfile(f);
      setUser(r.data.user);
      toast.success('Profile updated');
    } catch (err) {
      const p = parseError(err);
      setErrors({ ...p.fields, _: p.message });
    } finally {
      setSaving(false);
    }
  }
  return (
    <Card title={<span className="row"><User size={17} /> Profile</span>}>
      <form className="stack" style={{ gap: 16 }} onSubmit={submit} noValidate>
        <div className="row">
          <span className="avatar" style={{ width: 52, height: 52, fontSize: 18 }}>{initials(user.name)}</span>
          <div><div style={{ fontWeight: 600 }}>{user.name}</div><div className="muted" style={{ fontSize: 12 }}>Member since {formatDate(user.createdAt, { month: 'long', year: 'numeric' })}</div></div>
        </div>
        {errors._ && <div className="alert alert-error">{errors._}</div>}
        <Field label="Full name" htmlFor="p-name" error={errors.name}><input id="p-name" className="input" value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} /></Field>
        <Field label="Email" htmlFor="p-email" error={errors.email}><input id="p-email" type="email" className="input" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></Field>
        <div><Button type="submit" loading={saving}>Save profile</Button></div>
      </form>
    </Card>
  );
}

function PasswordCard() {
  const toast = useToast();
  const empty = { currentPassword: '', newPassword: '', confirmPassword: '' };
  const [f, setF] = useState(empty);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  async function submit(e) {
    e.preventDefault();
    const v = {};
    if (!f.currentPassword) v.currentPassword = 'Enter your current password';
    if (f.newPassword.length < 8 || !/[A-Za-z]/.test(f.newPassword) || !/\d/.test(f.newPassword)) v.newPassword = 'At least 8 characters with a letter and a number';
    if (f.newPassword !== f.confirmPassword) v.confirmPassword = 'Passwords do not match';
    setErrors(v);
    if (Object.keys(v).length) return;
    setSaving(true);
    try {
      const r = await authApi.changePassword(f);
      toast.success(r.message);
      setF(empty);
    } catch (err) {
      const p = parseError(err);
      setErrors({ ...p.fields, _: p.message });
    } finally {
      setSaving(false);
    }
  }
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  return (
    <Card title={<span className="row"><Lock size={17} /> Change password</span>}>
      <form className="stack" style={{ gap: 16 }} onSubmit={submit} noValidate>
        {errors._ && <div className="alert alert-error">{errors._}</div>}
        <Field label="Current password" htmlFor="cp-cur" error={errors.currentPassword}><input id="cp-cur" type="password" autoComplete="current-password" className="input" value={f.currentPassword} onChange={set('currentPassword')} /></Field>
        <Field label="New password" htmlFor="cp-new" error={errors.newPassword}><input id="cp-new" type="password" autoComplete="new-password" className="input" value={f.newPassword} onChange={set('newPassword')} /></Field>
        <Field label="Confirm new password" htmlFor="cp-conf" error={errors.confirmPassword}><input id="cp-conf" type="password" autoComplete="new-password" className="input" value={f.confirmPassword} onChange={set('confirmPassword')} /></Field>
        <p className="muted" style={{ fontSize: 12 }}>Changing your password signs you out on all other devices.</p>
        <div><Button type="submit" loading={saving}>Update password</Button></div>
      </form>
    </Card>
  );
}

function AppearanceCard() {
  const { preference, setPreference } = useTheme();
  return (
    <Card title={<span className="row"><Palette size={17} /> Appearance</span>}>
      <div className="segmented full" role="radiogroup" aria-label="Theme">
        {['light', 'dark', 'system'].map((t) => (
          <button key={t} className={preference === t ? 'active' : ''} onClick={() => setPreference(t)} aria-pressed={preference === t} style={{ textTransform: 'capitalize' }}>{t}</button>
        ))}
      </div>
    </Card>
  );
}

function CategoriesCard() {
  const { categories, reload } = useCategories();
  const toast = useToast();
  const [f, setF] = useState({ name: '', type: 'expense' });
  const [saving, setSaving] = useState(false);
  useEffect(() => { reload(); }, [reload]);
  async function add(e) {
    e.preventDefault();
    if (!f.name.trim()) return;
    setSaving(true);
    try {
      await transactionsApi.createCategory(f);
      toast.success(`Category "${f.name}" added`);
      setF({ ...f, name: '' });
      reload();
    } catch (err) {
      toast.error(parseError(err).message);
    } finally {
      setSaving(false);
    }
  }
  async function remove(c) {
    try {
      await transactionsApi.deleteCategory(c._id);
      toast.success('Category removed');
      reload();
    } catch (err) {
      toast.error(parseError(err).message);
    }
  }
  return (
    <Card title={<span className="row"><Tags size={17} /> Custom categories</span>} subtitle="Add your own categories in addition to the built-in ones">
      <form className="row wrap" onSubmit={add}>
        <input className="input" style={{ flex: '1 1 160px' }} placeholder="Category name" maxLength={40} value={f.name} onChange={(e) => setF({ ...f, name: e.target.value })} aria-label="Category name" />
        <select className="select" style={{ width: 'auto' }} value={f.type} onChange={(e) => setF({ ...f, type: e.target.value })} aria-label="Category type"><option value="expense">Expense</option><option value="income">Income</option></select>
        <Button type="submit" loading={saving}><Plus size={16} /> Add</Button>
      </form>
      <div className="stack" style={{ gap: 8, marginTop: 16 }}>
        {!categories?.custom?.length ? <p className="muted">No custom categories yet.</p> : categories.custom.map((c) => (
          <div className="row between" key={c._id}>
            <span>{c.name} <span className="badge">{c.type}</span></span>
            <button className="icon-btn sm danger" onClick={() => remove(c)} aria-label={`Delete ${c.name}`}><Trash2 size={15} /></button>
          </div>
        ))}
      </div>
    </Card>
  );
}
