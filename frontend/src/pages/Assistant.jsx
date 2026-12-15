import { useCallback, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Send, Sparkles, Info, RotateCcw, Mic, Square, Volume2, VolumeX, Keyboard } from 'lucide-react';
import { aiApi, authApi, parseError } from '../services/api.js';
import { Markdown } from '../utils/markdown.jsx';
import { useAuth } from '../context/AuthContext.jsx';
import { initials } from '../utils/format.js';
import { useSpeechRecognition, useSpeechSynthesis } from '../hooks/useVoice.js';

const SUGGESTIONS = [
  'How much did I spend this week?',
  'How much can I save this month?',
  'Where am I spending too much?',
  'Can I afford a new phone for ₹15,000?',
  'How much should I save every day to reach my goal?',
  'Show my biggest expenses',
];

const STORE_KEY = 'sw-chat';

function Waveform({ levels, state }) {
  return (
    <div className={`wave ${state}`} aria-hidden="true">
      {levels.map((l, i) => (
        <span key={i} style={{ height: state === 'listening' ? 6 + l * 40 : undefined, animationDelay: `${(i % 6) * 0.08}s` }} />
      ))}
    </div>
  );
}

export default function Assistant() {
  const { user, setUser } = useAuth();
  const [params, setParams] = useSearchParams();
  const [messages, setMessages] = useState(() => {
    try {
      const saved = JSON.parse(sessionStorage.getItem(`${STORE_KEY}-${user?._id}`) || '[]');
      return Array.isArray(saved) ? saved : [];
    } catch {
      return [];
    }
  });
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [disclaimer, setDisclaimer] = useState('AI insights are for information only and are not professional financial advice.');
  const prefs = user?.preferences || {};
  const [voiceOn, setVoiceOn] = useState(prefs.voiceReplies !== false);
  const scrollRef = useRef(null);
  const messagesRef = useRef(messages);
  messagesRef.current = messages;
  const lastVia = useRef('text');
  const tts = useSpeechSynthesis();

  const send = useCallback(
    async (text, via = 'text') => {
      const message = (text ?? '').trim();
      if (!message || sending) return;
      lastVia.current = via;
      setInput('');
      tts.cancel();
      const history = messagesRef.current.filter((x) => !x.error).slice(-6).map((x) => ({ role: x.role, content: x.content }));
      setMessages((m) => [...m, { role: 'user', content: message, via }]);
      setSending(true);
      try {
        const r = await aiApi.chat({ message, history });
        setDisclaimer(r.data.disclaimer);
        setMessages((m) => [...m, { role: 'assistant', content: r.data.answer, source: r.data.source, notice: r.data.notice }]);
        if (voiceOn && via === 'voice') tts.speak(r.data.answer, { rate: prefs.voiceRate || 1 });
      } catch (err) {
        setMessages((m) => [...m, { role: 'assistant', content: parseError(err).message, error: true }]);
      } finally {
        setSending(false);
      }
    },
    [sending, voiceOn, prefs.voiceRate, tts]
  );

  const stt = useSpeechRecognition({ onFinal: (t) => send(t, 'voice') });

  // Opened from the floating mic button: start listening straight away.
  useEffect(() => {
    if (params.get('voice') === '1') {
      setParams({}, { replace: true });
      if (stt.supported) stt.start();
    }
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    scrollRef.current?.scrollTo({ top: scrollRef.current.scrollHeight, behavior: 'smooth' });
    try {
      sessionStorage.setItem(`${STORE_KEY}-${user?._id}`, JSON.stringify(messages.slice(-30)));
    } catch {
      /* ignore */
    }
  }, [messages, sending, user]);

  async function toggleVoiceReplies() {
    const next = !voiceOn;
    setVoiceOn(next);
    if (!next) tts.cancel();
    try {
      const r = await authApi.updateProfile({ preferences: { voiceReplies: next } });
      setUser(r.data.user);
    } catch {
      /* preference still applies for this session */
    }
  }

  const state = stt.listening ? 'listening' : sending ? 'thinking' : 'idle';
  const status = stt.listening ? 'Listening…' : sending ? 'Thinking…' : tts.speaking ? 'Speaking…' : stt.supported ? 'Tap the mic and ask' : 'Type your question below';
  const lastAnswer = [...messages].reverse().find((m) => m.role === 'assistant' && !m.error);

  return (
    <>
      <div className="page-header">
        <div>
          <h1>SpendWise AI</h1>
          <p>Ask by voice or text. Every number comes from your own transactions.</p>
        </div>
        <div className="page-actions">
          {tts.supported && (
            <button className="btn btn-secondary" onClick={toggleVoiceReplies} aria-pressed={voiceOn}>
              {voiceOn ? <Volume2 size={16} /> : <VolumeX size={16} />} Voice replies {voiceOn ? 'on' : 'off'}
            </button>
          )}
          {messages.length > 0 && (
            <button className="btn btn-ghost" onClick={() => { tts.cancel(); setMessages([]); }}>
              <RotateCcw size={16} /> New chat
            </button>
          )}
        </div>
      </div>

      <div className="assistant">
        <section className="voice-stage" aria-label="Voice assistant">
          <button
            className={`mic ${stt.listening ? 'listening' : ''}`}
            onClick={() => (stt.listening ? stt.stop() : stt.start())}
            disabled={!stt.supported || sending}
            aria-label={stt.listening ? 'Stop listening' : 'Start voice question'}
          >
            {stt.listening ? <Square size={30} fill="currentColor" /> : <Mic size={36} />}
          </button>
          <Waveform levels={stt.levels} state={state} />
          <div className="voice-status" aria-live="polite">{status}</div>
          <div className="voice-transcript">
            {stt.listening ? stt.interim || 'Go ahead, I’m listening' : stt.error ? '' : tts.speaking ? 'Tap the mic to interrupt' : ''}
          </div>
          {stt.error && (
            <div className="alert" style={{ background: 'rgba(255,255,255,.14)', color: '#fff', maxWidth: 520, margin: '10px auto 0', justifyContent: 'center' }} role="alert">
              {stt.error}
            </div>
          )}
          {!stt.supported && (
            <p style={{ fontSize: 13, opacity: 0.8, marginTop: 8 }}>
              <Keyboard size={14} style={{ verticalAlign: -2 }} /> This browser doesn’t support voice input. Typing works everywhere.
            </p>
          )}
          {!messages.length && (
            <div className="suggestions" style={{ justifyContent: 'center', marginTop: 20, position: 'relative' }}>
              {SUGGESTIONS.map((s) => (
                <button key={s} className="chip" onClick={() => send(s)}>
                  {s}
                </button>
              ))}
            </div>
          )}
          {tts.supported && lastAnswer && !tts.speaking && !stt.listening && !sending && (
            <button className="btn btn-sm" style={{ marginTop: 14, background: 'rgba(255,255,255,.14)', color: '#fff', position: 'relative' }} onClick={() => tts.speak(lastAnswer.content, { rate: prefs.voiceRate || 1 })}>
              <Volume2 size={14} /> Read last answer
            </button>
          )}
        </section>

        <div className="card chat">
          <div className="chat-scroll" ref={scrollRef} aria-live="polite">
            {!messages.length && (
              <div className="empty" style={{ margin: 'auto', maxWidth: 520 }}>
                <div className="icon">
                  <Sparkles size={22} />
                </div>
                <h4>Hi {user?.name?.split(' ')[0]}, what would you like to know?</h4>
                <p>I work out every figure from your records on the server first, then explain it. If I don’t have the data, I’ll say so.</p>
              </div>
            )}
            {messages.map((m, i) => (
              <div key={i} className={`msg ${m.role === 'user' ? 'user' : 'bot'}`}>
                {m.role === 'user' ? (
                  <span className="avatar" style={{ width: 32, height: 32, fontSize: 12 }}>
                    {initials(user?.name)}
                  </span>
                ) : (
                  <span className="bot-avatar">
                    <Sparkles size={16} />
                  </span>
                )}
                <div>
                  <div className="msg-bubble" style={m.error ? { background: 'var(--negative-soft)', color: 'var(--negative)' } : undefined}>
                    {m.role === 'user' ? m.content : <Markdown text={m.content} />}
                  </div>
                  {m.role === 'user' && m.via === 'voice' && (
                    <div className="msg-meta" style={{ justifyContent: 'flex-end' }}>
                      <Mic size={11} /> Spoken
                    </div>
                  )}
                  {m.role === 'assistant' && !m.error && (
                    <div className="msg-meta">
                      {m.source === 'openai' ? 'AI answer based on your data' : 'Calculated by SpendWise from your data'}
                      {m.notice && <> · {m.notice}</>}
                      {tts.supported && (
                        <button className="icon-btn sm" style={{ width: 22, height: 22 }} onClick={() => tts.speak(m.content, { rate: prefs.voiceRate || 1 })} aria-label="Read this answer aloud">
                          <Volume2 size={12} />
                        </button>
                      )}
                    </div>
                  )}
                </div>
              </div>
            ))}
            {sending && (
              <div className="msg bot">
                <span className="bot-avatar">
                  <Sparkles size={16} />
                </span>
                <div className="msg-bubble typing" aria-label="Assistant is thinking">
                  <span />
                  <span />
                  <span />
                </div>
              </div>
            )}
          </div>
          {messages.length > 0 && (
            <div className="suggestions" style={{ padding: '0 16px 12px' }}>
              {SUGGESTIONS.slice(0, 4).map((s) => (
                <button key={s} className="chip" onClick={() => send(s)} disabled={sending}>
                  {s}
                </button>
              ))}
            </div>
          )}
          <form
            className="chat-input"
            onSubmit={(e) => {
              e.preventDefault();
              send(input);
            }}
          >
            <input className="input" placeholder="Ask about your money…" value={input} onChange={(e) => setInput(e.target.value)} maxLength={1000} aria-label="Message" disabled={sending} />
            <button className="btn btn-primary" type="submit" disabled={sending || !input.trim()} aria-label="Send">
              <Send size={16} />
            </button>
          </form>
        </div>
      </div>
      <p className="muted row" style={{ fontSize: 12, marginTop: 12, gap: 6, alignItems: 'flex-start' }}>
        <Info size={14} style={{ flexShrink: 0, marginTop: 2 }} /> {disclaimer} Voice input uses your browser’s speech recognition; only the recognised text is sent to SpendWise.
      </p>
    </>
  );
}
