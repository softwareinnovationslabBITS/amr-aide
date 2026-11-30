// Author: vishrut.bhushan
// Shared SSE client for live dataset upload progress.

import { API_ENDPOINTS } from '../config/api';
import type { JobProgress } from '../types/admin';
import { AuthenticatedSseConnection } from '../utils/authenticatedSseConnection';

type ProgressCallback = (progress: JobProgress) => void;

type ProgressFrame = JobProgress & { jobId?: string };

const isTerminalStatus = (status?: string) => {
  return status === 'Processed'
    || status === 'Failed'
    || status === 'Cancelled'
    || status === 'Deleted';
};

const isSessionError = (message?: string) => {
  if (!message) {
    return false;
  }
  const normalized = message.toLowerCase();
  return normalized.includes('session expired')
    || normalized.includes('http 401')
    || normalized.includes('http 440');
};

class JobProgressSseClient {
  private subscriptions = new Map<string, Set<ProgressCallback>>();
  private connections = new Map<string, AuthenticatedSseConnection<ProgressFrame>>();

  subscribe(jobId: string, callback: ProgressCallback): () => void {
    const subscribers = this.subscriptions.get(jobId) ?? new Set<ProgressCallback>();
    subscribers.add(callback);
    this.subscriptions.set(jobId, subscribers);

    this.ensureConnected(jobId);

    return () => {
      const current = this.subscriptions.get(jobId);
      if (!current) {
        return;
      }

      current.delete(callback);
      if (current.size === 0) {
        this.subscriptions.delete(jobId);
        this.close(jobId);
      }
    };
  }

  private ensureConnected(jobId: string) {
    if (this.connections.has(jobId)) {
      return;
    }

    const connection = new AuthenticatedSseConnection<ProgressFrame>({
      url: API_ENDPOINTS.JOB_PROGRESS_STREAM(jobId),
      parser: (raw) => {
        try {
          return JSON.parse(raw) as ProgressFrame;
        } catch {
          console.warn('Malformed job progress SSE frame', { jobId, raw });
          return null;
        }
      },
      onMessage: (frame) => {
        if (!frame) {
          return true;
        }
        if (!frame.jobId) {
          return true;
        }

        const listeners = this.subscriptions.get(frame.jobId);
        if (!listeners || listeners.size === 0) {
          if (isTerminalStatus(frame.status)) {
            this.connections.delete(frame.jobId);
          }
          return false;
        }

        const payload: JobProgress = {
          status: frame.status,
          processedRows: Number.isFinite(Number(frame.processedRows)) ? Number(frame.processedRows) : 0,
          mappedRows: Number.isFinite(Number(frame.mappedRows)) ? Number(frame.mappedRows) : 0,
          failedRows: Number.isFinite(Number(frame.failedRows)) ? Number(frame.failedRows) : 0,
          rejectedRows: Number.isFinite(Number(frame.rejectedRows)) ? Number(frame.rejectedRows) : 0,
          discardedRows: Number.isFinite(Number(frame.discardedRows)) ? Number(frame.discardedRows) : 0,
          totalRows: Number.isFinite(Number(frame.totalRows)) ? Number(frame.totalRows) : 0,
          completion: Number.isFinite(Number(frame.completion)) ? Number(frame.completion) : 0,
        };

        for (const listener of listeners) {
          listener(payload);
        }

        if (isTerminalStatus(frame.status)) {
          this.connections.delete(frame.jobId);
          return false;
        }

        return true;
      },
      onError: (error) => {
        this.connections.delete(jobId);
        if (isSessionError(error.message)) {
          return;
        }
        if (this.subscriptions.has(jobId)) {
          this.ensureConnected(jobId);
        }
      },
      reconnectDelayMs: 5000,
      maxReconnectAttempts: 5,
    });

    this.connections.set(jobId, connection);
    connection.connect();
  }

  private close(jobId: string) {
    const connection = this.connections.get(jobId);
    if (!connection) {
      return;
    }

    connection.disconnect();
    this.connections.delete(jobId);
  }
}

export const jobProgressSse = new JobProgressSseClient();
