import { useState } from 'react';
import { CheckCircle2, Copy, Radio, RefreshCw, ShieldCheck } from 'lucide-react';
import { liveApi, parseError } from '../services/api.js';
import { useLive } from '../context/LiveContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { Button, Card, ConfirmDialog, Loading } from '../components/ui.jsx';
import { timeAgo } from '../utils/format.js';

const WORDS = [
  ['debited', 'Money going out. Most banks use this word.'],
  ['credited', 'Money coming in.'],
  ['Sent Rs', 'UPI payments from HDFC Bank and Kotak.'],
  ['Received Rs', 'Money coming in to Kotak.'],
  ['spent', 'Card payments.'],
  ['withdrawn', 'Cash from an ATM.'],
];

function Steps({ children }) {
  return <ol className="live-steps">{children}</ol>;
}

export default function LiveUpdates() {
  const { status, refresh } = useLive();
  const toast = useToast();
  const [link, setLink] = useState('');
  const [busy, setBusy] = useState(false);
  const [confirm, setConfirm] = useState(null); // 'renew' | 'off'

  async function run(fn) {
    setBusy(true);
    try {
      await fn();
      await refresh();
    } catch (err) {
      toast.error(parseError(err).message);
    } finally {
      setBusy(false);
      setConfirm(null);
    }
  }
  const create = () => run(async () => {
    const { data } = await liveApi.connect();
    setLink(window.location.origin + data.path);
  });
  const turnOff = () => run(async () => {
    await liveApi.disconnect();
    setLink('');
    toast.success('Live updates turned off');
  });

  async function copy() {
    try {
      await navigator.clipboard.writeText(link);
      toast.success('Link copied');
    } catch {
      toast.error('Press and hold the link to copy it');
    }
  }

  if (!status) return <Loading />;
  const working = status.connected && status.lastReceivedAt;

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Live updates</h1>
          <p>When your bank texts you about a payment, your iPhone passes it on and it appears here by itself.</p>
        </div>
      </div>

      <div className="stack">
        <Card>
          <div className="row wrap" style={{ gap: 14 }}>
            <span className={`stat-icon ${working ? 'tone-pos' : 'tone-info'}`}>{working ? <CheckCircle2 size={18} /> : <Radio size={18} />}</span>
            <div style={{ flex: 1, minWidth: 200 }}>
              <b>{working ? 'Live updates are working' : status.connected ? 'Waiting for the first message from your iPhone' : 'Live updates are off'}</b>
              <div className="muted" style={{ fontSize: 13 }}>
                {working ? `${status.lastResult} · ${timeAgo(status.lastReceivedAt)}` : status.connected ? 'Finish the steps below. This changes when a bank message arrives.' : 'Set it up once, in about five minutes, on your iPhone.'}
              </div>
            </div>
            {status.connected ? (
              <div className="row">
                <button className="btn btn-secondary btn-sm" disabled={busy} onClick={() => setConfirm('renew')}><RefreshCw size={14} /> New link</button>
                <button className="btn btn-ghost btn-sm" disabled={busy} onClick={() => setConfirm('off')}>Turn off</button>
              </div>
            ) : (
              <Button loading={busy} onClick={create}>Create my private link</Button>
            )}
          </div>
          {link && (
            <div className="stack" style={{ gap: 10, marginTop: 18 }}>
              <label htmlFor="live-link"><b>Your private link</b></label>
              <div className="row" style={{ gap: 8 }}>
                <input id="live-link" className="input" readOnly value={link} onFocus={(e) => e.target.select()} />
                <Button onClick={copy}><Copy size={15} /> Copy</Button>
              </div>
              <p className="muted" style={{ fontSize: 13 }}>It is shown only once, so copy it now and don't share it. If you lose it, make a new one.</p>
            </div>
          )}
        </Card>

        <Card title="Set it up on your iPhone" subtitle="Open this page on your iPhone, so you can copy the link there.">
          <Steps>
            <li>Create your private link above and press <b>Copy</b>.</li>
            <li>Open the <b>Shortcuts</b> app. It comes with your iPhone.</li>
            <li>Tap <b>Automation</b>, then <b>+</b>, then <b>Message</b>.</li>
            <li>Tap <b>Message Contains</b> and type <b>debited</b>. Leave Sender empty.</li>
            <li>Choose <b>Run Immediately</b>, then tap <b>Next</b>.</li>
            <li>Tap <b>New Blank Automation</b>, then add the action <b>Get Contents of URL</b>.</li>
            <li>Paste your link into <b>URL</b>. Tap the arrow to see more options.</li>
            <li>Set <b>Method</b> to <b>POST</b> and <b>Request Body</b> to <b>JSON</b>.</li>
            <li>Tap <b>Add new field</b>, then <b>Text</b>. For the key, type <b>text</b>. For the value, choose <b>Shortcut Input</b>.</li>
            <li>Tap <b>Done</b>. Then do steps 3 to 10 again with the word <b>credited</b>, for money coming in.</li>
          </Steps>
          <p className="text-2" style={{ marginTop: 14 }}><b>To test it,</b> ask someone to text you the word “debited”. The box at the top should change within a minute, and nothing is saved. The exact button names can differ a little between iOS versions.</p>
        </Card>

        <Card title="Which words to use" subtitle="Look at an old SMS from your bank and make one automation for each word it uses.">
          <div className="live-words">
            {WORDS.map(([w, about]) => (
              <div key={w}><code>{w}</code><span className="text-2">{about}</span></div>
            ))}
          </div>
          <p className="muted" style={{ fontSize: 13, marginTop: 12 }}>If you pay your credit card bill from your bank account, use either the card messages or the bill payment. Using both counts the same money twice.</p>
        </Card>

        <div className="alert alert-info">
          <ShieldCheck size={16} />
          <span>The link can only add payments. It can't see your data, and SpendWise can't touch your bank account. Your iPhone sends any message containing your chosen word, which can include an OTP message. SpendWise ignores those and never stores the text of any message. If your bank doesn't text you about a payment, it won't appear until you add your statement.</span>
        </div>
      </div>

      <ConfirmDialog open={confirm === 'renew'} loading={busy} title="Make a new link?" message="Your current link stops working. You'll need to paste the new one into each automation on your iPhone." confirmLabel="Make new link" onConfirm={create} onClose={() => setConfirm(null)} />
      <ConfirmDialog open={confirm === 'off'} loading={busy} title="Turn off live updates?" message="New bank messages will no longer be added. Payments already saved stay." confirmLabel="Turn off" onConfirm={turnOff} onClose={() => setConfirm(null)} />
    </>
  );
}
