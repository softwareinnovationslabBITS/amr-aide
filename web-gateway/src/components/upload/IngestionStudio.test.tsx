import React, { act, useState } from 'react';
import { test, expect, jest, beforeEach, afterEach } from '@jest/globals';
import { createRoot, Root } from 'react-dom/client';
import { UploadFileStep } from './UploadFileStep';
import { UploadProcessingStep } from './UploadProcessingStep';
import { UploadMappingFeedback } from './UploadMappingFeedback';
import { UploadMappingDetails } from './UploadMappingDetails';
import { useDatasetUpload } from './useDatasetUpload';
import { ingestionService } from '../../services/ingestionService';
import { useCanonicalPreview } from './useCanonicalPreview';
import type { IngestionSampleResponse } from '../../services/ingestionService';

(globalThis as typeof globalThis & { IS_REACT_ACT_ENVIRONMENT: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

const sample: IngestionSampleResponse = {
  stagedFilePath: 'staged/source.zip', fileName: 'source.zip', domain: 'CLINICAL',
  fingerprint: 'schema', isAutoMatched: false, sampleRowsCount: 0, previewRows: [],
  transformerScript: 'class DynamicIngestionTransformer {}',
  mappingPlan: { version: 1, steps: [], validation: { passed: false } },
  needsUserGuidance: true,
};

let container: HTMLDivElement;
let root: Root;
beforeEach(() => {
  container = document.createElement('div');
  document.body.appendChild(container);
  root = createRoot(container);
});
afterEach(() => {
  act(() => root.unmount());
  container.remove();
});
const render = (element: React.ReactElement) => act(() => root.render(element));
const button = (text: string) => Array.from(container.querySelectorAll('button'))
  .find(element => element.textContent?.includes(text))!;

test('shows both domain upload contracts before submission', () => {
  const props: React.ComponentProps<typeof UploadFileStep> = {
    step: 2, selectedDomain: 'CLINICAL', activeFile: null, setActiveFile: jest.fn(),
    domainTemplates: [], loadingTemplates: false, strategyMode: 'AUTO', setStrategyMode: jest.fn(),
    selectedTemplateId: '', setSelectedTemplateId: jest.fn(), handleFileChosen: jest.fn(), samplingError: null,
  };
  render(<UploadFileStep {...props} />);
  expect(container.textContent).toContain('ZIP of CSV tables: patient ID, culture/order ID');
  expect(container.textContent).toContain('reshape wide Clinical matrices first');
  render(<UploadFileStep {...props} selectedDomain="SURVEILLANCE" />);
  expect(container.textContent).toContain('One CSV: isolate/sample ID');
});

test('keeps failed mapping code inspectable alongside the reason and refinement action', () => {
  const refine = jest.fn(async () => {});
  function Failure() {
    const [showScript, setShowScript] = useState(false);
    return <UploadProcessingStep
      step={3} setStep={jest.fn()} samplingLoading={false} samplingError="Required order identifier is unresolved"
      uploadPhase="IDLE" uploadPercent={0} uploadLoadedBytes={0} uploadTotalBytes={0}
      handleStartSampling={jest.fn()} sampleResult={sample} userTweakText="Use the order identifier"
      setUserTweakText={jest.fn()} handleRefine={refine} refiningLoading={false}
      showScript={showScript} setShowScript={setShowScript} copiedScript={false} setCopiedScript={jest.fn()}
    />;
  }
  render(<Failure />);
  expect(container.textContent).toContain('Required order identifier is unresolved');
  act(() => button('Inspect Transformer Script').click());
  expect(button('Hide Transformer Script')).toBeDefined();
  expect(container.querySelector('pre')?.textContent).toContain('DynamicIngestionTransformer');
  act(() => button('Mapping Details').click());
  expect(container.textContent).toContain('Not validated');
  expect(container.textContent).not.toContain('Sandbox Validated');
  act(() => button('Refine').click());
  expect(refine).toHaveBeenCalledTimes(1);
});

test('renders backend feedback without inventing field-specific warnings', () => {
  render(<UploadMappingFeedback feedback="Check the selected interpretation column." />);
  expect(container.textContent).toContain('Check the selected interpretation column.');
  expect(container.textContent).toContain('Ingestion remains blocked');
  render(<UploadMappingFeedback feedback="Check the selected interpretation column." canProceed />);
  expect(container.textContent).toContain('continue with this reviewed mapping');
  render(<UploadMappingFeedback />);
  expect(container.textContent).toBe('');
});

test('does not offer an empty code inspector before code exists', () => {
  render(<UploadMappingDetails sampleResult={{ ...sample, transformerScript: undefined }} showScript={false}
    setShowScript={jest.fn()} copiedScript={false} setCopiedScript={jest.fn()} />);
  expect(button('No transformer code generated yet').disabled).toBe(true);
});


test('does not invent a dataset site or culture identifiers in the preview', () => {
  function Probe() {
    const { clinicalFactRows } = useCanonicalPreview({ ...sample, previewRows: [{ organism: 'Example species', antibiotic: 'Example agent' }] }, 'CLINICAL');
    return <pre>{JSON.stringify(clinicalFactRows[0])}</pre>;
  }
  render(<Probe />);
  const row = JSON.parse(container.querySelector('pre')!.textContent!);
  expect(row.site).toBe('Unknown');
  expect(row.ward).toBe('Unknown');
  expect(row.cultureOrderId).toBe('-');
  expect(row.patientId).toBe('-');
});


test('keeps source selections collapsed until requested', () => {
  render(<UploadMappingDetails sampleResult={{ ...sample, mappingPlan: { ...sample.mappingPlan!, drivingFile: 'observations.csv' } }}
    showScript={false} setShowScript={jest.fn()} copiedScript={false} setCopiedScript={jest.fn()} />);
  const sources = button('Selected clinical sources');
  expect(sources.getAttribute('aria-expanded')).toBe('false');
  act(() => sources.click());
  expect(sources.getAttribute('aria-expanded')).toBe('true');
  expect(container.textContent).toContain('Driving table');
});


test('retains the approved mapping when a refinement candidate fails validation', async () => {
  let current!: ReturnType<typeof useDatasetUpload>;
  function Probe() {
    current = useDatasetUpload({ open: false, file: null, onClose: jest.fn(), onSuccess: jest.fn() });
    return null;
  }
  render(<Probe />);
  const previous = { ...sample, needsUserGuidance: false, mappingApprovalId: 'approved',
    mappingPlan: { ...sample.mappingPlan!, validation: { passed: true } } };
  const failed = { ...sample, diagnosticAlert: 'Selected source column is unresolved' };
  const refine = jest.spyOn(ingestionService, 'refineMapping').mockResolvedValue(failed);
  try {
    act(() => { current.setSampleResult(previous); current.setUserTweakText('Use the encounter field'); current.setStep(4); });
    await act(async () => { await current.handleRefine(); });
    expect(current.sampleResult).toBe(previous);
    expect(current.failedRefinement).toBe(failed);
    expect(current.step).toBe(4);
    expect(current.samplingError).toContain('previous valid mapping is unchanged');
  } finally { refine.mockRestore(); }
});

test.each([
  ['source.csv', 'SURVEILLANCE'],
  ['source.zip', 'CLINICAL'],
] as const)('retains a dropped %s when advancing past domain selection', async (name, domain) => {
  const file = new File(['sample'], name);
  let current!: ReturnType<typeof useDatasetUpload>;
  const templates = jest.spyOn(ingestionService, 'fetchTemplates').mockResolvedValue([]);
  function Probe() {
    current = useDatasetUpload({ open: true, file, onClose: jest.fn() });
    return null;
  }
  try {
    await act(async () => { root.render(<Probe />); });
    expect(current.selectedDomain).toBe(domain);
    expect(current.activeFile).toBe(file);
    act(() => current.handleProceedToFileUpload());
    expect(current.step).toBe(2);
    expect(current.activeFile).toBe(file);
  } finally {
    templates.mockRestore();
  }
});

test('opens one domain-specific file picker and retains the chosen file', async () => {
  let current!: ReturnType<typeof useDatasetUpload>;
  const templates = jest.spyOn(ingestionService, 'fetchTemplates').mockResolvedValue([]);
  const picker = jest.spyOn(HTMLInputElement.prototype, 'click').mockImplementation(() => {});
  function Probe() {
    current = useDatasetUpload({ open: true, file: null, onClose: jest.fn() });
    return <UploadFileStep {...current} />;
  }
  try {
    await act(async () => { root.render(<Probe />); });
    expect(picker).not.toHaveBeenCalled();
    await act(async () => { current.setSelectedDomain('CLINICAL'); });
    act(() => current.handleProceedToFileUpload());
    expect(picker).not.toHaveBeenCalled();
    act(() => container.querySelector<HTMLButtonElement>('[aria-label="Select a dataset file"]')!.click());
    expect(picker).toHaveBeenCalledTimes(1);
    const input = container.querySelector<HTMLInputElement>('input[type="file"]')!;
    expect(input.accept).toContain('.zip');
    const file = new File(['sample'], 'source.zip');
    Object.defineProperty(input, 'files', { configurable: true, value: [file] });
    act(() => input.dispatchEvent(new Event('change', { bubbles: true })));
    expect(current.activeFile).toBe(file);
    expect(container.textContent).toContain('source.zip');
    expect(picker).toHaveBeenCalledTimes(1);
  } finally {
    picker.mockRestore();
    templates.mockRestore();
  }
});
