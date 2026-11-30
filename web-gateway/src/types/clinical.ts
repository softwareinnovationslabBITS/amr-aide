// Author: vishrut.bhushan
// TypeScript interfaces for Clinical antibiogram matrix data and state

export interface AntibioticClassData {
  className: string;
  antibiotics: string[];
}

export interface OrganismResistanceData {
  organismName: string;
  organismFamily: string;
  totalIsolates: number;
  resistancePercentages: Record<string, number>;
  pairStats?: Record<string, {
    totalTested: number;
    resistantCount: number;
  }>;
}

export interface AntibiogramDataResponse {
  antibioticClasses: AntibioticClassData[];
  organismData: Record<string, OrganismResistanceData>;
  totalIsolates: number;
}

export interface AntibiogramFilterPayload {
  organisms: string[];
  antibiotics: string[];
}

export interface EhrAntibiogramState {
  loading: boolean;
  error: string | null;
  data: AntibiogramDataResponse;
  availableOrganisms: string[];
  availableAntibiotics: string[];
  filters: AntibiogramFilterPayload;
}

export interface EhrScatterPoint {
  x: number;
  y: number | null;
  totalCount: number;
  resistantCount: number;
  exposureType: string;
  exposureGroup: string;
}

export interface EhrScatterState {
  loading: boolean;
  error: string | null;
  points: EhrScatterPoint[];
  filters: AntibiogramFilterPayload;
}

export interface EhrResistanceSummary {
  category: string;
  totalCount: number;
  resistantCount: number;
  susceptibleCount: number;
  intermediateCount: number;
  resistanceRate: number;
}

export interface EhrDistributionSummary {
  category: string;
  totalCount: number;
  percentage: number;
}

export interface EhrSummaryState {
  loading: boolean;
  error: string | null;
  wardData: EhrResistanceSummary[];
  ageData: EhrResistanceSummary[];
  genderResistanceData: EhrResistanceSummary[];
  genderDistributionData: EhrDistributionSummary[];
  wardDistributionData: EhrDistributionSummary[];
  ageDistributionData: EhrDistributionSummary[];
  awareData: EhrResistanceSummary[];
  cultureSourceData: EhrResistanceSummary[];
  stayDurationData: EhrResistanceSummary[];
  mdrData: EhrDistributionSummary[];
  filters: AntibiogramFilterPayload;
}
