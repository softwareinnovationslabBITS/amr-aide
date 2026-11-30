import type { CanonicalPreviewRow } from './ingestionPreviewTypes';
import { API_ENDPOINTS } from '../config/api';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';

export interface ColumnProfileDto {
  name: string;
  inferredType: string;
  totalRows: number;
  nullCount: number;
  nullPercentage: number;
  min?: string;
  max?: string;
  distinctCount: number;
  sampleDistinctValues: string[];
}

export interface FileProfileDto {
  fileName: string;
  fileSizeBytes: number;
  totalRows: number;
  columnCount: number;
  previewRowsCount?: number;
  sampled?: boolean;
  columns: ColumnProfileDto[];
  sampleRows: Array<Record<string, any>>;
  fileList?: string[];
  multiFileZip: boolean;
}

export interface StageFileResponse {
  stagedFileId: string;
  stagedFilePath: string;
  fileName: string;
  fileSizeBytes: number;
  message: string;
}

export interface AgentContextInfoDto {
  domain: string;
  detectedColumnsCount: number;
  detectedColumns?: string[];
  referenceTemplateName?: string;
  referenceTemplateId?: string;
  selfRepairAttempts?: number;
  sandboxValidationPassed?: boolean;
  taxonomyGrounding?: string[];
  targetCanonicalTables?: string[];
  generationMode?: string;
}

export interface MappingStepDto {
  operation: string;
  source?: string;
  target?: string;
  options?: Record<string, unknown>;
}

export interface MappingJoinDto {
  relation: string;
  sourceFile?: string;
  parentRelation?: string;
  drivingKeys: string[];
  relatedKeys: string[];
  cardinality?: 'ONE' | 'MANY';
  temporal?: {
    drivingTimeField?: string;
    relatedTimeField?: string;
    windowSeconds?: number;
    direction?: 'BEFORE' | 'AFTER' | 'NEAREST';
    tiePolicy?: 'ERROR' | 'EARLIEST' | 'LATEST';
  };
}

export interface MappingPlanDto {
  version: number;
  sourceFingerprint?: string;
  drivingFile?: string;
  fieldSources?: Record<string, { relation: string; column: string }>;
  parserSettings?: Record<string, unknown>;
  steps: MappingStepDto[];
  joins?: MappingJoinDto[];
  transformerScript?: string;
  validation?: { passed: boolean; summary?: string; missingFields?: string[]; unmatchedJoins?: number; rejectedRecords?: number };
  usageCount?: number;
}

export interface IngestionSampleResponse {
  stagedFilePath: string;
  stagedFileId?: string;
  fileName: string;
  domain: string;
  fingerprint: string;
  mappingApprovalId?: string;
  matchedTemplateId?: string;
  matchedTemplateName?: string;
  isAutoMatched: boolean;
  transformerScript?: string;
  mappingPlan?: MappingPlanDto;
  sampleRowsCount: number;
  previewRows: CanonicalPreviewRow[];
  explanation?: string;
  fileProfile?: FileProfileDto;
  contextInfo?: AgentContextInfoDto;
  needsUserGuidance?: boolean;
  previewFeedback?: string;
  diagnosticAlert?: string;
  candidateSuggestions?: Record<string, string>;
  validationErrors?: string[];
}


export interface RefineMappingPayload {
  domain: string;
  currentScript: string;
  userInstruction: string;
  stagedFilePath: string;
  mappingPlan?: MappingPlanDto;
  headers?: string[];
  sampleRows: Array<Record<string, any>>;
}

export interface SubmitIngestionPayload {
  stagedFilePath: string;
  mappingApprovalId: string;
  fileName: string;
  domain: string;
  templateId?: string;
  templateName?: string;
  transformerScript?: string;
  mappingPlan?: MappingPlanDto;
  saveAsTemplate?: boolean;
  totalRows?: number;
}

