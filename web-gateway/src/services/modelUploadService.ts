// Author: vishrut.bhushan
// Model management API for code-first registry

import { API_ENDPOINTS } from '../config/api';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import type { ModelRecord } from '../types/admin';

export const modelUploadService = {
  /** Retrieves all model records from the inference service. */
  async fetchModelJobs(): Promise<ModelRecord[]> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INFERENCE_MODELS, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to fetch models' }));
      throw new Error(error.error || error.message || 'Failed to fetch models');
    }

    return response.json();
  },

  /** Activates or deactivates a model by ID. */
  async toggleModelActivation(modelId: string, activate: boolean): Promise<ModelRecord> {
    const token = getToken();
    const action = activate ? 'activate' : 'deactivate';
    const response = await apiFetch(API_ENDPOINTS.INFERENCE_MODEL_ACTION(modelId, action), {
      method: 'PUT',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to update model status' }));
      throw new Error(error.error || error.message || 'Failed to update model status');
    }

    return response.json();
  },
};

