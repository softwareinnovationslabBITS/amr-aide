import { useState, useEffect, useRef, useCallback } from 'react';
import { ingestionService, IngestionSampleResponse, IngestionTemplateDto } from '../../services/ingestionService';
import type { DomainType, DatasetUploadPopupProps } from './types';
import { MAX_UPLOAD_BYTES } from './constants';
import { useCanonicalPreview } from './useCanonicalPreview';

function requestErrorMessage(error: unknown): string {
  if (error instanceof Error) return error.message;
  if (typeof error === 'object' && error !== null && 'message' in error
      && typeof error.message === 'string') return error.message;
  return typeof error === 'string' ? error : 'Unexpected request failure';
}

export function useDatasetUpload({ open, file: initialFile, onClose, onSuccess }: DatasetUploadPopupProps) {
  const [step, setStep] = useState<number>(1);
  const [selectedDomain, setSelectedDomain] = useState<DomainType>('SURVEILLANCE');
  const [activeFile, setActiveFile] = useState<File | null>(initialFile);

  const [domainTemplates, setDomainTemplates] = useState<IngestionTemplateDto[]>([]);
  const [loadingTemplates, setLoadingTemplates] = useState<boolean>(false);
  const [strategyMode, setStrategyMode] = useState<'AUTO' | 'TEMPLATE'>('AUTO');
  const [selectedTemplateId, setSelectedTemplateId] = useState<string>('AUTO');
  const [previewTab, setPreviewTab] = useState<string>('default');

  const [samplingLoading, setSamplingLoading] = useState<boolean>(false);
  const [samplingError, setSamplingError] = useState<string | null>(null);
  const [sampleResult, setSampleResult] = useState<IngestionSampleResponse | null>(null);
  const [uploadPhase, setUploadPhase] = useState<'IDLE' | 'UPLOADING' | 'PROFILING'>('IDLE');
  const [uploadPercent, setUploadPercent] = useState<number>(0);
  const [uploadLoadedBytes, setUploadLoadedBytes] = useState<number>(0);
  const [uploadTotalBytes, setUploadTotalBytes] = useState<number>(0);
  const [showProfileStats, setShowProfileStats] = useState<boolean>(false);

  const [failedRefinement, setFailedRefinement] = useState<IngestionSampleResponse | null>(null);
  const [userTweakText, setUserTweakText] = useState<string>('');
  const [refiningLoading, setRefiningLoading] = useState<boolean>(false);
  const [showScript, setShowScript] = useState<boolean>(false);

  const [submitLoading, setSubmitLoading] = useState<boolean>(false);
  const [submittedJobId, setSubmittedJobId] = useState<string | null>(null);
  const [saveAsTemplate, setSaveAsTemplate] = useState<boolean>(false);
  const [templateSaveName, setTemplateSaveName] = useState<string>('');
  const [copiedScript, setCopiedScript] = useState<boolean>(false);
  const requestGenerationRef = useRef(0);
  const stagedFileIdRef = useRef<string | null>(null);
  const uploadAbortRef = useRef<AbortController | null>(null);
  const submissionStartedRef = useRef(false);
  const jobSubmittedRef = useRef(false);

  const discardCurrentStagedUpload = useCallback(() => {
    requestGenerationRef.current += 1;
    uploadAbortRef.current?.abort();
    uploadAbortRef.current = null;
    if (submissionStartedRef.current || jobSubmittedRef.current) return;
    const stagedFileId = stagedFileIdRef.current;
    stagedFileIdRef.current = null;
    if (stagedFileId) {
      void ingestionService.discardStagedFile(stagedFileId).catch((error) => {
        console.warn('Could not immediately discard staged upload; server expiry will clean it up:', error);
      });
    }
  }, []);

  useEffect(() => () => discardCurrentStagedUpload(), [discardCurrentStagedUpload]);
  useEffect(() => {
    if (!open) discardCurrentStagedUpload();
  }, [open, discardCurrentStagedUpload]);

  useEffect(() => {
    let cancelled = false;
    if (open) {
      setLoadingTemplates(true);
      ingestionService
        .fetchTemplates(selectedDomain)
        .then((templates) => {
          if (cancelled) return;
          const approved = templates.filter((t) => t.isApproved);
          setDomainTemplates(approved);
        })
        .catch((err) => {
          if (cancelled) return;
          console.warn('Failed to load templates:', err);
          setDomainTemplates([]);
        })
        .finally(() => { if (!cancelled) setLoadingTemplates(false); });
    }
    return () => { cancelled = true; };
  }, [open, selectedDomain]);

  useEffect(() => {
    if (open && initialFile) {
      setSelectedDomain(initialFile.name.toLowerCase().endsWith('.zip') ? 'CLINICAL' : 'SURVEILLANCE');
    }
  }, [open, initialFile]);

  useEffect(() => {
    if (initialFile && initialFile.name.toLowerCase().endsWith(selectedDomain === 'CLINICAL' ? '.zip' : '.csv')) {
      setActiveFile(initialFile);
      setStep(1);
    } else {
      setActiveFile(null);
      setStep(1);
    }
    discardCurrentStagedUpload();
    setSampleResult(null);
    setSamplingLoading(false);
    setRefiningLoading(false);
    setUploadPhase('IDLE');
    setSamplingError(null);
    setSubmittedJobId(null);
    setStrategyMode('AUTO');
    setSelectedTemplateId('AUTO');
    setPreviewTab(selectedDomain === 'CLINICAL' ? 'fact_amr' : 'isolates');
  }, [open, initialFile, selectedDomain, discardCurrentStagedUpload]);

  const {
    isolateColumns, astRows, geneRows, clinicalFactRows,
    clinicalPatientRows, clinicalOrganismRows, clinicalAntibioticRows,
  } = useCanonicalPreview(sampleResult, selectedDomain);

  const handleProceedToFileUpload = () => {
    setStep(2);
  };

  const handleFileChosen = (file: File) => {
    if (file.size > MAX_UPLOAD_BYTES) {
      setSamplingError('File is too large. Maximum allowed size is 2 GB.');
      setActiveFile(null);
      return;
    }
    const extension = selectedDomain === 'CLINICAL' ? '.zip' : '.csv';
    if (!file.name.toLowerCase().endsWith(extension)) {
      setSamplingError(selectedDomain === 'CLINICAL' ? 'Clinical requires a ZIP containing CSV tables.' : 'Surveillance requires one CSV file.');
      setActiveFile(null);
      return;
    }
    setSamplingError(null);
    setSampleResult(null);
    setActiveFile(file);
  };

  const handleStartSampling = () => {
    if (!activeFile) return;
    const templateToUse = strategyMode === 'TEMPLATE' ? selectedTemplateId : 'AI_ONLY';
    runSampling(activeFile, selectedDomain, templateToUse);
  };

  const runSampling = async (file: File, domain: DomainType, templateId: string) => {
    discardCurrentStagedUpload();
    const generation = requestGenerationRef.current;
    setStep(3);
    setSamplingLoading(true);
    setSamplingError(null);
    setFailedRefinement(null);
    setSampleResult(null);
    setUploadPhase('UPLOADING');
    setUploadPercent(0);
    setUploadLoadedBytes(0);
    setUploadTotalBytes(file.size);
    submissionStartedRef.current = false;
    jobSubmittedRef.current = false;
    stagedFileIdRef.current = null;
    const uploadAbortController = new AbortController();
    uploadAbortRef.current = uploadAbortController;

    try {
      const effectiveTemplateId = templateId && templateId !== 'AUTO' ? templateId : 'AI_ONLY';

      // Phase 1: Transfer entire file to server staging storage with real-time progress
      const stageRes = await ingestionService.stageFile(file, (loaded, total) => {
        setUploadLoadedBytes(loaded);
        setUploadTotalBytes(total);
        if (total > 0) {
          setUploadPercent(Math.min(100, Math.round((loaded / total) * 100)));
        }
      }, uploadAbortController.signal);
      if (generation !== requestGenerationRef.current) {
        void ingestionService.discardStagedFile(stageRes.stagedFileId).catch(() => {});
        return;
      }
      stagedFileIdRef.current = stageRes.stagedFileId;
      if (uploadAbortController.signal.aborted) {
        discardCurrentStagedUpload();
        return;
      }

      // Phase 2: Deep streaming dataset profiling and schema mapping against fixed DB catalog
      setUploadPhase('PROFILING');
      const res = await ingestionService.inspectProfile(stageRes.stagedFilePath, domain, effectiveTemplateId);

      if (generation !== requestGenerationRef.current) return;

      // Gate: Check for last-resort user guidance or empty preview rows
      if (res.needsUserGuidance) {
        setSampleResult(res);
        setSamplingError(res.diagnosticAlert || 'Autonomous mapping requires user guidance for ambiguous columns.');
      } else if (!res.previewRows || res.previewRows.length === 0) {
        setSamplingError(
          'Transformer executed but generated 0 canonical preview rows. Please choose another template or refine the file headers.'
        );
        setSampleResult(res);
      } else {
        setSampleResult(res);
        setSamplingError(null);
        setPreviewTab(domain === 'CLINICAL' ? 'fact_amr' : 'isolates');
        setStep(4); // Move to Live Preview!
      }
    } catch (err: unknown) {
      if (generation !== requestGenerationRef.current) return;
      setSamplingError((requestErrorMessage(err) || 'Preparation failed.') + ' Retry preparation. If the source structure is unsupported, format it as the documented CSV/ZIP input or contact the developer.');
      setSampleResult(null);
      setFailedRefinement(null);
    } finally {
      if (uploadAbortRef.current === uploadAbortController) uploadAbortRef.current = null;
      if (generation === requestGenerationRef.current) {
        setSamplingLoading(false);
        setUploadPhase('IDLE');
      }
    }
  };

  const handleRefine = async () => {
    if (!sampleResult || !userTweakText.trim()) return;
    const generation = requestGenerationRef.current;
    setRefiningLoading(true);
    setFailedRefinement(null);
    try {
      const headers = sampleResult.fileProfile?.columns?.map((c) => c.name) || sampleResult.contextInfo?.detectedColumns || [];
      const sampleRows = (sampleResult.previewRows && sampleResult.previewRows.length > 0)
        ? sampleResult.previewRows
        : (sampleResult.fileProfile?.sampleRows || []);
      const res = await ingestionService.refineMapping({
        domain: selectedDomain,
        currentScript: sampleResult.transformerScript || '',
        userInstruction: userTweakText,
        stagedFilePath: sampleResult.stagedFilePath,
        mappingPlan: sampleResult.mappingPlan,
        headers,
        sampleRows,
      });
      if (generation !== requestGenerationRef.current) return;
      if (res.needsUserGuidance) {
        if (sampleResult.mappingApprovalId && sampleResult.mappingPlan?.validation?.passed) {
          setFailedRefinement(res);
          setSamplingError('Refinement failed; the previous valid mapping is unchanged. ' + (res.diagnosticAlert || 'Clarify your instruction and retry.'));
        } else {
          setSampleResult(res);
          setSamplingError(res.diagnosticAlert || 'Source selection requires clarification.');
          setStep(3);
        }
      } else if (res.previewRows && res.previewRows.length > 0) {
        setSampleResult(res);
        setUserTweakText('');
        setSamplingError(null);
        setPreviewTab(selectedDomain === 'CLINICAL' ? 'fact_amr' : 'isolates');
        setStep(4);
      } else {
        setSamplingError('Refinement did not yield valid preview rows. Keeping current mapping.');
      }
    } catch (err: unknown) {
      if (generation === requestGenerationRef.current) setSamplingError('Refinement failed; the previous mapping is unchanged. Retry your request. ' + requestErrorMessage(err));
    } finally {
      if (generation === requestGenerationRef.current) setRefiningLoading(false);
    }
  };

  const handleSubmit = async () => {
    if (!sampleResult || !activeFile) return;
    if (refiningLoading || sampleResult.needsUserGuidance || !sampleResult.mappingApprovalId || !sampleResult.mappingPlan?.validation?.passed) return;
    setSubmitLoading(true);
    submissionStartedRef.current = true;
    try {
      const res = await ingestionService.submitIngestion({
        stagedFilePath: sampleResult.stagedFilePath,
        mappingApprovalId: sampleResult.mappingApprovalId,
        fileName: activeFile.name,
        domain: selectedDomain,
        templateId: sampleResult.matchedTemplateId,
        templateName: saveAsTemplate
          ? (templateSaveName.trim() || `${selectedDomain} Template - ${activeFile.name}`)
          : sampleResult.matchedTemplateName,
        transformerScript: sampleResult.transformerScript,
        mappingPlan: sampleResult.mappingPlan,
        saveAsTemplate: saveAsTemplate,
        totalRows: sampleResult.fileProfile?.totalRows,
      });
      setSubmittedJobId(res.jobId);
      jobSubmittedRef.current = true;
      stagedFileIdRef.current = null;
      setStep(5);
      if (onSuccess) onSuccess();
    } catch (err: unknown) {
      submissionStartedRef.current = false;
      alert('Failed to submit ingestion: ' + requestErrorMessage(err));
    } finally {
      setSubmitLoading(false);
    }
  };

  const handleClose = () => {
    discardCurrentStagedUpload();
    setStep(1);
    setActiveFile(null);
    setSampleResult(null);
    setSubmittedJobId(null);
    setSaveAsTemplate(false);
    setTemplateSaveName('');
    setStrategyMode('AUTO');
    setSelectedTemplateId('AUTO');
    setPreviewTab('isolates');
    onClose();
  };

  return {
    step, setStep, selectedDomain, setSelectedDomain,
    activeFile, setActiveFile, domainTemplates, setDomainTemplates,
    loadingTemplates, setLoadingTemplates, strategyMode, setStrategyMode,
    selectedTemplateId, setSelectedTemplateId, previewTab, setPreviewTab,
    samplingLoading, setSamplingLoading, samplingError, setSamplingError,
    sampleResult, setSampleResult, failedRefinement,
    uploadPhase, setUploadPhase, uploadPercent, setUploadPercent,
    uploadLoadedBytes, setUploadLoadedBytes, uploadTotalBytes, setUploadTotalBytes,
    showProfileStats, setShowProfileStats, userTweakText, setUserTweakText,
    refiningLoading, setRefiningLoading, showScript, setShowScript,
    submitLoading, setSubmitLoading, submittedJobId, setSubmittedJobId,
    saveAsTemplate, setSaveAsTemplate, templateSaveName, setTemplateSaveName,
    copiedScript, setCopiedScript, stagedFileIdRef, uploadAbortRef,
    submissionStartedRef, jobSubmittedRef, discardCurrentStagedUpload, isolateColumns,
    astRows, geneRows, clinicalFactRows, clinicalPatientRows,
    clinicalOrganismRows, clinicalAntibioticRows, handleProceedToFileUpload, handleFileChosen,
    handleStartSampling, runSampling, handleRefine, handleSubmit,
    handleClose,
  };
}

export type DatasetUploadState = ReturnType<typeof useDatasetUpload>;
