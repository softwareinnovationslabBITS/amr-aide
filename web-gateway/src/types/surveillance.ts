// Author: vishrut.bhushan
// TypeScript interfaces for AMR analytics data and state

/**
 * TypeScript interfaces for AMR analysis module.
 */

export interface DropdownOption {
  key: string;
  value: string;
}

/* ────────── Map types ────────── */

export interface CountryResistanceData {
  countryCode: string;
  countryName: string;
  antibiotic: string | null;
  pathogen: string | null;
  year: number | null;
  resistancePercentage: number | null;
  totalPairs: number;
  resistantCount: number;
  intermediateCount: number;
  susceptibleCount: number;
}

export interface StateResistanceData {
  stateCode: string;
  stateName: string;
  antibiotic: string | null;
  pathogen: string | null;
  year: number | null;
  resistancePercentage: number | null;
  totalPairs: number;
  resistantCount: number;
  intermediateCount: number;
  susceptibleCount: number;
}

export interface ResistanceFilterPayload {
  antibioticClasses: string[];
  pathogenGenus: string[];
  years: string[];
  type: 'resistance' | 'susceptibility';
}

export type MapLevel = 'countries' | 'states';

export interface MapState {
  loading: boolean;
  error: string | null;
  countryData: CountryResistanceData[];
  stateData: StateResistanceData[];
  mapLevel: MapLevel;
  filters: ResistanceFilterPayload;
}

/* ────────── Charts types ────────── */

export interface ResistanceTrendData {
  year: number;
  resistanceRate: number;
  susceptibilityRate: number;
  totalSamples: number;
}

export interface CategoryCountData {
  category: string;
  count: number;
  percentage: number;
}

export interface ResistanceCategoryData {
  category: string;
  totalSamples: number;
  resistantCount: number;
  susceptibleCount: number;
  resistanceRate: number;
  susceptibilityRate: number;
}



export interface ChartFilterPayload {
  antibioticClasses: string[];
  pathogenGenus: string[];
  countries: string[];
}

export interface ChartsState {
  loading: boolean;
  error: string | null;
  trendData: ResistanceTrendData[];
  sourceData: CategoryCountData[];
  ageData: CategoryCountData[];
  genderData: ResistanceCategoryData[];
  patientTypeData: ResistanceCategoryData[];
  sourceResistanceData: ResistanceCategoryData[];
  ageResistanceData: ResistanceCategoryData[];
  awareData: ResistanceCategoryData[];
  antibioticClasses: DropdownOption[];
  countries: DropdownOption[];
  filters: ChartFilterPayload;
  metric: 'resistance' | 'susceptibility';
}

/* ────────── Filter / metadata types ────────── */

export interface FilterState {
  loading: boolean;
  antibioticClasses: DropdownOption[];
  pathogenGenus: DropdownOption[];
  years: DropdownOption[];
}
