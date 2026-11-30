import atlasTemplate from './surveillance/atlas.json';
import mgbTemplate from './clinical/mgb.json';
import stanfordTemplate from './clinical/stanford.json';

export interface DatasetTemplate {
  id: string;
  name: string;
  type: 'SURVEILLANCE' | 'CLINICAL';
  config: {
    site?: string;
    layoutMode?: 'PAIRWISE_ADJACENT' | 'GROUPED_BLOCKS';
    antibioticStartIndex?: number;
    hasGeneticInformation?: boolean;
    geneticStartIndex?: number;
    files?: Record<string, string>;
    fieldMappings: Record<string, string>;
  };
}

export const SURVEILLANCE_TEMPLATES: DatasetTemplate[] = [
  atlasTemplate as DatasetTemplate,
];

export const CLINICAL_TEMPLATES: DatasetTemplate[] = [
  mgbTemplate as DatasetTemplate,
  stanfordTemplate as DatasetTemplate,
];

export const ALL_DATASET_TEMPLATES: DatasetTemplate[] = [
  ...SURVEILLANCE_TEMPLATES,
  ...CLINICAL_TEMPLATES,
];

export const getTemplatesForType = (type: 'SURVEILLANCE' | 'CLINICAL'): DatasetTemplate[] => {
  return type === 'CLINICAL' ? CLINICAL_TEMPLATES : SURVEILLANCE_TEMPLATES;
};

export const findTemplateById = (id: string): DatasetTemplate | undefined => {
  return ALL_DATASET_TEMPLATES.find((t) => t.id === id);
};
