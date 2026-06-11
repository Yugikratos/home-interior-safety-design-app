import type { UserSession } from '../types';

type NavItem = {
  label: string;
  icon: JSX.Element;
  action: 'dashboard' | 'scroll' | 'settings' | 'soon';
  target?: string;
};

const icon = (path: JSX.Element) => (
  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{path}</svg>
);

const navItems: NavItem[] = [
  { label: 'Dashboard', action: 'dashboard', icon: icon(<><rect x="3" y="3" width="7" height="7" rx="1.5" /><rect x="14" y="3" width="7" height="7" rx="1.5" /><rect x="3" y="14" width="7" height="7" rx="1.5" /><rect x="14" y="14" width="7" height="7" rx="1.5" /></>) },
  { label: 'Projects', action: 'dashboard', icon: icon(<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z" />) },
  { label: 'Blueprints', action: 'scroll', target: 'section-blueprint', icon: icon(<><path d="M9 3 3 6v15l6-3 6 3 6-3V3l-6 3z" /><path d="M9 3v15" /><path d="M15 6v15" /></>) },
  { label: 'Design Ideas', action: 'scroll', target: 'section-suggestions', icon: icon(<><path d="M9 18h6" /><path d="M10 21h4" /><path d="M12 3a6 6 0 0 0-4 10.5c.7.6 1 1.5 1 2.5h6c0-1 .3-1.9 1-2.5A6 6 0 0 0 12 3z" /></>) },
  { label: 'Safety Check', action: 'scroll', target: 'section-safety', icon: icon(<><path d="M12 3 4 6v6c0 4.4 3.4 8.4 8 9 4.6-.6 8-4.6 8-9V6z" /><path d="m9 12 2 2 4-4" /></>) },
  { label: '2D Layout', action: 'scroll', target: 'section-layout', icon: icon(<><rect x="3" y="3" width="18" height="18" rx="2" /><path d="M3 12h10" /><path d="M13 3v18" /></>) },
  { label: 'Reports', action: 'soon', icon: icon(<><path d="M4 20V10" /><path d="M10 20V4" /><path d="M16 20v-7" /><path d="M22 20H2" /></>) },
  { label: 'Settings', action: 'settings', icon: icon(<><circle cx="12" cy="12" r="3" /><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.9l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.2a1.7 1.7 0 0 0-1-1.5 1.7 1.7 0 0 0-1.9.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.9 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.2a1.7 1.7 0 0 0 1.5-1 1.7 1.7 0 0 0-.3-1.9l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.9.3h.1a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.2a1.7 1.7 0 0 0 1 1.5h.1a1.7 1.7 0 0 0 1.9-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.9v.1a1.7 1.7 0 0 0 1.5 1h.2a2 2 0 1 1 0 4h-.2a1.7 1.7 0 0 0-1.5 1z" /></>) }
];

export function Sidebar({ active, inProject, session, onDashboard, onSettings, onLogout }: {
  active: string;
  inProject: boolean;
  session: UserSession;
  onDashboard: () => void;
  onSettings: () => void;
  onLogout: () => void;
}) {
  function handleClick(item: NavItem) {
    if (item.action === 'dashboard') {
      onDashboard();
    } else if (item.action === 'settings') {
      onSettings();
    } else if (item.action === 'scroll' && inProject && item.target) {
      window.dispatchEvent(new CustomEvent('home-design-nav', { detail: item.target }));
    }
  }

  return (
    <aside className="sidebar">
      <div className="brand-block">
        <div className="brand-mark">HD</div>
        <div>
          <strong>HomeDesign Pro</strong>
          <span>Interior planning suite</span>
        </div>
      </div>
      <nav className="side-nav" aria-label="Primary navigation">
        {navItems.map((item) => {
          const soon = item.action === 'soon';
          const inactiveScroll = item.action === 'scroll' && !inProject;
          return (
            <button
              key={item.label}
              className={active === item.label ? 'active' : ''}
              type="button"
              disabled={soon || inactiveScroll}
              title={inactiveScroll ? 'Open a project to use this section' : undefined}
              onClick={() => handleClick(item)}
            >
              {item.icon}
              {item.label}
              {soon && <span className="nav-soon">Soon</span>}
            </button>
          );
        })}
      </nav>
      <div className="sidebar-footer">
        <div className="profile-avatar">{session.name.slice(0, 1).toUpperCase()}</div>
        <div>
          <span>{session.name}</span>
          <small>{session.email}</small>
        </div>
        <button type="button" onClick={onLogout}>Logout</button>
      </div>
    </aside>
  );
}