export interface TaxonomyDrug {
  id?: number;
  aliasName: string;
  canonicalName: string;
  drugClass: string;
  awareCategory: string; // Access, Watch, Reserve
}

export interface TaxonomyPathogen {
  id?: number;
  aliasSpecies: string;
  canonicalSpecies: string;
  genus: string;
  family: string;
}

export interface TaxonomyGene {
  id?: number;
  aliasName: string;
  canonicalName: string;
  geneFamily?: string;
  updatedAt?: string;
}

export interface IngestionTemplateDto {
  templateId: string;
  domain: string;
  displayName: string;
  description?: string;
  fingerprint: string;
  transformerCode?: string;
  mappingPlan?: MappingPlanDto;
  isApproved: boolean;
  updatedAt?: string;
  usageCount?: number;
}

export const ingestionService = {
  stageFile(
    file: File,
    onProgress?: (loadedBytes: number, totalBytes: number) => void,
    signal?: AbortSignal
  ): Promise<StageFileResponse> {
    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest();
      const token = getToken();

      xhr.open('POST', API_ENDPOINTS.INGESTION_STAGE);
      if (token) {
        xhr.setRequestHeader('Authorization', `Bearer ${token}`);
      }

      xhr.upload.onprogress = (event) => {
        const total = (event.lengthComputable && event.total > 0) ? event.total : file.size;
        if (onProgress) {
          onProgress(event.loaded, total);
        }
      };

      xhr.onload = () => {
        if (xhr.status >= 200 && xhr.status < 300) {
          try {
            const data = JSON.parse(xhr.responseText);
            resolve(data);
          } catch {
            reject(new Error('Invalid response from server'));
          }
        } else {
          try {
            const err = JSON.parse(xhr.responseText);
            reject(new Error(err.message || `Upload failed with status ${xhr.status}`));
          } catch {
            reject(new Error(`Upload failed with status ${xhr.status}`));
          }
        }
      };

      xhr.onerror = () => reject(new Error('Network error during file upload'));
      xhr.ontimeout = () => reject(new Error('Upload timed out'));
      xhr.onabort = () => reject(new DOMException('Upload cancelled', 'AbortError'));
      if (signal) {
        if (signal.aborted) {
          xhr.abort();
          return;
        }
        signal.addEventListener('abort', () => xhr.abort(), { once: true });
      }

      const formData = new FormData();
      formData.append('file', file);
      xhr.send(formData);
    });
  },

  async discardStagedFile(stagedFileId: string): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.INGESTION_STAGE}/${encodeURIComponent(stagedFileId)}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok && response.status !== 404) {
      const err = await response.json().catch(() => ({ message: 'Could not discard staged upload' }));
      throw new Error(err.message || 'Could not discard staged upload');
    }
  },

  async inspectProfile(
    stagedFilePath: string,
    domain: string,
    templateId?: string
  ): Promise<IngestionSampleResponse> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_INSPECT_PROFILE, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify({
        stagedFilePath,
        domain,
        templateId: templateId && templateId !== 'AUTO' ? templateId : 'AI_ONLY',
      }),
    });

    if (!response.ok) {
      const err = await response.json().catch(() => ({ message: 'Dataset profiling failed' }));
      throw new Error(err.message || 'Dataset profiling failed');
    }

    return response.json();
  },

  async sampleDataset(file: File, domain: string, templateId?: string): Promise<IngestionSampleResponse> {
    const token = getToken();
    const authHeaders = getAuthHeaders(token || '');
    const { 'Content-Type': _ct, ...headersWithoutContentType } = authHeaders;

    const formData = new FormData();
    formData.append('file', file);
    formData.append('domain', domain);
    if (templateId) {
      formData.append('templateId', templateId);
    }

    const url = API_ENDPOINTS.INGESTION_SAMPLE;

    const response = await apiFetch(url, {
      method: 'POST',
      headers: headersWithoutContentType,
      body: formData,
    });

    if (!response.ok) {
      const err = await response.json().catch(() => ({ message: 'Dataset sampling failed' }));
      throw new Error(err.message || 'Dataset sampling failed');
    }

    return response.json();
  },

  async refineMapping(payload: RefineMappingPayload): Promise<IngestionSampleResponse> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_REFINE, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const err = await response.json().catch(() => ({ message: 'Mapping refinement failed' }));
      throw new Error(err.message || 'Mapping refinement failed');
    }

    return response.json();
  },

  async submitIngestion(payload: SubmitIngestionPayload): Promise<{ jobId: string; status: string; message: string }> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_START, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const err = await response.json().catch(() => ({ message: 'Failed to start ingestion job' }));
      throw new Error(err.message || 'Failed to start ingestion job');
    }

    return response.json();
  },

  // Taxonomies: Drugs
  async fetchDrugs(): Promise<TaxonomyDrug[]> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_TAXONOMIES_DRUGS, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to fetch drug taxonomies');
    return response.json();
  },

  async saveDrug(drug: TaxonomyDrug): Promise<TaxonomyDrug> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_TAXONOMIES_DRUGS, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(drug),
    });
    if (!response.ok) throw new Error('Failed to save drug taxonomy');
    return response.json();
  },

  async deleteDrug(id: number): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.INGESTION_TAXONOMIES_DRUGS}/${id}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to delete drug taxonomy');
  },

  // Taxonomies: Pathogens
  async fetchPathogens(): Promise<TaxonomyPathogen[]> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_TAXONOMIES_PATHOGENS, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to fetch pathogen taxonomies');
    return response.json();
  },

  async savePathogen(bug: TaxonomyPathogen): Promise<TaxonomyPathogen> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_TAXONOMIES_PATHOGENS, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(bug),
    });
    if (!response.ok) throw new Error('Failed to save pathogen taxonomy');
    return response.json();
  },

  async deletePathogen(id: number): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.INGESTION_TAXONOMIES_PATHOGENS}/${id}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to delete pathogen taxonomy');
  },

  // Taxonomies: Genes
  async fetchGenes(): Promise<TaxonomyGene[]> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_TAXONOMIES_GENES, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to fetch gene taxonomies');
    return response.json();
  },

  async saveGene(gene: TaxonomyGene): Promise<TaxonomyGene> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_TAXONOMIES_GENES, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(gene),
    });
    if (!response.ok) throw new Error('Failed to save gene taxonomy');
    return response.json();
  },

  async deleteGene(id: number): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.INGESTION_TAXONOMIES_GENES}/${id}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to delete gene taxonomy');
  },

  // Templates
  async fetchTemplates(domain?: string): Promise<IngestionTemplateDto[]> {
    const token = getToken();
    const url = domain ? `${API_ENDPOINTS.INGESTION_TEMPLATES}?domain=${encodeURIComponent(domain)}` : API_ENDPOINTS.INGESTION_TEMPLATES;
    const response = await apiFetch(url, {
      method: 'GET',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to fetch ingestion templates');
    return response.json();
  },

  async saveTemplate(template: IngestionTemplateDto): Promise<IngestionTemplateDto> {
    const token = getToken();
    const response = await apiFetch(API_ENDPOINTS.INGESTION_TEMPLATES, {
      method: 'POST',
      headers: getAuthHeaders(token || ''),
      body: JSON.stringify(template),
    });
    if (!response.ok) throw new Error('Failed to save ingestion template');
    return response.json();
  },

  async deleteTemplate(templateId: string): Promise<void> {
    const token = getToken();
    const response = await apiFetch(`${API_ENDPOINTS.INGESTION_TEMPLATES}/${templateId}`, {
      method: 'DELETE',
      headers: getAuthHeaders(token || ''),
    });
    if (!response.ok) throw new Error('Failed to delete ingestion template');
  },
};

