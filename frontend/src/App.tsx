import { useEffect, useState } from 'react';
import { api } from './api';
import { AuthPage } from './pages/AuthPage';
import { Sidebar } from './components/Sidebar';
import { TopHeader } from './components/TopHeader';
import { Dashboard } from './pages/Dashboard';
import { ProjectDetailPage } from './pages/ProjectDetailPage';
import { SettingsPage } from './pages/SettingsPage';
import type { UserSession } from './types';
import { clearSession, readSession, saveSession } from './utils/apiClient';

type ToastTone = 'info' | 'success' | 'error';

function toastTone(message: string): ToastTone {
  if (/could not|failed|invalid|error|unable|expired|denied|too many|required|login again/i.test(message)) return 'error';
  if (/saved|added|created|updated|deleted|removed|uploaded|arranged|detected|mapped|optimi[sz]ed/i.test(message)) return 'success';
  return 'info';
}

export function App() {
  const [session, setSession] = useState<UserSession | null>(readSession);
  const [view, setView] = useState<{ name: 'dashboard' } | { name: 'project'; id: number } | { name: 'settings' }>({ name: 'dashboard' });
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

  const inProject = view.name === 'project';
  const activeNav = inProject ? 'Blueprints' : view.name === 'settings' ? 'Settings' : 'Dashboard';

  return (
    <div className="app-shell">
      <Sidebar
        active={activeNav}
        inProject={inProject}
        session={session}
        onDashboard={() => {
          setView({ name: 'dashboard' });
          setProjectMeta(null);
        }}
        onSettings={() => {
          setView({ name: 'settings' });
          setProjectMeta(null);
        }}
        onLogout={() => {
          setSession(null);
          setView({ name: 'dashboard' });
          setProjectMeta(null);
        }}
      />
      <div className="content-shell">
        <TopHeader
          breadcrumb={inProject && projectMeta ? `Projects > ${projectMeta.name}` : view.name === 'settings' ? 'Account > Settings' : 'Projects'}
          title={inProject && projectMeta ? projectMeta.name : view.name === 'settings' ? 'Settings' : 'Project Dashboard'}
          status={inProject && projectMeta?.ready ? 'Active' : 'Draft'}
          roomsCount={inProject ? projectMeta?.rooms ?? 0 : 0}
          inProject={inProject}
          canGenerate={Boolean(inProject && projectMeta?.ready)}
          onPrint={() => window.print()}
          onGenerate={() => window.dispatchEvent(new Event('home-design-generate'))}
        />
        {view.name === 'dashboard' && (
          <Dashboard token={session.token} onOpenProject={(id) => setView({ name: 'project', id })} />
        )}
        {view.name === 'settings' && (
          <SettingsPage
            session={session}
            onProfileUpdated={(name) => setSession({ ...session, name })}
            onNotify={setToast}
          />
        )}
        {view.name === 'project' && (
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
    <div className={`toast ${toastTone(message)}`} role="status" aria-live="polite">
      <span>{message}</span>
      <button type="button" onClick={onDismiss} aria-label="Dismiss notification">Dismiss</button>
    </div>
  );
}
