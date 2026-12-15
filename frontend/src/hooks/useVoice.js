import { useCallback, useEffect, useRef, useState } from 'react';

/**
 * Voice input/output using the browser's built-in Web Speech API.
 * - Speech-to-text: SpeechRecognition (Chrome, Edge, Safari). In Chrome the audio is
 *   processed by the browser vendor's speech service; no key is needed and nothing
 *   passes through SpendWise's server except the final text.
 * - Text-to-speech: speechSynthesis (all modern browsers, runs on-device).
 * - Waveform: real microphone levels via getUserMedia + AnalyserNode.
 */

const Recognition = typeof window !== 'undefined' ? window.SpeechRecognition || window.webkitSpeechRecognition : null;

export const speechSupported = Boolean(Recognition);
export const ttsSupported = typeof window !== 'undefined' && 'speechSynthesis' in window;

const ERRORS = {
  'not-allowed': 'Microphone access is blocked. Allow it from the lock icon in your browser’s address bar, or type your question instead.',
  'service-not-allowed': 'Voice input is not available in this browser. You can type your question instead.',
  'no-speech': 'I didn’t catch that. Tap the mic and try again.',
  'audio-capture': 'No microphone was found. Check that one is connected, or type instead.',
  network: 'Voice recognition needs an internet connection. You can still type your question.',
};

export function useSpeechRecognition({ onFinal, lang = 'en-IN' } = {}) {
  const [listening, setListening] = useState(false);
  const [interim, setInterim] = useState('');
  const [error, setError] = useState('');
  const [levels, setLevels] = useState(() => Array(24).fill(0));
  const recRef = useRef(null);
  const audioRef = useRef(null);
  const finalRef = useRef('');
  const onFinalRef = useRef(onFinal);
  onFinalRef.current = onFinal;

  const stopMeter = useCallback(() => {
    const a = audioRef.current;
    if (!a) return;
    cancelAnimationFrame(a.raf);
    a.stream.getTracks().forEach((t) => t.stop());
    a.ctx.close().catch(() => {});
    audioRef.current = null;
    setLevels(Array(24).fill(0));
  }, []);

  const startMeter = useCallback(async () => {
    if (!navigator.mediaDevices?.getUserMedia) return;
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const ctx = new (window.AudioContext || window.webkitAudioContext)();
      const analyser = ctx.createAnalyser();
      analyser.fftSize = 64;
      ctx.createMediaStreamSource(stream).connect(analyser);
      const buf = new Uint8Array(analyser.frequencyBinCount);
      const a = { stream, ctx, raf: 0 };
      audioRef.current = a;
      const tick = () => {
        analyser.getByteFrequencyData(buf);
        setLevels(Array.from({ length: 24 }, (_, i) => buf[(i % 24) + 1] / 255));
        a.raf = requestAnimationFrame(tick);
      };
      tick();
    } catch {
      /* The waveform is decorative; recognition reports permission errors itself. */
    }
  }, []);

  const stop = useCallback(() => {
    recRef.current?.stop();
  }, []);

  const start = useCallback(() => {
    if (!Recognition) {
      setError('Voice input is not supported in this browser. Try Chrome, Edge or Safari, or type your question.');
      return;
    }
    if (recRef.current) return;
    window.speechSynthesis?.cancel();
    setError('');
    setInterim('');
    finalRef.current = '';
    const rec = new Recognition();
    rec.lang = lang;
    rec.interimResults = true;
    rec.continuous = false;
    rec.maxAlternatives = 1;
    rec.onstart = () => {
      setListening(true);
      startMeter();
    };
    rec.onresult = (e) => {
      let text = '';
      for (let i = 0; i < e.results.length; i += 1) {
        text += e.results[i][0].transcript;
        if (e.results[i].isFinal) finalRef.current = text;
      }
      setInterim(text);
    };
    rec.onerror = (e) => {
      if (e.error !== 'aborted') setError(ERRORS[e.error] || 'Voice input stopped unexpectedly. Please try again.');
    };
    rec.onend = () => {
      setListening(false);
      stopMeter();
      recRef.current = null;
      const text = (finalRef.current || '').trim();
      if (text) onFinalRef.current?.(text);
    };
    recRef.current = rec;
    try {
      rec.start();
    } catch {
      recRef.current = null;
      setError('Could not start the microphone. Please try again.');
    }
  }, [lang, startMeter, stopMeter]);

  useEffect(
    () => () => {
      recRef.current?.abort();
      stopMeter();
    },
    [stopMeter]
  );

  return { supported: speechSupported, listening, interim, error, levels, start, stop, setError };
}

/** Plain text suitable for reading aloud (no markdown, ₹ spoken as rupees). */
export function toSpeech(md) {
  return String(md)
    .replace(/\*\*|__|`|#+\s/g, '')
    .replace(/^\s*[-*]\s+/gm, '')
    .replace(/^\s*(\d+)\.\s+/gm, '$1, ')
    .replace(/₹\s?([\d,]+(?:\.\d+)?)/g, (_, n) => `${n.replace(/\.00$/, '')} rupees`)
    .replace(/[→]/g, ', ')
    .replace(/\(([^)]*)\)/g, ', $1,')
    .replace(/\n+/g, '. ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function useSpeechSynthesis() {
  const [speaking, setSpeaking] = useState(false);
  const speak = useCallback((text, { rate = 1 } = {}) => {
    if (!ttsSupported || !text) return;
    const synth = window.speechSynthesis;
    synth.cancel();
    const u = new SpeechSynthesisUtterance(toSpeech(text));
    const voices = synth.getVoices();
    u.voice = voices.find((v) => v.lang === 'en-IN') || voices.find((v) => v.lang?.startsWith('en')) || null;
    u.lang = u.voice?.lang || 'en-IN';
    u.rate = rate;
    u.onstart = () => setSpeaking(true);
    u.onend = () => setSpeaking(false);
    u.onerror = () => setSpeaking(false);
    synth.speak(u);
  }, []);
  const cancel = useCallback(() => {
    if (ttsSupported) window.speechSynthesis.cancel();
    setSpeaking(false);
  }, []);
  useEffect(() => cancel, [cancel]);
  return { supported: ttsSupported, speaking, speak, cancel };
}
