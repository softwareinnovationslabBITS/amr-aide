/**
 * Dataset upload API with multipart upload and control actions.
 *
 * @author vishrut.bhushan
 * @author rashi.mishra
 */

import { API_ENDPOINTS } from '../config/api';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import type { DatasetUpload, UploadDatasetPayload } from '../types/admin';

const hasExtension = (name: string, extension: string) =>
  name.toLowerCase().trim().endsWith(extension);

const MAX_UPLOAD_BYTES = 2 * 1024 * 1024 * 1024;

const validateUploadExtension = (payload: UploadDatasetPayload) => {
  const filename = payload.filename || payload.file?.name || '';
  if (!filename) {
    throw new Error('Missing upload filename');
  }

  if (payload.file && payload.file.size > MAX_UPLOAD_BYTES) {
    throw new Error('File is too large. Maximum allowed size is 2 GB.');
  }

  if (
    payload.filetype === 'SURVEILLANCE' &&
    !(hasExtension(filename, '.csv') || hasExtension(filename, '.xlsx') || hasExtension(filename, '.xls'))
  ) {
    throw new Error('Surveillance uploads must be .csv or .xlsx/.xls files');
  }
  if (payload.filetype === 'CLINICAL' && !hasExtension(filename, '.zip')) {
    throw new Error('Clinical uploads must be .zip files');
  }
};

export const datasetUploadService = {
  /** Retrieves all dataset upload records. */
  async fetchDatasetUploads(): Promise<DatasetUpload[]> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.DATA_UPLOADS, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to fetch dataset uploads' }));
      throw new Error(error.message || 'Failed to fetch dataset uploads');
    }

    return response.json();
  },

  /** Uploads a dataset file with column mapping via multipart form. */
  async uploadDataset(payload: UploadDatasetPayload): Promise<DatasetUpload> {
    validateUploadExtension(payload);

    const token = getToken();
    const authHeaders = getAuthHeaders(token || '');
    const { 'Content-Type': _ct, ...headersWithoutContentType } = authHeaders;

    const formData = new FormData();
    formData.append('file', payload.file);
    formData.append('filename', payload.filename);
    formData.append('filetype', payload.filetype);
    formData.append('columnMapping', JSON.stringify(payload.columnMapping));
    if (payload.parserConfig) {
      formData.append('parserConfig', JSON.stringify(payload.parserConfig));
    }

    const response = await apiFetch(API_ENDPOINTS.DATA_UPLOADS, {
      method: 'POST',
      headers: headersWithoutContentType,
      body: formData,
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to upload dataset' }));
      throw new Error(error.message || 'Failed to upload dataset');
    }

    return response.json();
  },

  /** Inspects ZIP archive headers on the server. */
  async inspectZip(file: File): Promise<{
    detectedPreset: 'STANFORD' | 'MGB';
    files: Record<string, string[]>;
    suggestedMapping: Record<string, string>;
  }> {
    const token = getToken();
    const authHeaders = getAuthHeaders(token || '');
    const { 'Content-Type': _ct, ...headersWithoutContentType } = authHeaders;

    const formData = new FormData();
    formData.append('file', file);

    const response = await apiFetch(API_ENDPOINTS.DATA_UPLOAD_INSPECT_ZIP, {
      method: 'POST',
      headers: headersWithoutContentType,
      body: formData,
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Failed to inspect ZIP headers' }));
      throw new Error(error.message || 'Failed to inspect ZIP headers');
    }

    return response.json();
  },

  /** Sends upload control action: pause, resume, cancel, delete, activate, or deactivate. */
  async controlUpload(jobId: string, action: 'pause' | 'resume' | 'cancel' | 'delete' | 'activate' | 'deactivate'): Promise<DatasetUpload> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.DATA_UPLOAD_ACTION(jobId, action), {
      method: 'PUT',
      headers: getAuthHeaders(token || ''),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: `Failed to ${action} upload` }));
      throw new Error(error.message || `Failed to ${action} upload`);
    }

    return response.json();
  },
};

