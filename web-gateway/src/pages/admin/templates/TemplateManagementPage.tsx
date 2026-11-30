import React, { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  InputAdornment,
  Paper,
  TextField,
  Typography,
} from '@mui/material';
import BiotechIcon from '@mui/icons-material/Biotech';
import CheckIcon from '@mui/icons-material/Check';
import CodeIcon from '@mui/icons-material/Code';
import ContentCopyIcon from '@mui/icons-material/ContentCopy';
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutline';
import HubIcon from '@mui/icons-material/Hub';
import LocalHospitalIcon from '@mui/icons-material/LocalHospital';
import SearchIcon from '@mui/icons-material/Search';
import DataGrid, { DataGridAction, DataGridColumn } from '../../../components/DataGrid';
import ConfirmDialog from '../../../components/ConfirmDialog';
import { ROUTES } from '../../../config/routes';
import { ingestionService, IngestionTemplateDto } from '../../../services/ingestionService';
import '../mappings/TaxonomyMappingPage.css';
import './TemplateManagementPage.css';

interface DeleteConfirmState {
  id?: string;
  name?: string;
}

const domains = [
  { id: 'SURVEILLANCE', label: 'Surveillance', Icon: BiotechIcon },
  { id: 'CLINICAL', label: 'Clinical', Icon: LocalHospitalIcon },
  { id: 'GENOMIC', label: 'Genomic', Icon: HubIcon },
];

const mappingType = (template: IngestionTemplateDto) => {
  const steps = template.mappingPlan?.steps?.length ?? 0;
  const hasGroovy = Boolean(template.mappingPlan?.transformerScript || template.transformerCode);
  if (steps && hasGroovy) return 'Hybrid';
  if (steps) return 'Declarative';
  return 'Groovy';
};

