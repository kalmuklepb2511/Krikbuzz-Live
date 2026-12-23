import { useEffect, useRef, useState } from 'react';
import { post } from '../api';
import { MATCH } from '../lib';

export default function Chat({ token, messages, onAuthError }) {
  const [text, setText] = useState('');
  const [err, setErr] = useState('');
  const box = useRef(null);
  useEffect(() => { if (box.current) box.current.scrollTop = box.current.scrollHeight; }, [messages.length]);

  const send = async (e) => {
    e.preventDefault(); setErr('');
    try { await post(`/matches/${MATCH}/chat`, token, { text }); setText(''); } // the message comes back over the WebSocket
    catch (x) { setErr(x.message); if (x.status === 401) onAuthError(); }
  };
  return (
    <section className="card" aria-labelledby="h-chat">
      <h2 id="h-chat">💬 Fan chat</h2>
      <ul className="chatbox" ref={box} aria-live="polite">
        {messages.length === 0 && <li className="mut">No messages yet. Say hello!</li>}
        {messages.map((m, i) => <li key={i}><b>{m.name}:</b> {m.text}</li>)}
      </ul>
      <form className="row" onSubmit={send}>
        <input value={text} onChange={(e) => setText(e.target.value)} aria-label="Chat message" placeholder="Say something…" maxLength={280} required />
        <button className="pri">Send</button>
      </form>
      <div className="err small" role="alert">{err}</div>
    </section>
  );
}
