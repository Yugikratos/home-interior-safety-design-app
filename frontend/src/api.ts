import type { DesignSuggestion, FurnitureItem, FurniturePayload, LayoutSuggestion, Preference, Project, ProjectDetail, Room, RoomLayoutScore, RoomPayload, SafetyRecommendation, UserSession } from './types';
import { ApiError, fetchJson, fetchWithAuth, setUnauthorizedHandler } from './utils/apiClient';

export { ApiError };

export const api = {
  setUnauthorizedHandler: (handler: ((message: string) => void) | null) => {
    setUnauthorizedHandler(handler);
  },
  register: (payload: { name: string; email: string; password: string }) =>
    fetchJson<UserSession>('/auth/register', { method: 'POST', body: JSON.stringify(payload) }),
  login: (payload: { email: string; password: string }) =>
    fetchJson<UserSession>('/auth/login', { method: 'POST', body: JSON.stringify(payload) }),
  changePassword: (payload: { currentPassword: string; newPassword: string }) =>
    fetchWithAuth<void>('/account/password', { method: 'PUT', body: JSON.stringify(payload) }),
  updateProfile: (payload: { name: string }) =>
    fetchWithAuth<{ userId: number; name: string; email: string }>('/account/profile', { method: 'PUT', body: JSON.stringify(payload) }),
  projects: (_token: string) => fetchWithAuth<Project[]>('/projects'),
  createProject: (token: string, payload: { name: string; description: string }) =>
    fetchWithAuth<Project>('/projects', { method: 'POST', body: JSON.stringify(payload) }),
  updateProject: (token: string, id: number, payload: { name: string; description: string }) =>
    fetchWithAuth<Project>(`/projects/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteProject: (_token: string, id: number) => fetchWithAuth<void>(`/projects/${id}`, { method: 'DELETE' }),
  projectDetail: (_token: string, id: number) => fetchWithAuth<ProjectDetail>(`/projects/${id}`),
  uploadBlueprint: (token: string, id: number, file: File) => {
    const form = new FormData();
    form.append('file', file);
    return fetchWithAuth(`/projects/${id}/blueprint`, { method: 'POST', body: form });
  },
  blueprintFile: (_token: string, id: number) => fetchWithAuth<Blob>(`/projects/${id}/blueprint/file`, {}, 'blob'),
  detectBlueprintRooms: (_token: string, id: number) =>
    fetchWithAuth<Room[]>(`/projects/${id}/blueprint/detect`, { method: 'POST' }),
  addRoom: (token: string, id: number, payload: RoomPayload) =>
    fetchWithAuth<Room>(`/projects/${id}/rooms`, { method: 'POST', body: JSON.stringify(payload) }),
  updateRoom: (token: string, projectId: number, roomId: number, payload: RoomPayload) =>
    fetchWithAuth<Room>(`/projects/${projectId}/rooms/${roomId}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteRoom: (token: string, projectId: number, roomId: number) =>
    fetchWithAuth<void>(`/projects/${projectId}/rooms/${roomId}`, { method: 'DELETE' }),
  addFurniture: (token: string, projectId: number, roomId: number, payload: FurniturePayload) =>
    fetchWithAuth<FurnitureItem>(`/projects/${projectId}/rooms/${roomId}/furniture`, { method: 'POST', body: JSON.stringify(payload) }),
  updateFurniture: (token: string, projectId: number, roomId: number, furnitureId: number, payload: FurniturePayload) =>
    fetchWithAuth<FurnitureItem>(`/projects/${projectId}/rooms/${roomId}/furniture/${furnitureId}`, { method: 'PUT', body: JSON.stringify(payload) }),
  deleteFurniture: (token: string, projectId: number, roomId: number, furnitureId: number) =>
    fetchWithAuth<void>(`/projects/${projectId}/rooms/${roomId}/furniture/${furnitureId}`, { method: 'DELETE' }),
  autoArrangeFurniture: (token: string, projectId: number, roomId: number) =>
    fetchWithAuth<FurnitureItem[]>(`/projects/${projectId}/rooms/${roomId}/furniture/auto-arrange`, { method: 'POST' }),
  optimizeRoomLayout: (_token: string, projectId: number, roomId: number) =>
    fetchWithAuth<FurnitureItem[]>(`/projects/${projectId}/rooms/${roomId}/layout-optimize`, { method: 'POST' }),
  roomLayoutScore: (token: string, projectId: number, roomId: number) =>
    fetchWithAuth<RoomLayoutScore>(`/projects/${projectId}/rooms/${roomId}/layout-score`),
  savePreference: (token: string, id: number, payload: { style: string; budget: string; colorPalette: string }) =>
    fetchWithAuth<Preference>(`/projects/${id}/preferences`, { method: 'POST', body: JSON.stringify(payload) }),
  suggestions: (_token: string, id: number) => fetchWithAuth<DesignSuggestion[]>(`/projects/${id}/suggestions`),
  layoutSuggestions: (_token: string, id: number) => fetchWithAuth<LayoutSuggestion[]>(`/projects/${id}/layout-suggestions`),
  safety: (_token: string, id: number) => fetchWithAuth<SafetyRecommendation[]>(`/projects/${id}/safety`)
};