const TemplateManagementPage: React.FC = () => {
  const [search, setSearch] = useState('');
  const [activeDomain, setActiveDomain] = useState(domains[0].id);
  const [templates, setTemplates] = useState<IngestionTemplateDto[]>([]);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [viewingTemplate, setViewingTemplate] = useState<IngestionTemplateDto | null>(null);
  const [copiedCode, setCopiedCode] = useState(false);
  const [deleteConfirm, setDeleteConfirm] = useState<DeleteConfirmState | null>(null);
  const [deleteLoading, setDeleteLoading] = useState(false);

  const loadTemplates = async () => {
    setLoading(true);
    setLoadError(null);
    try {
      setTemplates(await ingestionService.fetchTemplates());
    } catch (error) {
      setLoadError(error instanceof Error ? error.message : 'Could not load ingestion templates.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { void loadTemplates(); }, []);

  const filteredByDomain = useMemo(() => {
    const query = search.trim().toLowerCase();
    return Object.fromEntries(domains.map(({ id }) => [id, templates.filter((template) => {
      if (template.domain.toUpperCase() !== id) return false;
      return !query || template.displayName.toLowerCase().includes(query)
        || template.templateId.toLowerCase().includes(query);
    })]));
  }, [templates, search]);

  const handleDeleteTemplate = async () => {
    if (!deleteConfirm?.id) return;
    setDeleteLoading(true);
    try {
      await ingestionService.deleteTemplate(deleteConfirm.id);
      setDeleteConfirm(null);
      await loadTemplates();
    } catch (error) {
      setLoadError(error instanceof Error ? error.message : 'Could not delete this template.');
    } finally {
      setDeleteLoading(false);
    }
  };

  const copyTransformerCode = async () => {
    const code = viewingTemplate?.mappingPlan?.transformerScript || viewingTemplate?.transformerCode;
    if (!code) return;
    await navigator.clipboard.writeText(code);
    setCopiedCode(true);
    window.setTimeout(() => setCopiedCode(false), 2000);
  };

  const columns = useMemo<DataGridColumn<IngestionTemplateDto>[]>(() => [
    {
      id: 'displayName', label: 'Template name',
      render: (_value, template) => <span className="template-name">{template.displayName}</span>,
    },
    {
      id: 'domain', label: 'Domain', width: '140px',
      render: (_value, template) => <span className="template-domain-chip">{template.domain.toLowerCase()}</span>,
    },
    {
      id: 'mappingPlan', label: 'Mapping', width: '140px',
      render: (_value, template) => <span className="template-type-badge">{mappingType(template)}</span>,
    },
    { id: 'templateId', label: 'Template ID', width: '300px', render: (value: string) => <code className="template-id-code" title={value}>{value}</code> },
  ], []);

  const rowActions = (template: IngestionTemplateDto): DataGridAction[] => [
    { label: 'Inspect mapping', icon: <CodeIcon fontSize="small" />, onClick: () => setViewingTemplate(template) },
    { label: 'Delete template', icon: <DeleteOutlineIcon fontSize="small" />, color: 'error', onClick: () => setDeleteConfirm({ id: template.templateId, name: template.displayName }) },
  ];

  const inspectedPlan = viewingTemplate?.mappingPlan;
  const inspectedCode = inspectedPlan?.transformerScript || viewingTemplate?.transformerCode || '';
  const totalVisible = filteredByDomain[activeDomain]?.length ?? 0;

  return (
    <div className="taxonomy-page-container template-management-page">
      <div className="taxonomy-page-content">
        <nav className="taxonomy-breadcrumb" aria-label="Breadcrumb">
          <Link to={ROUTES.ADMIN}>Admin</Link><span>/</span><span>Ingestion Templates</span>
        </nav>

        <header>
          <h1 className="taxonomy-title">Ingestion Templates</h1>
          <p className="taxonomy-subtitle">Browse and manage reusable mappings by domain.</p>
        </header>

        <div className="taxonomy-tab-bar template-tab-bar" role="tablist" aria-label="Template domain">
          {domains.map(({ id, label, Icon }, index) => (
            <button
              key={id}
              type="button"
              role="tab"
              id={`template-tab-${id}`}
              aria-controls={`template-domain-${id}`}
              aria-selected={activeDomain === id}
              tabIndex={activeDomain === id ? 0 : -1}
              className={`taxonomy-tab-pill${activeDomain === id ? ' taxonomy-tab-pill-active' : ''}`}
              onClick={() => setActiveDomain(id)}
              onKeyDown={(event) => {
                let nextIndex = index;
                if (event.key === 'ArrowRight') nextIndex = (index + 1) % domains.length;
                else if (event.key === 'ArrowLeft') nextIndex = (index + domains.length - 1) % domains.length;
                else if (event.key === 'Home') nextIndex = 0;
                else if (event.key === 'End') nextIndex = domains.length - 1;
                else return;
                event.preventDefault();
                setActiveDomain(domains[nextIndex].id);
                document.getElementById(`template-tab-${domains[nextIndex].id}`)?.focus();
              }}
            >
              <Icon fontSize="small" aria-hidden="true" />
              {label}
              <span className="taxonomy-tab-badge">{filteredByDomain[id]?.length ?? 0}</span>
            </button>
          ))}
        </div>

        <section className="taxonomy-action-bar template-toolbar" aria-label="Template search">
          <div className="taxonomy-search-box">
            <TextField
              fullWidth
              size="small"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder="Search by template name or ID"
              inputProps={{ 'aria-label': 'Search templates by name or ID' }}
              InputProps={{ startAdornment: <InputAdornment position="start"><SearchIcon sx={{ color: '#505081' }} /></InputAdornment> }}
            />
          </div>
          <span className="taxonomy-count-badge">{totalVisible} {totalVisible === 1 ? 'template' : 'templates'}</span>
        </section>

        {loadError && <Alert severity="error" className="template-page-alert">{loadError}</Alert>}

        <div className="template-domain-sections">
          {domains.map(({ id }) => {
            const domainTemplates = filteredByDomain[id] || [];
            return (
              <section
                className="template-domain-section"
                key={id}
                id={`template-domain-${id}`}
                role="tabpanel"
                aria-labelledby={`template-tab-${id}`}
                hidden={activeDomain !== id}
              >
                {loading || domainTemplates.length > 0 ? (
                  <div className="taxonomy-grid-wrapper template-grid-wrapper">
                    <DataGrid columns={columns} rows={domainTemplates} keyField="templateId" isLoading={loading} actions={rowActions} actionsWidth="124px" />
                  </div>
                ) : (
                  <div className="template-section-empty">
                    {search.trim() ? 'No matching templates.' : 'No saved templates.'}
                  </div>
                )}
              </section>
            );
          })}
        </div>
      </div>

      <Dialog open={Boolean(viewingTemplate)} onClose={() => setViewingTemplate(null)} maxWidth="md" fullWidth PaperProps={{ className: 'template-dialog-paper' }}>
        <DialogTitle className="template-dialog-title">
          <Box>
            <Typography variant="h6">{viewingTemplate?.displayName}</Typography>
            <Typography variant="body2">Mapping details</Typography>
          </Box>
          {viewingTemplate && <span className="template-domain-chip">{viewingTemplate.domain.toLowerCase()}</span>}
        </DialogTitle>
        <DialogContent className="template-dialog-content">
          <section className="template-inspector-summary">
            <div><span>Template ID</span><code>{viewingTemplate?.templateId}</code></div>
            <div><span>Mapping type</span><strong>{viewingTemplate ? mappingType(viewingTemplate) : ''}</strong></div>
            <div><span>Version</span><strong>{inspectedPlan?.version ?? 'Not specified'}</strong></div>
          </section>

          {!!inspectedPlan?.joins?.length && (
            <section className="template-inspector-section">
              <Typography variant="subtitle1">Join rules</Typography>
              <div className="template-detail-list">
                {inspectedPlan.joins.map((join, index) => (
                  <Paper className="template-detail-card" key={`${join.relation}-${index}`} variant="outlined">
                    <strong>{join.relation} · {join.cardinality || 'Cardinality not specified'}</strong>
                    <span>Driving keys: {(join.drivingKeys || []).join(' + ') || 'Not specified'}</span>
                    <span>Related keys: {(join.relatedKeys || []).join(' + ') || 'Not specified'}</span>
                    {join.temporal && <span>Time rule: {join.temporal.direction} within {join.temporal.windowSeconds}s; ties {join.temporal.tiePolicy}</span>}
                  </Paper>
                ))}
              </div>
            </section>
          )}

          {!!inspectedPlan?.steps?.length && (
            <section className="template-inspector-section">
              <Typography variant="subtitle1">Declarative mapping steps</Typography>
              <div className="template-detail-list">
                {inspectedPlan.steps.map((step, index) => (
                  <Paper className="template-detail-card" key={`${step.operation}-${index}`} variant="outlined">
                    <strong>{index + 1}. {step.operation}</strong>
                    {step.source && <span>From: <code>{step.source}</code></span>}
                    {step.target && <span>To: <code>{step.target}</code></span>}
                    {!!step.options && Object.keys(step.options).length > 0 && <pre>{JSON.stringify(step.options, null, 2)}</pre>}
                  </Paper>
                ))}
              </div>
            </section>
          )}

          {inspectedPlan?.parserSettings && Object.keys(inspectedPlan.parserSettings).length > 0 && (
            <section className="template-inspector-section">
              <Typography variant="subtitle1">Parser settings</Typography>
              <pre className="template-settings-view">{JSON.stringify(inspectedPlan.parserSettings, null, 2)}</pre>
            </section>
          )}

          <section className="template-inspector-section">
            <div className="template-code-heading">
              <Typography variant="subtitle1">{inspectedCode ? 'Groovy transformer' : 'Mapping steps'}</Typography>
              {inspectedCode && <Button className="template-secondary-button" size="small" startIcon={copiedCode ? <CheckIcon /> : <ContentCopyIcon />} onClick={() => void copyTransformerCode()}>{copiedCode ? 'Copied' : 'Copy code'}</Button>}
            </div>
            <pre className="template-code-view">{inspectedCode || 'This mapping uses declarative operations only.'}</pre>
          </section>
        </DialogContent>
        <DialogActions className="template-dialog-actions">
          <Button className="template-secondary-button" onClick={() => setViewingTemplate(null)}>Close</Button>
        </DialogActions>
      </Dialog>

      <ConfirmDialog
        open={Boolean(deleteConfirm)}
        title="Delete template?"
        message={<>Delete <strong>{deleteConfirm?.name}</strong>? This removes the saved template.</>}
        confirmButtonText={deleteLoading ? 'Deleting...' : 'Delete template'}
        isLoading={deleteLoading}
        onConfirm={() => void handleDeleteTemplate()}
        onCancel={() => setDeleteConfirm(null)}
      />
    </div>
  );
};

export default TemplateManagementPage;
