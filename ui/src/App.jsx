import { useEffect, useState } from 'react';
import { isLoggedIn, login, logout } from './api.js';
import Learn from './tabs/Learn.jsx';
import Patients from './tabs/Patients.jsx';
import Campaigns from './tabs/Campaigns.jsx';
import Live from './tabs/Live.jsx';
import Reports from './tabs/Reports.jsx';
import DeadLetters from './tabs/DeadLetters.jsx';
import Audit from './tabs/Audit.jsx';

const TABS = [
  ['learn', '0 · How it works'],
  ['patients', '1 · Patients'],
  ['campaigns', '2 · Campaigns'],
  ['live', '3 · Live view'],
  ['reports', '4 · Reports'],
  ['dlq', 'Dead letters'],
  ['audit', 'Audit log'],
];

function Login({ onDone }) {
  const [username, setUsername] = useState('staff');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    try {
      await login(username, password);
      onDone();
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="login">
      <form onSubmit={submit} className="card">
        <h2>CarePulse</h2>
        <p className="hint">Log in as the staff user (default password: staff-password, or the value in your .env).</p>
        <input value={username} onChange={(e) => setUsername(e.target.value)} placeholder="username" />
        <input
          type="password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          placeholder="password"
          autoFocus
        />
        {error && <p className="error">⚠ {error}</p>}
        <button type="submit">Log in</button>
      </form>
    </div>
  );
}

export default function App() {
  const [authed, setAuthed] = useState(isLoggedIn());
  const [tab, setTab] = useState('learn');
  const [campaignId, setCampaignId] = useState('');
  const [toast, setToast] = useState(null);

  useEffect(() => {
    const onLogout = () => setAuthed(false);
    window.addEventListener('cp-logout', onLogout);
    return () => window.removeEventListener('cp-logout', onLogout);
  }, []);

  const notify = (msg, type = 'ok') => {
    setToast({ msg, type });
    setTimeout(() => setToast(null), 4000);
  };

  if (!authed) return <Login onDone={() => setAuthed(true)} />;

  const common = { campaignId, setCampaignId, setTab, notify };
  return (
    <div className="app">
      <nav>
        <strong className="logo">CarePulse</strong>
        {TABS.map(([id, label]) => (
          <button key={id} className={tab === id ? 'tab active' : 'tab'} onClick={() => setTab(id)}>
            {label}
          </button>
        ))}
        <span className="spacer" />
        <button className="ghost" onClick={logout}>Log out</button>
      </nav>
      <main>
        {tab === 'learn' && <Learn {...common} />}
        {tab === 'patients' && <Patients {...common} />}
        {tab === 'campaigns' && <Campaigns {...common} />}
        {tab === 'live' && <Live {...common} />}
        {tab === 'reports' && <Reports {...common} />}
        {tab === 'dlq' && <DeadLetters {...common} />}
        {tab === 'audit' && <Audit {...common} />}
      </main>
      {toast && <div className={`toast ${toast.type}`}>{toast.msg}</div>}
    </div>
  );
}
