// Author: vishrut.bhushan
// Clinical analytics API service for antibiogram matrix data

import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import { API_ENDPOINTS } from '../config/api';
import type {
  AntibiogramDataResponse,
  AntibiogramFilterPayload,
  EhrDistributionSummary,
  EhrScatterPoint,
  EhrResistanceSummary,
} from '../types/clinical';
import type { DropdownOption } from '../types/surveillance';

const CLINICAL_BASE = API_ENDPOINTS.CLINICAL;

const buildFilterParams = (filters: AntibiogramFilterPayload) => {
  const params = new URLSearchParams();

  filters.organisms
    .map((value) => value.trim())
    .filter((value) => value.length > 0)
    .forEach((value) => params.append('organisms', value));

  filters.antibiotics
    .map((value) => value.trim())
    .filter((value) => value.length > 0)
    .forEach((value) => params.append('antibiotics', value));

  return params.toString();
};

/** Fetches Clinical antibiogram matrix data with optional organism/antibiotic filters. */
export async function fetchAntibiogramData(
  filters: AntibiogramFilterPayload,
): Promise<AntibiogramDataResponse> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/antibiogram${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical antibiogram request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches Clinical metadata options by type (organisms, antibiotics). */
export async function fetchEhrMetadata(type: string): Promise<DropdownOption[]> {
  const res = await apiFetch(`${CLINICAL_BASE}/metadata/${type}`, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });
  if (!res.ok) {
    throw new Error(`Clinical metadata ${type} failed: ${res.status}`);
  }
  return res.json();
}

/** Fetches scatter plot data for selected organism/antibiotic filters. */
export async function fetchEhrScatterData(
  filters: AntibiogramFilterPayload,
): Promise<EhrScatterPoint[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/scatter${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical scatter request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches ward-level resistance summary data. */
export async function fetchEhrWardSummary(
  filters: AntibiogramFilterPayload,
): Promise<EhrResistanceSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/ward${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical ward summary request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches age-group resistance summary data. */
export async function fetchEhrAgeSummary(
  filters: AntibiogramFilterPayload,
): Promise<EhrResistanceSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/age-group${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical age summary request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches gender resistance summary data. */
export async function fetchEhrGenderResistance(
  filters: AntibiogramFilterPayload,
): Promise<EhrResistanceSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/gender-resistance${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical gender resistance request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches gender distribution data. */
export async function fetchEhrGenderDistribution(
  filters: AntibiogramFilterPayload,
): Promise<EhrDistributionSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/gender-distribution${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical gender distribution request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches ward distribution data. */
export async function fetchEhrWardDistribution(
  filters: AntibiogramFilterPayload,
): Promise<EhrDistributionSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/ward-distribution${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical ward distribution request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches age-group distribution data. */
export async function fetchEhrAgeDistribution(
  filters: AntibiogramFilterPayload,
): Promise<EhrDistributionSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/age-distribution${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical age distribution request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches WHO AWaRe classification summary data. */
export async function fetchEhrAwareSummary(
  filters: AntibiogramFilterPayload,
): Promise<EhrResistanceSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/aware${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical AWaRe summary request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches culture source resistance summary data. */
export async function fetchEhrCultureSourceSummary(
  filters: AntibiogramFilterPayload,
): Promise<EhrResistanceSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/culture-sources${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical culture source summary request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches stay duration (HAI vs CAI) resistance summary data. */
export async function fetchEhrStayDurationSummary(
  filters: AntibiogramFilterPayload,
): Promise<EhrResistanceSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/stay-duration${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical stay duration summary request failed: ${res.status}`);
  }

  return res.json();
}

/** Fetches MDR spectrum distribution summary data. */
export async function fetchEhrMdrSummary(
  filters: AntibiogramFilterPayload,
): Promise<EhrDistributionSummary[]> {
  const query = buildFilterParams(filters);
  const url = `${CLINICAL_BASE}/summary/mdr-spectrum${query ? `?${query}` : ''}`;

  const res = await apiFetch(url, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });

  if (!res.ok) {
    throw new Error(`Clinical MDR summary request failed: ${res.status}`);
  }

  return res.json();
}
