import { useState } from 'react';
import { language, t } from '../i18n';

interface Recogniser {
  lang: string; onresult: (e: { results: { 0: { transcript: string } }[] }) => void;
  onerror: () => void; onend: () => void; start: () => void;
}
const speechWindow = window as unknown as { SpeechRecognition?: new () => Recogniser; webkitSpeechRecognition?: new () => Recogniser };
const Recognition = speechWindow.SpeechRecognition ?? speechWindow.webkitSpeechRecognition;
const locale = () => ({ hi: 'hi-IN', kn: 'kn-IN' }[language()] ?? 'en-IN');

/** Dictation into the question box. Shown only where the browser supports it. */
export function Dictate({ onText }: { onText: (text: string) => void }) {
  const [listening, setListening] = useState(false);
  if (!Recognition) return null;
  return (
    <>
      <button type="button" className="ghost" disabled={listening} onClick={() => {
        const r = new Recognition();
        r.lang = locale();
        r.onresult = (e) => onText(e.results[0][0].transcript);
        r.onerror = r.onend = () => setListening(false);
        setListening(true);
        r.start();
      }}>{listening ? 'Listening…' : 'Speak your question'}</button>
      <small className="muted">{t('Your browser may send the audio to its maker to turn it into text.')}</small>
    </>
  );
}

export function ReadAloud({ text }: { text: string }) {
  if (!('speechSynthesis' in window)) return null;
  return (
    <button type="button" className="link" onClick={() => {
      speechSynthesis.cancel();
      const u = new SpeechSynthesisUtterance(text);
      u.lang = locale();
      speechSynthesis.speak(u);
    }}>{t('Read aloud')}</button>
  );
}
