// Author: vishrut.bhushan
// AI prediction API for schema retrieval and inference requests

/**
 * API service for prediction endpoints.
 *
 * @author vishrut.bhushan
 * @version 1.0
 */
import { API_ENDPOINTS } from '../config/api';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import type { PredictionSchema, PredictionResponse, PredictionRequestPayload } from '../types/prediction';

export const predictionService = {
  /**
   * Fetch the input/output schema for a prediction type (SURVEILLANCE, CLINICAL, GENOMIC).
   */
  async fetchSchema(predictionType: string): Promise<PredictionSchema> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INFERENCE_SCHEMA(predictionType), {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to fetch schema' }));
      throw new Error(error.message || error.error || 'Failed to fetch schema');
    }

    return response.json();
  },

  /**
   * Run prediction against all active models for the given type.
   */
  async predict(payload: PredictionRequestPayload): Promise<PredictionResponse> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INFERENCE_PREDICT(payload.predictionType), {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(payload.input),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Prediction failed' }));
      throw new Error(error.message || error.error || 'Prediction failed');
    }

    return response.json();
  },
};
