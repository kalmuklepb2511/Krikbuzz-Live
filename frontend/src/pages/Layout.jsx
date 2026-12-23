import { Link, Outlet } from 'react-router-dom';
import { useAuth } from '../auth';

export default function Layout() {
  const { token, name, role, logout } = useAuth();
  return (
    <>
      <a className="skip" href="#main">Skip to content</a>
      <header className="top">
        <div className="wrap bar">
          <Link className="logo" to="/">🏏 KRiKBUZZ <small>LIVE</small></Link>
          <nav className="nav" aria-label="Account">
            {token ? (
              <>
                <span>{name} · {role.toUpperCase()}</span>
                <button className="out" onClick={logout}>Log out</button>
              </>
            ) : (
              <>
                <Link to="/login">Log in</Link>
                <Link to="/register">Register</Link>
              </>
            )}
          </nav>
        </div>
      </header>
      <main className="wrap" id="main" tabIndex={-1}><Outlet /></main>
      <footer>KRiKBUZZ LIVE · Demo match simulator · Built for fans</footer>
    </>
  );
}
