import { FormEvent, useState } from 'react';
import { api } from '../api';
import type { UserSession } from '../types';

export function SettingsPage({ session, onProfileUpdated, onNotify }: {
  session: UserSession;
  onProfileUpdated: (name: string) => void;
  onNotify: (message: string) => void;
}) {
  const [name, setName] = useState(session.name);
  const [savingName, setSavingName] = useState(false);
  const [nameError, setNameError] = useState('');

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [savingPassword, setSavingPassword] = useState(false);
  const [passwordError, setPasswordError] = useState('');

  async function saveProfile(event: FormEvent) {
    event.preventDefault();
    setNameError('');
    const trimmed = name.trim();
    if (!trimmed) {
      setNameError('Name is required');
      return;
    }
    setSavingName(true);
    try {
      const profile = await api.updateProfile({ name: trimmed });
      onProfileUpdated(profile.name);
      onNotify('Profile updated');
    } catch (err) {
      setNameError(err instanceof Error ? err.message : 'Could not update profile');
    } finally {
      setSavingName(false);
    }
  }

  async function savePassword(event: FormEvent) {
    event.preventDefault();
    setPasswordError('');
    if (newPassword !== confirmPassword) {
      setPasswordError('New passwords do not match');
      return;
    }
    setSavingPassword(true);
    try {
      await api.changePassword({ currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      onNotify('Password updated');
    } catch (err) {
      setPasswordError(err instanceof Error ? err.message : 'Could not change password');
    } finally {
      setSavingPassword(false);
    }
  }

  return (
    <main className="page settings-page">
      <section className="page-header">
        <span className="eyebrow">Account</span>
        <h1>Settings</h1>
        <p>Manage your profile and keep your account secure.</p>
      </section>

      <div className="settings-grid">
        <section className="panel settings-identity">
          <div className="settings-avatar">{session.name.slice(0, 1).toUpperCase()}</div>
          <h2>{session.name}</h2>
          <p>{session.email}</p>
          <div className="settings-meta">
            <span><small>Account ID</small><strong>#{session.userId}</strong></span>
            <span><small>Plan</small><strong>Studio</strong></span>
          </div>
        </section>

        <div className="settings-forms">
          <form onSubmit={saveProfile} className="panel stack">
            <div>
              <h2>Profile</h2>
              <p>Your display name appears in the workspace and on printed summaries.</p>
            </div>
            <label>Display name<input value={name} onChange={(e) => setName(e.target.value)} maxLength={120} required /></label>
            <label>Email<input value={session.email} disabled title="Email cannot be changed" /></label>
            {nameError && <p className="error" role="alert">{nameError}</p>}
            <div className="settings-actions">
              <button className="primary" type="submit" disabled={savingName || name.trim() === session.name}>
                {savingName ? 'Saving...' : 'Save profile'}
              </button>
            </div>
          </form>

          <form onSubmit={savePassword} className="panel stack">
            <div>
              <h2>Change password</h2>
              <p>Use at least 6 characters. You will stay signed in on this device.</p>
            </div>
            <label>Current password<input type="password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} autoComplete="current-password" required /></label>
            <div className="split">
              <label>New password<input type="password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} autoComplete="new-password" minLength={6} required /></label>
              <label>Confirm new password<input type="password" value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} autoComplete="new-password" minLength={6} required /></label>
            </div>
            {passwordError && <p className="error" role="alert">{passwordError}</p>}
            <div className="settings-actions">
              <button className="primary" type="submit" disabled={savingPassword}>
                {savingPassword ? 'Updating...' : 'Update password'}
              </button>
            </div>
          </form>
        </div>
      </div>
    </main>
  );
}
