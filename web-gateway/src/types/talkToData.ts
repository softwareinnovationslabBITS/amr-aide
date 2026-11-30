// Author: vishrut.bhushan
// TypeScript interfaces for Talk to Data (NL2SQL)

/** Supported domains for Talk to Data. */
export type TalkToDataDomain = 'SURVEILLANCE' | 'CLINICAL';

export interface ToolChunkSnippet {
  title: string;
  section: string;
  score?: number;
  preview: string;
}

export interface ToolCallTrace {
  turn: number;
  toolName: string;
  keywords?: string[];
  chunksCount?: number;
  chunks?: ToolChunkSnippet[];
  table?: string;
  column?: string;
  details?: string;
}

export interface ContextInfo {
  defaultContext?: {
    domain?: string;
    tablesLoaded?: string[];
    groundedDbValues?: string;
  };
  toolCalls?: ToolCallTrace[];
  sqlAttempts?: number;
  guardrailPassed?: boolean;
}

/** Request payload for Talk to Data. */
export interface TalkToDataRequest {
  domain: TalkToDataDomain;
  question: string;
  previousQuestion?: string;
  previousSql?: string;
  maxRows?: number;
  conversationId?: string;
}

/** Response payload for Talk to Data. */
export interface TalkToDataResponse {
  domain: TalkToDataDomain;
  sql: string;
  columns: string[];
  rows: Array<Record<string, unknown>>;
  summary: string;
  warnings?: string[];
  elapsedMs: number;
  conversationId?: string;
  contextInfo?: ContextInfo;
}

/** Redux state for Talk to Data. */
export interface TalkToDataState {
  domain: TalkToDataDomain;
  isSubmitting: boolean;
  error: string | null;
  response: TalkToDataResponse | null;
}

/** Vector database document or chunk representation */
export interface VectorDocument {
  id: string;
  documentId?: string;
  title: string;
  text: string;
  chunkIndex?: number;
  totalChunks?: number;
  fullDocument?: string;
  createdAt?: string;
  score?: number;
  pointIds?: string[];
  question?: string;
  sql?: string;
  domain?: string;
  summary?: string;
  previousQuestion?: string;
  previousSql?: string;
  isExemplar?: boolean;
}

export interface ConversationSession {
  id: string;
  userId: number;
  title: string;
  domain: TalkToDataDomain;
  createdAt: string;
  updatedAt: string;
}

export interface StoredTurn {
  id: string;
  conversationId: string;
  turnIndex: number;
  question: string;
  generatedSql?: string;
  summary: string;
  resultColumns?: string;
  resultRows?: string;
  contextInfo?: string;
  elapsedMs: number;
  createdAt: string;
}
