import { useMemo } from 'react';
import type { IngestionSampleResponse } from '../../services/ingestionService';
import type { DomainType, AstPreviewRow, GenePreviewRow } from './types';

export function useCanonicalPreview(sampleResult: IngestionSampleResponse | null, selectedDomain: DomainType) {
  // Derived Multi-Table Datasets for Live Canonical Preview
  // 1. All distinct scalar columns for Isolates & Demographics
  const isolateColumns = useMemo(() => {
    if (!sampleResult?.previewRows || sampleResult.previewRows.length === 0) return [];
    const colSet = new Set<string>();
    const isSurveillance = selectedDomain === 'SURVEILLANCE';
    const priorityCols = isSurveillance
      ? [
          'isolateId', 'species', 'genus', 'family',
          'country', 'state', 'year', 'ageGroup', 'gender',
          'specimen', 'source', 'specialty', 'patientType', 'ward', 'study',
        ]
      : [
          'isolateId', 'patientId', 'species', 'genus', 'family',
          'country', 'state', 'year', 'age', 'gender',
          'specimen', 'source', 'specialty', 'patientType', 'ward', 'study',
        ];
    priorityCols.forEach((col) => {
      if (sampleResult.previewRows.some((r) => r[col] !== undefined && r[col] !== null)) {
        colSet.add(col);
      }
    });
    sampleResult.previewRows.forEach((row) => {
      Object.keys(row).forEach((k) => {
        if (k !== 'results' && k !== 'genes' && !colSet.has(k)) {
          // Surveillance only uses ageGroup, skip unnecessary numeric age column
          if (isSurveillance && k === 'age') return;
          colSet.add(k);
        }
      });
    });
    if (sampleResult.previewRows.some((r) => Array.isArray(r.results) && r.results.length > 0)) {
      colSet.add('_resultsCount');
    }
    if (sampleResult.previewRows.some((r) => Array.isArray(r.genes) && r.genes.length > 0)) {
      colSet.add('_genesCount');
    }
    return Array.from(colSet);
  }, [sampleResult, selectedDomain]);

  // 2. Flattened Antibiotic Susceptibility Tests (AST) table
  const astRows = useMemo(() => {
    if (!sampleResult?.previewRows) return [];
    const rows: AstPreviewRow[] = [];
    sampleResult.previewRows.forEach((rec, recIdx) => {
      const isolateId = rec.isolateId || rec.patientId || `Record #${recIdx + 1}`;
      const organism = rec.species || rec.genus || rec.organism || '-';
      const year = rec.year || '-';
      const country = rec.country || '-';
      if (Array.isArray(rec.results)) {
        rec.results.forEach((ast) => {
          rows.push({
            rowNum: rows.length + 1,
            isolateId,
            organism,
            year,
            country,
            antibiotic: ast.antibiotic || '-',
            mic: ast.mic !== undefined && ast.mic !== null ? String(ast.mic) : '-',
            interpretation: ast.interpretation || '-',
            breakpoint: ast.breakpoint || '-',
          });
        });
      } else if (rec.antibiotic) {
        rows.push({
          rowNum: rows.length + 1,
          isolateId,
          organism,
          year,
          country,
          antibiotic: rec.antibiotic || '-',
          mic: rec.mic !== undefined && rec.mic !== null ? String(rec.mic) : '-',
          interpretation: rec.interpretation || '-',
          breakpoint: rec.breakpoint || '-',
        });
      }
    });
    return rows;
  }, [sampleResult]);

  // 3. Flattened Resistance Genes / Alleles table
  const geneRows = useMemo(() => {
    if (!sampleResult?.previewRows) return [];
    const rows: GenePreviewRow[] = [];
    sampleResult.previewRows.forEach((rec, recIdx) => {
      const isolateId = rec.isolateId || rec.patientId || `Record #${recIdx + 1}`;
      const organism = rec.species || rec.genus || rec.organism || '-';
      if (Array.isArray(rec.genes)) {
        rec.genes.forEach((g) => {
          const isPres = g.present === true || g.present === 'true' || g.present === 1 || g.present === '1';
          const isAbs = g.present === false || g.present === 'false' || g.present === 0 || g.present === '0';
          rows.push({
            rowNum: rows.length + 1,
            isolateId,
            organism,
            geneName: g.geneName || '-',
            present: isPres ? 'Present' : isAbs ? 'Absent' : String(g.present ?? '-'),
            isPositive: isPres,
            family: g.family || '-',
          });
        });
      }
    });
    return rows;
  }, [sampleResult]);

  // Derived Multi-Table Datasets for Live Clinical Analytics Preview (Target DB: clinical_analytics)
  // 1. fact_amr: Individual Clinical records / culture records
  const clinicalFactRows = useMemo(() => {
    if (!sampleResult?.previewRows || selectedDomain !== 'CLINICAL') return [];
    return sampleResult.previewRows.map((rec, idx) => ({
      rowNum: idx + 1,
      cultureOrderId: rec.cultureOrderId || '-',
      patientId: rec.patientId || '-',
      organism: rec.organism || rec.species || '-',
      antibiotic: rec.antibiotic || '-',
      susceptibility: rec.susceptibility || '-',
      ward: rec.ward || 'Unknown',
      site: rec.site || 'Unknown',
      resistantTimeToCulture: rec.resistantTimeToCulture ?? '-',
      hadSameClassExposure: rec.hadSameClassExposure === true ? 'Yes' : rec.hadSameClassExposure === false ? 'No' : '-',
      minDaysSameClass: rec.minDaysSameClass ?? '-',
      hadDiffClassExposure: rec.hadDiffClassExposure === true ? 'Yes' : rec.hadDiffClassExposure === false ? 'No' : '-',
      minDaysDiffClass: rec.minDaysDiffClass ?? '-',
      hadPriorSameOrganism: rec.hadPriorSameOrganism === true ? 'Yes' : rec.hadPriorSameOrganism === false ? 'No' : '-',
      hadPriorDiffOrganism: rec.hadPriorDiffOrganism === true ? 'Yes' : rec.hadPriorDiffOrganism === false ? 'No' : '-',
    }));
  }, [sampleResult, selectedDomain]);

  // 2. dim_patient: Deduplicated patient dimensions
  const clinicalPatientRows = useMemo(() => {
    if (!sampleResult?.previewRows || selectedDomain !== 'CLINICAL') return [];
    const patientMap = new Map<string, { patientId: string; age: string; gender: string; count: number }>();
    sampleResult.previewRows.forEach((rec) => {
      const pId = String(rec.patientId || 'Unknown').trim();
      const ageVal = rec.age ?? rec.ageGroup ?? '-';
      const genderVal = rec.gender ?? 'Unknown';
      if (!patientMap.has(pId)) {
        patientMap.set(pId, { patientId: pId, age: String(ageVal), gender: String(genderVal), count: 1 });
      } else {
        const cur = patientMap.get(pId)!;
        cur.count += 1;
        if (cur.age === '-' && ageVal !== '-') cur.age = String(ageVal);
        if (cur.gender === 'Unknown' && genderVal !== 'Unknown') cur.gender = String(genderVal);
      }
    });
    return Array.from(patientMap.values()).map((p, idx) => ({ rowNum: idx + 1, ...p }));
  }, [sampleResult, selectedDomain]);

  // 3. dim_organism: Deduplicated organism dimensions
  const clinicalOrganismRows = useMemo(() => {
    if (!sampleResult?.previewRows || selectedDomain !== 'CLINICAL') return [];
    const orgMap = new Map<string, { organism: string; species: string; genus: string; family: string; count: number }>();
    sampleResult.previewRows.forEach((rec) => {
      const orgName = String(rec.organism || rec.species || 'Unknown').trim();
      const spec = String(rec.species || orgName).trim();
      const gen = String(rec.genus || (orgName.includes(' ') ? orgName.split(' ')[0] : orgName)).trim();
      const fam = String(rec.family || '-').trim();
      if (!orgMap.has(orgName)) {
        orgMap.set(orgName, { organism: orgName, species: spec, genus: gen, family: fam, count: 1 });
      } else {
        const cur = orgMap.get(orgName)!;
        cur.count += 1;
        if (cur.family === '-' && fam !== '-') cur.family = fam;
      }
    });
    return Array.from(orgMap.values()).map((o, idx) => ({ rowNum: idx + 1, ...o }));
  }, [sampleResult, selectedDomain]);

  // 4. dim_antibiotic: Deduplicated antibiotic dimensions
  const clinicalAntibioticRows = useMemo(() => {
    if (!sampleResult?.previewRows || selectedDomain !== 'CLINICAL') return [];
    const abxMap = new Map<string, { antibiotic: string; antibioticClass: string; awareClassification: string; count: number }>();
    sampleResult.previewRows.forEach((rec) => {
      const abxName = String(rec.antibiotic || 'Unknown').trim();
      const abxClass = String(rec.antibioticClass || '-').trim();
      const aware = String(rec.awareClassification || '-').trim();
      if (!abxMap.has(abxName)) {
        abxMap.set(abxName, { antibiotic: abxName, antibioticClass: abxClass, awareClassification: aware, count: 1 });
      } else {
        const cur = abxMap.get(abxName)!;
        cur.count += 1;
        if (cur.antibioticClass === '-' && abxClass !== '-') cur.antibioticClass = abxClass;
        if (cur.awareClassification === '-' && aware !== '-') cur.awareClassification = aware;
      }
    });
    return Array.from(abxMap.values()).map((a, idx) => ({ rowNum: idx + 1, ...a }));
  }, [sampleResult, selectedDomain]);

  return { isolateColumns, astRows, geneRows, clinicalFactRows, clinicalPatientRows, clinicalOrganismRows, clinicalAntibioticRows };
}
