// Author: vishrut.bhushan
// Admin API service for clearing Redis caches per domain

import { API_ENDPOINTS } from '../config/api';
import type { AnalyticsCacheOperationEvent, CacheClearResponse, CacheLastClearedResponse } from '../types/admin';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { AuthenticatedSseConnection } from '../utils/authenticatedSseConnection';
import { getToken } from '../utils/storage';

/**
 * Cache API helpers for Surveillance, Clinical, and Genomic admin maintenance actions.
 */

export const cacheService = {
  /**
   * Clear Surveillance cache
   * Requires ADMIN role
   */
  async clearSurveillanceCache(): Promise<CacheClearResponse> {
    const token = getToken();
    const headers = getAuthHeaders(token || '');

    const response = await apiFetch(`${API_ENDPOINTS.SURVEILLANCE}/cache/clear`, {
      method: 'POST',
      headers,
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to clear Surveillance cache' }));
      throw new Error(error.message || 'Failed to clear Surveillance cache');
    }

    return response.json();
  },

  async getSurveillanceLastClearedAt(): Promise<CacheLastClearedResponse> {
    const response = await apiFetch(API_ENDPOINTS.SURVEILLANCE_CACHE_LAST_CLEARED, {
      headers: getAuthHeaders(getToken() || ''),
    });

    if (!response.ok) {
      throw new Error('Failed to load Surveillance cache timestamp');
    }

    return response.json();
  },

  /**
   * Stream async Surveillance cache operation updates.
   * Requires ADMIN role
   */
  streamSurveillanceCacheOperation(
    operationId: string,
    onUpdate: (operation: AnalyticsCacheOperationEvent) => boolean | void,
    onError?: (error: Error) => void
  ): () => void {
    const connection = new AuthenticatedSseConnection<AnalyticsCacheOperationEvent>({
      url: API_ENDPOINTS.SURVEILLANCE_CACHE_OPERATION_STREAM(operationId),
      parser: (raw) => {
        try {
          return JSON.parse(raw) as AnalyticsCacheOperationEvent;
        } catch {
          return null;
        }
      },
      onMessage: onUpdate,
      onError,
      reconnectDelayMs: 5000,
      maxReconnectAttempts: 5,
    });

    connection.connect();
    return () => connection.disconnect();
  },

  /**
   * Clear Clinical cache
   * Requires ADMIN role
   */
  async clearClinicalCache(): Promise<CacheClearResponse> {
    const token = getToken();
    const headers = getAuthHeaders(token || '');

    const response = await apiFetch(`${API_ENDPOINTS.CLINICAL}/cache/clear`, {
      method: 'POST',
      headers,
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to clear Clinical cache' }));
      throw new Error(error.message || 'Failed to clear Clinical cache');
    }

    return response.json();
  },

  async getClinicalLastClearedAt(): Promise<CacheLastClearedResponse> {
    const response = await apiFetch(API_ENDPOINTS.CLINICAL_CACHE_LAST_CLEARED, {
      headers: getAuthHeaders(getToken() || ''),
    });

    if (!response.ok) {
      throw new Error('Failed to load Clinical cache timestamp');
    }

    return response.json();
  },

  /**
   * Stream async Clinical cache operation updates.
   * Requires ADMIN role
   */
  streamClinicalCacheOperation(
    operationId: string,
    onUpdate: (operation: AnalyticsCacheOperationEvent) => boolean | void,
    onError?: (error: Error) => void
  ): () => void {
    const connection = new AuthenticatedSseConnection<AnalyticsCacheOperationEvent>({
      url: API_ENDPOINTS.CLINICAL_CACHE_OPERATION_STREAM(operationId),
      parser: (raw) => {
        try {
          return JSON.parse(raw) as AnalyticsCacheOperationEvent;
        } catch {
          return null;
        }
      },
      onMessage: onUpdate,
      onError,
      reconnectDelayMs: 5000,
      maxReconnectAttempts: 5,
    });

    connection.connect();
    return () => connection.disconnect();
  },

  /**
   * Clear Genomic cache
   * Requires ADMIN role
   */
  async clearGenomicCache(): Promise<{ message: string; status: string }> {
    const token = getToken();
    const headers = getAuthHeaders(token || '');

    const response = await apiFetch(`${API_ENDPOINTS.GENOMIC}/cache/clear`, {
      method: 'POST',
      headers,
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to clear Genomic cache' }));
      throw new Error(error.message || 'Failed to clear Genomic cache');
    }

    return response.json();
  },
};
