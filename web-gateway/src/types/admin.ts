/**
 * TypeScript interfaces for admin panel entities.
 *
 * @author vishrut.bhushan
 * @author rashi.mishra
 */

/**
 * Domain types for the admin management area.
 *
 * `AdminUser` is the full user record from the admin API.
 * Use `User` from `types/auth` for the current session user.
 */

/** Full user record returned by the admin user-management API. */
export interface AdminUser {
  id: number;
  username: string;
  email: string;
  firstName: string;
  lastName: string;
  role: 'ADMIN' | 'VIEWER';
  isActive: boolean;
  createdAt: string;
  lastLogin: string | null;
}

/** @deprecated Use AdminUser */
export type User = AdminUser;

export interface UserManagementState {
  users: AdminUser[];
  isLoading: boolean;
  error: string | null;
  selectedUser: AdminUser | null;
  actionLoading: boolean;
  actionError: string | null;
}

export type UploadType = 'SURVEILLANCE' | 'CLINICAL' | 'GENOMIC';
export type DatasetStatus = 'Queued' | 'Unzipping' | 'Running' | 'Refreshing' | 'Paused' | 'Processed' | 'PartiallyProcessed' | 'Failed' | 'Cancelled' | 'Deleted';
export type ModelStatus = 'active' | 'inactive' | 'unavailable';

/** One of the three analytical cache types. */
export type CacheType = UploadType;

export interface AnalyticsCacheOperationEvent {
  operationId: string;
  status: 'running' | 'success' | 'failed';
  message: string;
  reason: string;
  startedAt: string;
  finishedAt: string;
  deletedKeys: number;
  lastClearedAt?: string;
}



export interface CacheLastClearedResponse {
  service: string;
  lastClearedAt: string;
}

export interface CacheClearResponse {
  message: string;
  status: string;
  operationId?: string;
  lastClearedAt?: string;
}

export interface DatasetUpload {
  id: string;
  type: UploadType;
  status: DatasetStatus;
  isActive: boolean;
  fileName: string;
  fileType: string;
  uploadUser: string;
  uploadDate: string;
  uploadedDate?: string;
  processedRows?: number;
  mappedRows?: number;
  failedRows?: number;
  discardedRows?: number;
  rejectedRows?: number;
  publishedRows?: number;
  insertedRows?: number;
  duplicateRows?: number;
  deliveryFailedRows?: number;
  totalRows?: number;
  completion?: number;
  updatedUser?: string;
  updatedDate?: string;
  lastUpdatedDate?: string;
}

/** Real-time progress payload delivered via job SSE stream. */
export interface JobProgress {
  status: DatasetStatus;
  processedRows: number;
  mappedRows: number;
  failedRows: number;
  rejectedRows: number;
  discardedRows: number;
  totalRows: number;
  completion: number;
}

export interface DatasetUploadState {
  uploads: DatasetUpload[];
  isLoading: boolean;
  isUploading: boolean;
  error: string | null;
  pendingControls: Record<string, DatasetControlPayload['action']>;
}

export type AntibioticLayoutMode = 'PAIRWISE_ADJACENT' | 'GROUPED_BLOCKS';

export interface DatasetParserConfig {
  metadataEndColumnIndex: number;
  antibioticStartColumnIndex: number;
  interpretationStartColumnIndex: number;
  layoutMode: AntibioticLayoutMode;
  hasGeneticInformation: boolean;
  geneticStartColumnIndex?: number | null;
  fieldMappings: Record<string, string>;
}

export interface UploadDatasetPayload {
  file: File;
  filename: string;
  filetype: UploadType;
  columnMapping: Record<string, string>;
  parserConfig: DatasetParserConfig;
}

export interface DatasetControlPayload {
  jobId: string;
  action: 'pause' | 'resume' | 'cancel' | 'delete' | 'activate' | 'deactivate';
}

export interface DatasetControlFailurePayload {
  jobId: string;
  error: string;
}

export interface ModelRecord {
  id: string;
  modelName: string;
  modelType: UploadType;
  modelSize: number;
  status: ModelStatus;
}

export interface ModelRecordsState {
  records: ModelRecord[];
  isLoading: boolean;
  isToggling: boolean;
  error: string | null;
}

export interface ToggleModelPayload {
  modelId: string;
  activate: boolean;
}

