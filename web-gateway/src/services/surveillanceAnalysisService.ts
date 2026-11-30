// Author: vishrut.bhushan
// AMR analytics API service for resistance data and chart data

/**
 * AMR Analysis API service using apiFetch + getAuthHeaders.
 */
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import { API_ENDPOINTS } from '../config/api';
import type {
  CountryResistanceData,
  StateResistanceData,
  ResistanceFilterPayload,
  ChartFilterPayload,
  ResistanceTrendData,
  CategoryCountData,
  ResistanceCategoryData,
  DropdownOption,
} from '../types/surveillance';

const SURVEILLANCE_BASE = API_ENDPOINTS.SURVEILLANCE;

/* ────────── Resistance Map ────────── */

/** Fetches country-level resistance map data. */
export async function fetchCountryResistance(
  filter: ResistanceFilterPayload,
): Promise<CountryResistanceData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/data/resistance/map`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify({
      antibioticClasses: filter.antibioticClasses,
      pathogenGenus: filter.pathogenGenus,
      years: filter.years.map(Number),
      type: filter.type,
    }),
  });
  if (!res.ok) throw new Error(`Resistance map failed: ${res.status}`);
  return res.json();
}

/** Fetches state-level resistance map data. */
export async function fetchStateResistance(
  filter: ResistanceFilterPayload,
): Promise<StateResistanceData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/data/resistance/states`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify({
      antibioticClasses: filter.antibioticClasses,
      pathogenGenus: filter.pathogenGenus,
      years: filter.years.map(Number),
      type: filter.type,
    }),
  });
  if (!res.ok) throw new Error(`State resistance failed: ${res.status}`);
  return res.json();
}

/* ────────── Charts ────────── */

/** Fetches resistance trend chart data over time. */
export async function fetchResistanceTrend(
  filters: ChartFilterPayload,
): Promise<ResistanceTrendData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/resistance-trend/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`Resistance trend failed: ${res.status}`);
  return res.json();
}

/** Fetches source distribution chart data. */
export async function fetchSourceDistribution(
  filters: ChartFilterPayload,
): Promise<CategoryCountData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/source-distribution/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`Source distribution failed: ${res.status}`);
  return res.json();
}

/** Fetches source resistance rate chart data. */
export async function fetchSourceResistanceRates(
  filters: ChartFilterPayload,
): Promise<ResistanceCategoryData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/source-resistance/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`Source resistance rates failed: ${res.status}`);
  return res.json();
}

/** Fetches age distribution chart data. */
export async function fetchAgeDistribution(
  filters: ChartFilterPayload,
): Promise<CategoryCountData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/age-distribution/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken()),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`Age distribution failed: ${res.status}`);
  return res.json();
}

/** Fetches age-group resistance rate chart data. */
export async function fetchAgeResistanceRates(
  filters: ChartFilterPayload,
): Promise<ResistanceCategoryData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/age-resistance/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`Age resistance rates failed: ${res.status}`);
  return res.json();
}

/** Fetches gender distribution chart data. */
export async function fetchGenderDistribution(
  filters: ChartFilterPayload,
): Promise<ResistanceCategoryData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/gender-distribution/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`Gender distribution failed: ${res.status}`);
  return res.json();
}

/** Fetches patient type distribution chart data. */
export async function fetchPatientTypeDistribution(
  filters: ChartFilterPayload,
): Promise<ResistanceCategoryData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/patient-type-distribution/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`Patient type distribution failed: ${res.status}`);
  return res.json();
}

/** Fetches AWaRe category distribution and resistance rates. */
export async function fetchAwareDistribution(
  filters: ChartFilterPayload,
): Promise<ResistanceCategoryData[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/charts/aware/filter`, {
    method: 'POST',
    headers: getAuthHeaders(getToken() ?? ''),
    body: JSON.stringify(filters),
  });
  if (!res.ok) throw new Error(`AWaRe distribution failed: ${res.status}`);
  return res.json();
}

/* ────────── Metadata ────────── */

/** Fetches dropdown metadata by type (pathogen-genus, antibiotic-classes, years, countries). */
export async function fetchMetadata(type: string): Promise<DropdownOption[]> {
  const res = await apiFetch(`${SURVEILLANCE_BASE}/metadata/${type}`, {
    method: 'GET',
    headers: getAuthHeaders(getToken() ?? ''),
  });
  if (!res.ok) throw new Error(`Metadata ${type} failed: ${res.status}`);
  return res.json();
}
