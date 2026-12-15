import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowLeft, ArrowRight, Check, Utensils, ShoppingBag, Plane, Clapperboard, GraduationCap, MoreHorizontal,
  PiggyBank, ShoppingCart, ShieldCheck, TrendingUp, Wallet, Keyboard, Mic, MessagesSquare, ThumbsUp, Clock, X,
} from 'lucide-react';
import { authApi, parseError } from '../services/api.js';
import { useAuth } from '../context/AuthContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { LogoMark } from '../components/Logo.jsx';
import { money } from '../utils/format.js';

const DRAFT_KEY = 'sw-onboarding-draft';

const INCOME_RANGES = [
  { value: 15000, label: 'Under ₹20,000' },
  { value: 30000, label: '₹20,000 – ₹40,000' },
  { value: 55000, label: '₹40,000 – ₹75,000' },
  { value: 100000, label: '₹75,000 – ₹1.5L' },
  { value: 200000, label: 'Above ₹1.5L' },
];

const SPEND = [
  { value: 'Food', icon: Utensils },
  { value: 'Shopping', icon: ShoppingBag },
  { value: 'Travel', icon: Plane },
  { value: 'Entertainment', icon: Clapperboard },
  { value: 'Education', icon: GraduationCap },
  { value: 'Other', icon: MoreHorizontal },
];

const GOALS = [
  { value: 'save', label: 'Save money', hint: 'Build the habit', icon: PiggyBank },
  { value: 'buy', label: 'Buy something', hint: 'A phone, bike, trip…', icon: ShoppingCart },
  { value: 'emergency', label: 'Emergency fund', hint: 'A safety cushion', icon: ShieldCheck },
  { value: 'invest', label: 'Start investing', hint: 'Grow money over time', icon: TrendingUp },
  { value: 'manage', label: 'Manage expenses', hint: 'Know where it goes', icon: Wallet },
];

const INVEST = [
  { value: 'yes', label: 'Yes', icon: ThumbsUp },
  { value: 'maybe', label: 'Maybe later', icon: Clock },
  { value: 'no', label: 'Not right now', icon: X },
];

const MODES = [
  { value: 'typing', label: 'Typing', hint: 'Quick and quiet', icon: Keyboard },
  { value: 'voice', label: 'Voice', hint: 'Just ask out loud', icon: Mic },
  { value: 'both', label: 'Both', hint: 'Whatever suits the moment', icon: MessagesSquare },
];

const EMPTY = {
  monthlyIncome: null,
  topSpendCategories: [],
  primaryGoal: null,
  monthlySavingsTarget: null,
  investingInterest: null,
  interactionMode: null,
};

function loadDraft() {
  try {
    return { ...EMPTY, ...JSON.parse(localStorage.getItem(DRAFT_KEY) || '{}') };
  } catch {
    return EMPTY;
  }
}

/** Savings suggestions scale with income: 10%, 20% and 30%, rounded. */
function savingsSuggestions(income) {
  const base = income || 30000;
  return [0.1, 0.2, 0.3].map((p) => Math.max(500, Math.round((base * p) / 500) * 500));
}

function Option({ selected, onClick, icon: Icon, label, hint }) {
  return (
    <button type="button" className={`option ${selected ? 'selected' : ''}`} onClick={onClick} aria-pressed={selected}>
      {Icon && (
        <span className="oi">
          <Icon size={20} />
        </span>
      )}
      <span style={{ flex: 1 }}>
        {label}
        {hint && <small>{hint}</small>}
      </span>
      {selected && <Check size={18} color="var(--accent)" />}
    </button>
  );
}

function CustomAmount({ value, onChange, placeholder, id }) {
  return (
    <div className="input-prefix" style={{ marginTop: 14 }}>
      <span>₹</span>
      <input
        id={id}
        className="input"
        inputMode="numeric"
        placeholder={placeholder}
        value={value ?? ''}
        onChange={(e) => {
          const digits = e.target.value.replace(/[^\d]/g, '').slice(0, 9);
          onChange(digits ? Number(digits) : null);
        }}
      />
    </div>
  );
}

