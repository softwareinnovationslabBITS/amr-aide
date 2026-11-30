// Author: vishrut.bhushan
// Centralized API endpoint constants for all backend services

export const API_ENDPOINTS = {
  LOGIN: '/auth/login',
  SIGNUP: '/auth/signup',
  VALIDATE_TOKEN: '/auth/validate',
  EXTEND_TOKEN: '/auth/extend-token',
  USERS: '/auth/users',

  SURVEILLANCE: '/api/surveillance',
  CLINICAL: '/api/clinical',
  SURVEILLANCE_DATA: '/api/surveillance/data',
  CLINICAL_DATA: '/api/clinical/data',
  GENOMIC: '/api/genomic',
  ADMIN: '/api/admin',

  DATA_UPLOADS: '/api/job/uploads',
  DATA_UPLOAD_INSPECT_ZIP: '/api/job/uploads/inspect-zip',
  DATA_UPLOAD_ACTION: (jobId: string, action: 'pause' | 'resume' | 'cancel' | 'delete' | 'activate' | 'deactivate') =>
    `/api/job/uploads/${jobId}/${action}`,
  JOB_PROGRESS_STREAM: (jobId: string) => `/api/job/uploads/${jobId}/progress/stream`,

  INGESTION_SAMPLE: '/api/ingestion/sample',
  INGESTION_STAGE: '/api/ingestion/stage',
  INGESTION_INSPECT_PROFILE: '/api/ingestion/inspect-profile',
  INGESTION_REFINE: '/api/ingestion/refine',
  INGESTION_START: '/api/ingestion/jobs/start',
  INGESTION_TAXONOMIES_DRUGS: '/api/ingestion/taxonomies/drugs',
  INGESTION_TAXONOMIES_PATHOGENS: '/api/ingestion/taxonomies/pathogens',
  INGESTION_TAXONOMIES_GENES: '/api/ingestion/taxonomies/genes',
  INGESTION_TEMPLATES: '/api/ingestion/templates',

  SURVEILLANCE_CACHE_OPERATION_STREAM: (operationId: string) => `/api/surveillance/cache/operations/${operationId}/stream`,
  CLINICAL_CACHE_OPERATION_STREAM: (operationId: string) => `/api/clinical/cache/operations/${operationId}/stream`,
  SURVEILLANCE_CACHE_LAST_CLEARED: '/api/surveillance/cache/last-cleared',
  CLINICAL_CACHE_LAST_CLEARED: '/api/clinical/cache/last-cleared',

  INFERENCE_MODELS: '/api/inference/models',
  INFERENCE_MODEL_ACTION: (modelId: string, action: 'activate' | 'deactivate') =>
    `/api/inference/models/${modelId}/${action}`,
  INFERENCE_SCHEMA: (type: string) => `/api/inference/schema/${type}`,
  INFERENCE_PREDICT: (type: string) => `/api/inference/predict/${type}`,

  QUERY_EXECUTE: '/api/query/execute',

  WHOAMI: '/auth/whoami',
  ADMIN_CHECK: '/auth/admin-check',
  VERIFY_OTP: '/auth/verify-otp',
  SIGNUP_VERIFY_OTP: '/auth/signup/verify-otp',
  FORGOT_PASSWORD: '/auth/forgot-password',
  RESET_PASSWORD: '/auth/reset-password',
  NOTIFICATIONS_BROADCAST: '/api/notifications/broadcast',
};
