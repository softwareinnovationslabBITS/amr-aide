export interface CanonicalAstResult {
  antibiotic?: string | null;
  mic?: string | number | null;
  interpretation?: string | null;
  breakpoint?: string | null;
}

export interface CanonicalGeneResult {
  geneName?: string | null;
  present?: boolean | string | number | null;
  family?: string | null;
}

export interface CanonicalPreviewRow {
  [field: string]: unknown;
  isolateId?: string | null;
  patientId?: string | null;
  cultureOrderId?: string | null;
  organism?: string | null;
  species?: string | null;
  genus?: string | null;
  family?: string | null;
  country?: string | null;
  year?: number | null;
  age?: number | null;
  ageGroup?: string | null;
  gender?: string | null;
  ward?: string | null;
  site?: string | null;
  antibiotic?: string | null;
  antibioticClass?: string | null;
  awareClassification?: string | null;
  susceptibility?: string | null;
  mic?: string | number | null;
  interpretation?: string | null;
  breakpoint?: string | null;
  resistantTimeToCulture?: number | null;
  hadSameClassExposure?: boolean | null;
  minDaysSameClass?: number | null;
  hadDiffClassExposure?: boolean | null;
  minDaysDiffClass?: number | null;
  hadPriorSameOrganism?: boolean | null;
  hadPriorDiffOrganism?: boolean | null;
  results?: CanonicalAstResult[];
  genes?: CanonicalGeneResult[];
}
