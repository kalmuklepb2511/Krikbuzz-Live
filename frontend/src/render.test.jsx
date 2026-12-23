import { beforeAll, describe, expect, it } from 'vitest';
import { renderToString } from 'react-dom/server';
import { StaticRouter } from 'react-router-dom/server';
import { Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth';
import Layout from './pages/Layout';
import Match from './pages/Match';
import AuthPage from './pages/AuthPage';
import Feed from './components/Feed';
import Leaderboard from './components/Leaderboard';

beforeAll(() => { globalThis.localStorage = { getItem: () => null, setItem() {}, removeItem() {} }; });

const page = (url) => renderToString(
  <StaticRouter location={url}>
    <AuthProvider>
      <Routes>
        <Route element={<Layout />}>
          <Route index element={<Match />} />
          <Route path="login" element={<AuthPage mode="login" />} />
          <Route path="register" element={<AuthPage mode="signup" />} />
        </Route>
      </Routes>
    </AuthProvider>
  </StaticRouter>
);

describe('pages render without errors', () => {
  it('match page has every feature card', () => {
    const h = page('/');
    for (const t of ['Ball-by-ball', 'Predict next over', 'Innings summary', 'Leaderboard', 'Ask the Match', 'Fan chat', 'Wicket alerts', 'Skip to content']) expect(h).toContain(t);
  });
  it('login and register are separate pages', () => {
    expect(page('/login')).toContain('Log in');
    expect(page('/register')).toContain('Create account');
  });
});

describe('components', () => {
  const b = { seq: 7, over: 1, ball: 3, bowler: 'J. Carter', batter: 'R. Verma', kind: 'run', runs: 4, batterRuns: 4, wicket: false };
  it('feed shows the ball, its chip and commentary', () => {
    const h = renderToString(<Feed balls={[b]} commentary={{ 7: 'Cracking four!' }} loading={false} />);
    expect(h).toContain('J. Carter'); expect(h).toContain('Cracking four!'); expect(h).toContain('aria-label="four"');
  });
  it('feed has empty and loading states', () => {
    expect(renderToString(<Feed balls={[]} commentary={{}} loading={false} />)).toContain('Waiting for the first ball');
    expect(renderToString(<Feed balls={[]} commentary={{}} loading />)).toContain('Loading the match');
  });
  it('leaderboard escapes names and shows points', () => {
    const h = renderToString(<Leaderboard rows={[{ user_id: 1, name: '<b>x</b>', points: 13 }]} />);
    expect(h).toMatch(/13(<!-- -->)? pts/); expect(h).not.toContain('<b>x</b>');
  });
});
