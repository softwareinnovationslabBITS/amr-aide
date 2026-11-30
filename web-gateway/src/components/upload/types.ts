export type DomainType = 'SURVEILLANCE' | 'CLINICAL';

export interface DatasetUploadPopupProps {
  open: boolean;
  file: File | null;
  onClose: () => void;
  onSuccess?: () => void;
}

export interface AstPreviewRow {
  rowNum: number;
  isolateId: string;
  organism: string;
  year: string | number;
  country: string;
  antibiotic: string;
  mic: string;
  interpretation: string;
  breakpoint: string;
}

export interface GenePreviewRow {
  rowNum: number;
  isolateId: string;
  organism: string;
  geneName: string;
  present: string;
  isPositive: boolean;
  family: string;
}
