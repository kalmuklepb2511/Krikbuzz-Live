import { useCallback, useState } from 'react';
import { useAuth } from '../auth';
import { useMatch } from '../hooks/useMatch';
import { useWicketAlerts } from '../hooks/useWicketAlerts';
import Alert from '../components/Alert';
import Ask from '../components/Ask';
import Chat from '../components/Chat';
import Feed from '../components/Feed';
import Hero from '../components/Hero';
import Leaderboard from '../components/Leaderboard';
import Predict from '../components/Predict';
import Summary from '../components/Summary';

export default function Match() {
  const { token, logout } = useAuth();
  const m = useMatch();
  const alerts = useWicketAlerts(m.latest);
  const [local, setLocal] = useState('');
  const onAuthError = useCallback(() => { if (token) logout(); }, [token, logout]); // expired or invalid token: back to logged-out state

  return (
    <>
      <Hero latest={m.latest} conn={m.conn} alerts={alerts} />
      <Alert text={local || m.alert} onClose={() => { setLocal(''); m.dismissAlert(); }} />
      <div className="grid">
        <Feed balls={m.balls} commentary={m.commentary} loading={m.loading} />
        <div className="col">
          <Predict token={token} next={m.next} onAuthError={onAuthError} />
          <Summary summaries={m.summaries} />
          <Leaderboard rows={m.leaderboard} />
          <Ask token={token} onError={setLocal} />
          <Chat token={token} messages={m.chat} onAuthError={onAuthError} />
        </div>
      </div>
    </>
  );
}
