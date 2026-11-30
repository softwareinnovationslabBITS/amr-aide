// Author: vishrut.bhushan
// Talk to Data API service for NL2SQL queries

import { API_ENDPOINTS } from '../config/api';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import type { TalkToDataRequest, TalkToDataResponse, VectorDocument } from '../types/talkToData';

export const talkToDataService = {
  async execute(payload: TalkToDataRequest): Promise<TalkToDataResponse> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.QUERY_EXECUTE, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Query failed' }));
      throw new Error(error.message || error.error || 'Query failed');
    }

    return response.json();
  },

  async ingestVector(collection: string, title: string, text: string): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`/api/query/admin/vector/ingest?collection=${encodeURIComponent(collection)}`, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify({ title, text }),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Ingestion failed' }));
      throw new Error(error.message || error.error || 'Ingestion failed');
    }
  },

  async listVectorDocuments(collection = 'medical_info', limit = 200): Promise<VectorDocument[]> {
    const token = getToken();
    const response = await apiFetch(`/api/query/admin/vector/documents?collection=${encodeURIComponent(collection)}&limit=${limit}`, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to fetch documents' }));
      throw new Error(error.message || error.error || 'Failed to fetch documents');
    }

    return response.json();
  },

  async deleteVectorDocument(id: string, collection = 'medical_info'): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`/api/query/admin/vector/documents/${encodeURIComponent(id)}?collection=${encodeURIComponent(collection)}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to delete document' }));
      throw new Error(error.message || error.error || 'Failed to delete document');
    }
  },

  async searchVector(query: string, topK = 5, collection = 'medical_info'): Promise<VectorDocument[]> {
    const token = getToken();
    const response = await apiFetch(`/api/query/admin/vector/search?collection=${encodeURIComponent(collection)}&topK=${topK}`, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify({ query }),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Vector search failed' }));
      throw new Error(error.message || error.error || 'Vector search failed');
    }

    return response.json();
  },

  async clearVector(collection?: string): Promise<{ status: string }> {
    const token = getToken();
    const url = collection
      ? `/api/query/admin/vector/clear?collection=${encodeURIComponent(collection)}`
      : '/api/query/admin/vector/clear';
    const response = await apiFetch(url, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Clear failed' }));
      throw new Error(error.message || error.error || 'Clear failed');
    }

    return response.json();
  },

  async listConversations(): Promise<import('../types/talkToData').ConversationSession[]> {
    const token = getToken();
    const response = await apiFetch('/api/query/conversations', {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      return [];
    }

    return response.json();
  },

  async getConversationTurns(id: string): Promise<import('../types/talkToData').StoredTurn[]> {
    const token = getToken();
    const response = await apiFetch(`/api/query/conversations/${encodeURIComponent(id)}`, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      throw new Error('Failed to load conversation history');
    }

    return response.json();
  },

  async deleteConversation(id: string): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`/api/query/conversations/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      throw new Error('Failed to delete conversation');
    }
  },

  async deleteAllConversations(): Promise<{ count: number }> {
    const token = getToken();
    const response = await apiFetch('/api/query/conversations', {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      throw new Error('Failed to clear conversation history');
    }

    return response.json();
  },

  async submitFeedback(payload: {
    turnId: string;
    helpful: boolean;
    question: string;
    sql: string;
    domain: string;
    summary?: string;
    previousQuestion?: string;
    previousSql?: string;
  }): Promise<{ status: string; exemplarIndexed: boolean }> {
    const token = getToken();
    const response = await apiFetch('/api/query/feedback', {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      throw new Error('Failed to record feedback');
    }

    return response.json();
  },
};