export default function Onboarding() {
  const { user, setUser } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [answers, setAnswers] = useState(loadDraft);
  const [step, setStep] = useState(0);
  const [dir, setDir] = useState('fwd');
  const [saving, setSaving] = useState(false);
  const [customIncome, setCustomIncome] = useState(() => !INCOME_RANGES.some((r) => r.value === loadDraft().monthlyIncome) && loadDraft().monthlyIncome != null);

  // Answers are saved as you go, so a refresh never loses progress.
  useEffect(() => {
    try {
      localStorage.setItem(DRAFT_KEY, JSON.stringify(answers));
    } catch {
      /* ignore */
    }
  }, [answers]);

  const set = (k, v) => setAnswers((a) => ({ ...a, [k]: v }));
  const first = user?.name?.split(' ')[0] || 'there';
  const suggestions = savingsSuggestions(answers.monthlyIncome);

  const steps = [
    {
      eyebrow: `Hi ${first} 👋`,
      title: 'What is your monthly income?',
      sub: 'A rough range is fine. It helps us suggest a realistic savings target.',
      body: (
        <>
          <div className="options">
            {INCOME_RANGES.map((r) => (
              <Option
                key={r.value}
                label={r.label}
                selected={!customIncome && answers.monthlyIncome === r.value}
                onClick={() => {
                  setCustomIncome(false);
                  set('monthlyIncome', r.value);
                }}
              />
            ))}
            <Option label="Enter exact amount" selected={customIncome} onClick={() => setCustomIncome(true)} />
          </div>
          {customIncome && <CustomAmount id="income" value={answers.monthlyIncome} onChange={(v) => set('monthlyIncome', v)} placeholder="e.g. 42000" />}
        </>
      ),
    },
    {
      eyebrow: 'Your spending',
      title: 'Where does most of your money go?',
      sub: 'Pick as many as you like.',
      body: (
        <div className="options three">
          {SPEND.map(({ value, icon }) => {
            const on = answers.topSpendCategories.includes(value);
            return (
              <Option
                key={value}
                icon={icon}
                label={value}
                selected={on}
                onClick={() => set('topSpendCategories', on ? answers.topSpendCategories.filter((c) => c !== value) : [...answers.topSpendCategories, value])}
              />
            );
          })}
        </div>
      ),
    },
    {
      eyebrow: 'Your goal',
      title: 'What matters most right now?',
      sub: 'We’ll shape your home screen around it.',
      body: (
        <div className="options">
          {GOALS.map((g) => (
            <Option key={g.value} icon={g.icon} label={g.label} hint={g.hint} selected={answers.primaryGoal === g.value} onClick={() => set('primaryGoal', g.value)} />
          ))}
        </div>
      ),
    },
    {
      eyebrow: 'Your target',
      title: 'How much would you like to save each month?',
      sub: answers.monthlyIncome ? `Based on ${money(answers.monthlyIncome)} a month. You can change this any time.` : 'You can change this any time.',
      body: (
        <>
          <div className="options three">
            {suggestions.map((v, i) => (
              <Option key={v} label={money(v)} hint={['Gentle start', 'Balanced', 'Ambitious'][i]} selected={answers.monthlySavingsTarget === v} onClick={() => set('monthlySavingsTarget', v)} />
            ))}
          </div>
          <CustomAmount id="target" value={suggestions.includes(answers.monthlySavingsTarget) ? null : answers.monthlySavingsTarget} onChange={(v) => set('monthlySavingsTarget', v)} placeholder="Or type your own amount" />
        </>
      ),
    },
    {
      eyebrow: 'Investing',
      title: 'Are you interested in investing?',
      sub: 'No pressure. SpendWise never gives investment advice, but we can help you build the savings first.',
      body: (
        <div className="options three">
          {INVEST.map((o) => (
            <Option key={o.value} icon={o.icon} label={o.label} selected={answers.investingInterest === o.value} onClick={() => set('investingInterest', o.value)} />
          ))}
        </div>
      ),
    },
    {
      eyebrow: 'Last one',
      title: 'How would you like to talk to SpendWise?',
      sub: 'Ask things like “How much did I spend this week?”',
      body: (
        <div className="options three">
          {MODES.map((o) => (
            <Option key={o.value} icon={o.icon} label={o.label} hint={o.hint} selected={answers.interactionMode === o.value} onClick={() => set('interactionMode', o.value)} />
          ))}
        </div>
      ),
    },
  ];

  const total = steps.length;
  const current = steps[step];

  async function finish(skipAll = false) {
    setSaving(true);
    try {
      const body = skipAll ? {} : Object.fromEntries(Object.entries(answers).filter(([, v]) => v != null && !(Array.isArray(v) && !v.length)));
      const r = await authApi.completeOnboarding(body);
      try {
        localStorage.removeItem(DRAFT_KEY);
      } catch {
        /* ignore */
      }
      setUser(r.data.user);
      toast.success('Your SpendWise is ready');
      navigate('/dashboard', { replace: true });
    } catch (e) {
      toast.error(parseError(e).message);
      setSaving(false);
    }
  }

  const next = () => {
    if (step === total - 1) return finish();
    setDir('fwd');
    setStep((s) => s + 1);
  };
  const back = () => {
    setDir('back');
    setStep((s) => Math.max(0, s - 1));
  };

  return (
    <div className="onboard">
      <div className="onboard-top">
        <LogoMark size={36} />
        <div
          className="onboard-progress"
          role="progressbar"
          aria-valuemin={1}
          aria-valuemax={total}
          aria-valuenow={step + 1}
          aria-label={`Question ${step + 1} of ${total}`}
        >
          <span style={{ width: `${((step + 1) / total) * 100}%` }} />
        </div>
        <span className="muted num" style={{ fontSize: 13, fontWeight: 600 }}>
          {step + 1}/{total}
        </span>
        <button className="btn btn-ghost btn-sm" onClick={() => finish(true)} disabled={saving}>
          Skip setup
        </button>
      </div>

      <div className="onboard-body">
        <section key={step} className={`onboard-step ${dir === 'back' ? 'back' : ''}`} aria-live="polite">
          <div className="eyebrow" style={{ color: 'var(--accent)' }}>
            {current.eyebrow}
          </div>
          <h1>{current.title}</h1>
          <p className="sub">{current.sub}</p>
          {current.body}
          <div className="onboard-nav">
            <button className="btn btn-ghost" onClick={back} disabled={step === 0 || saving} style={{ visibility: step === 0 ? 'hidden' : 'visible' }}>
              <ArrowLeft size={18} /> Back
            </button>
            <div className="row">
              <button className="btn btn-ghost" onClick={next} disabled={saving}>
                Skip
              </button>
              <button className="btn btn-primary btn-lg" onClick={next} disabled={saving}>
                {saving ? <span className="spinner" /> : step === total - 1 ? 'Finish' : 'Continue'}
                {!saving && <ArrowRight size={18} />}
              </button>
            </div>
          </div>
        </section>
      </div>
    </div>
  );
}
