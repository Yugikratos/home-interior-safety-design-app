import { useEffect, useState } from 'react';
import { api } from './api';
import { AuthPage } from './pages/AuthPage';
import { Sidebar } from './components/Sidebar';
import { TopHeader } from './components/TopHeader';
import { Dashboard } from './pages/Dashboard';
import { ProjectDetailPage } from './pages/ProjectDetailPage';
import type { UserSession } from './types';
import { clearSession, readSession, saveSession } from './utils/apiClient';

export function App() {
  const [session, setSession] = useState<UserSession | null>(readSession);
  const [view, setView] = useState<{ name: 'dashboard' } | { name: 'project'; id: number }>({ name: 'dashboard' });
  const [projectMeta, setProjectMeta] = useState<{ name: string; rooms: number; ready: boolean } | null>(null);
  const [toast, setToast] = useState('');

  useEffect(() => {
    if (session) saveSession(session);
    else clearSession();
  }, [session]);

  useEffect(() => {
    api.setUnauthorizedHandler((message) => setToast(message));
    return () => api.setUnauthorizedHandler(null);
  }, []);

  useEffect(() => {
    if (!toast) return;
    const timeout = window.setTimeout(() => setToast(''), 4500);
    return () => window.clearTimeout(timeout);
  }, [toast]);

  if (!session) {
    return (
      <>
        <AuthPage onAuth={setSession} />
        {toast && <Toast message={toast} onDismiss={() => setToast('')} />}
      </>
    );
  }

  return (
    <div className="app-shell">
      <Sidebar
        active={view.name === 'dashboard' ? 'Dashboard' : 'Blueprints'}
        session={session}
        onDashboard={() => {
          setView({ name: 'dashboard' });
          setProjectMeta(null);
        }}
        onLogout={() => setSession(null)}
      />
      <div className="content-shell">
        <TopHeader
          breadcrumb={view.name === 'project' && projectMeta ? `Projects > ${projectMeta.name}` : 'Projects'}
          title={view.name === 'project' && projectMeta ? projectMeta.name : 'Project Dashboard'}
          status={view.name === 'project' && projectMeta?.ready ? 'Active' : 'Draft'}
          roomsCount={view.name === 'project' ? projectMeta?.rooms ?? 0 : 0}
          onExport={() => window.print()}
          onPrint={() => window.print()}
          onGenerate={() => window.dispatchEvent(new Event('home-design-generate'))}
        />
        {view.name === 'dashboard' ? (
          <Dashboard token={session.token} onOpenProject={(id) => setView({ name: 'project', id })} />
        ) : (
          <ProjectDetailPage
            token={session.token}
            projectId={view.id}
            onBack={() => {
              setView({ name: 'dashboard' });
              setProjectMeta(null);
            }}
            onProjectMeta={setProjectMeta}
            onNotify={setToast}
          />
        )}
      </div>
      {toast && <Toast message={toast} onDismiss={() => setToast('')} />}
    </div>
  );
}

function Toast({ message, onDismiss }: { message: string; onDismiss: () => void }) {
  return (
    <div className="toast" role="status" aria-live="polite">
      <span>{message}</span>
      <button type="button" onClick={onDismiss} aria-label="Dismiss notification">Dismiss</button>
    </div>
  );
}
