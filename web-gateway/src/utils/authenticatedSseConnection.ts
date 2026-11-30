// Author: vishrut.bhushan
// Authenticated SSE connection with reconnect and JSON payload parsing

import { apiFetch, getAuthHeaders } from './apiClient';
import { getToken } from './storage';

type SseMessageHandler<T> = (payload: T) => boolean | void;

type SseParser<T> = (raw: string) => T | null;

interface AuthenticatedSseConnectionOptions<T> {
  url: string;
  parser: SseParser<T>;
  onMessage: SseMessageHandler<T>;
  onError?: (error: Error) => void;
  maxReconnectAttempts?: number;
  reconnectDelayMs?: number;
}

export class AuthenticatedSseConnection<T> {
  private abortController: AbortController | null = null;
  private reconnectTimer: number | null = null;
  private reconnectAttempts = 0;
  private isConnecting = false;
  private intentionalClose = false;
  private connectionGeneration = 0;

  constructor(private readonly options: AuthenticatedSseConnectionOptions<T>) {}

  connect() {
    if (this.abortController) {
      this.disconnect();
    }

    this.intentionalClose = false;
    const generation = ++this.connectionGeneration;
    this.abortController = new AbortController();
    this.openStream(generation).catch((error: unknown) => {
      if (error instanceof Error && error.name === 'AbortError') {
        return;
      }
      this.handleFailure(generation, error);
    });
  }

  disconnect() {
    this.intentionalClose = true;
    this.connectionGeneration += 1;

    if (this.reconnectTimer != null) {
      window.clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }

    if (this.abortController) {
      this.abortController.abort();
      this.abortController = null;
    }

    this.isConnecting = false;
    this.reconnectAttempts = 0;
  }

  private async openStream(generation: number) {
    if (!this.abortController || this.isConnecting) {
      return;
    }

    this.isConnecting = true;
    const token = getToken() || '';
    const response = await apiFetch(this.options.url, {
      method: 'GET',
      headers: {
        ...getAuthHeaders(token),
        Accept: 'text/event-stream',
      },
      signal: this.abortController.signal,
    });

    if (!response.ok) {
      throw new Error(`HTTP ${response.status}: ${response.statusText}`);
    }

    if (!response.body) {
      throw new Error('Response body is null');
    }

    this.isConnecting = false;
    this.reconnectAttempts = 0;
    await this.consumeStream(response.body);

    if (!this.intentionalClose && this.abortController && !this.abortController.signal.aborted) {
      this.scheduleReconnect(generation);
    }
  }

  private async consumeStream(body: ReadableStream<Uint8Array>) {
    const reader = body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';

    try {
      while (true) {
        const { done, value } = await reader.read();

        if (done) {
          break;
        }

        buffer += decoder.decode(value, { stream: true });
        let separatorIndex = buffer.indexOf('\n\n');

        while (separatorIndex >= 0) {
          const eventBlock = buffer.slice(0, separatorIndex);
          buffer = buffer.slice(separatorIndex + 2);
          this.handleEventBlock(eventBlock);
          separatorIndex = buffer.indexOf('\n\n');
        }
      }
    } finally {
      reader.releaseLock();
      this.isConnecting = false;
    }
  }

  private handleEventBlock(block: string) {
    const dataLines = block
      .split(/\r?\n/)
      .filter((line) => line.startsWith('data:'))
      .map((line) => line.slice(5).replace(/^\s/, ''));

    if (dataLines.length === 0) {
      return;
    }

    const payload = this.options.parser(dataLines.join('\n'));
    if (!payload) {
      return;
    }

    const keepOpen = this.options.onMessage(payload);
    if (keepOpen === false) {
      this.disconnect();
    }
  }

  private handleFailure(generation: number, error: unknown) {
    this.isConnecting = false;

    if (this.intentionalClose) {
      return;
    }

    if (this.reconnectAttempts < (this.options.maxReconnectAttempts ?? 5)) {
      this.reconnectAttempts += 1;
      this.scheduleReconnect(generation);
      return;
    }

    this.intentionalClose = true;
    if (this.abortController) {
      this.abortController.abort();
      this.abortController = null;
    }

    const normalizedError = error instanceof Error ? error : new Error('SSE connection failed');
    this.options.onError?.(normalizedError);
  }

  private scheduleReconnect(generation: number) {
    if (this.intentionalClose) {
      return;
    }

    if (this.reconnectTimer != null) {
      window.clearTimeout(this.reconnectTimer);
    }

    const reconnectDelayMs = this.options.reconnectDelayMs ?? 5000;
    this.reconnectTimer = window.setTimeout(() => {
      this.reconnectTimer = null;
      if (generation !== this.connectionGeneration || this.intentionalClose) {
        return;
      }
      this.abortController = new AbortController();
      this.openStream(generation).catch((error: unknown) => {
        if (error instanceof Error && error.name === 'AbortError') {
          return;
        }
        this.handleFailure(generation, error);
      });
    }, reconnectDelayMs);
  }
}
