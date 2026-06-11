export function TopHeader({ breadcrumb, title, status, roomsCount, inProject, canGenerate, onPrint, onGenerate }: {
  breadcrumb: string;
  title: string;
  status: 'Active' | 'Draft';
  roomsCount: number;
  inProject: boolean;
  canGenerate: boolean;
  onPrint: () => void;
  onGenerate: () => void;
}) {
  return (
    <header className="topbar">
      <div className="topbar-main">
        <span className="breadcrumb">{breadcrumb}</span>
        <div className="topbar-title-row">
          <strong>{title}</strong>
          {inProject && (
            <>
              <span className={status === 'Active' ? 'status-badge active' : 'status-badge'}>{status}</span>
              <span className="stat-pill">{roomsCount} {roomsCount === 1 ? 'room' : 'rooms'}</span>
            </>
          )}
        </div>
      </div>
      {inProject && (
        <div className="topbar-actions">
          <button type="button" onClick={onPrint}>Print Summary</button>
          <button
            type="button"
            className="primary"
            disabled={!canGenerate}
            title={canGenerate ? undefined : 'Add rooms and save preferences first'}
            onClick={onGenerate}
          >
            Generate Design
          </button>
        </div>
      )}
    </header>
  );
}
