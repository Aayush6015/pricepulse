import type {
    PriceAlert,
    PriceSnapshotPoint,
    ProblemDetailError,
    UserSession,
    WatchlistContainer,
    WatchlistItem,
  } from '../types/pricepulse';
  
  const API_BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';
  
  export class ApiError extends Error {
    readonly status: number;
    readonly title: string;
  
    constructor(status: number, title: string, detail: string) {
      super(detail);
      this.status = status;
      this.title = title;
    }
  }
  
  async function request<T>(path: string, init?: RequestInit): Promise<T> {
    const response = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers: {
        'Content-Type': 'application/json',
        ...(init?.headers ?? {}),
      },
    });
  
    if (!response.ok) {
      let title = `HTTP ${response.status}`;
      let detail = response.statusText || 'Request failed';
      try {
        const problem = (await response.json()) as ProblemDetailError;
        if (problem.title) title = problem.title;
        if (problem.detail) detail = problem.detail;
      } catch {
        // Response body was not JSON
      }
      throw new ApiError(response.status, title, detail);
    }
  
    if (response.status === 204) {
      return undefined as T;
    }
  
    return (await response.json()) as T;
  }
  
  export const pricePulseApi = {
    createOrGetSession(email: string): Promise<UserSession> {
      return request<UserSession>('/users/session', {
        method: 'POST',
        body: JSON.stringify({ email }),
      });
    },
  
    getContainers(userId: number): Promise<WatchlistContainer[]> {
      return request<WatchlistContainer[]>(`/users/${userId}/containers`);
    },
  
    createContainer(userId: number, name: string): Promise<WatchlistContainer> {
      return request<WatchlistContainer>(`/users/${userId}/containers`, {
        method: 'POST',
        body: JSON.stringify({ name }),
      });
    },
    deleteContainer(userId: number, containerId: number): Promise<void> {
        return request<void>(`/users/${userId}/containers/${containerId}`, {
          method: 'DELETE',
        });
      },
  
    getContainerItems(userId: number, containerId: number): Promise<WatchlistItem[]> {
      return request<WatchlistItem[]>(`/users/${userId}/containers/${containerId}/items`);
    },
  
    trackProduct(
        userId: number,
        containerId: number | undefined,
        url: string,
        targetPrice: number
      ): Promise<WatchlistItem> {
        const endpoint = containerId !== undefined
          ? `/users/${userId}/containers/${containerId}/items`
          : `/users/${userId}/containers/default/items`;
        return request<WatchlistItem>(endpoint, {
          method: 'POST',
          body: JSON.stringify({ url, targetPrice }),
        });
      },
      
    updateWatchlistItem(
      userId: number,
      containerId: number,
      itemId: number,
      payload: { targetPrice?: number; alertEnabled?: boolean }
    ): Promise<WatchlistItem> {
      return request<WatchlistItem>(
        `/users/${userId}/containers/${containerId}/items/${itemId}`,
        {
          method: 'PATCH',
          body: JSON.stringify(payload),
        }
      );
    },
  
    deleteWatchlistItem(userId: number, containerId: number, itemId: number): Promise<void> {
      return request<void>(`/users/${userId}/containers/${containerId}/items/${itemId}`, {
        method: 'DELETE',
      });
    },
  
    getProductHistory(canonicalProductId: number): Promise<PriceSnapshotPoint[]> {
      return request<PriceSnapshotPoint[]>(`/products/${canonicalProductId}/history`);
    },
  
    getAlerts(userId: number): Promise<PriceAlert[]> {
      return request<PriceAlert[]>(`/users/${userId}/alerts`);
    },
  
    markAlertRead(userId: number, alertId: number): Promise<void> {
        return request<void>(`/users/${userId}/alerts/${alertId}/read`, {
          method: 'PATCH',
        });
      },
  };