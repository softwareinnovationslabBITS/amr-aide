import { ScientificName, isOrganismField } from '../../components/common/ScientificName';
import React, { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import {
  Button, Chip, CircularProgress, Dialog, DialogActions, DialogContent,
  DialogTitle, IconButton, Tab, Tabs, TextField,
} from '@mui/material';
import DownloadOutlinedIcon from '@mui/icons-material/DownloadOutlined';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import ExpandLessIcon from '@mui/icons-material/ExpandLess';
import FilterListIcon from '@mui/icons-material/FilterList';
import { apiFetch } from '../../utils/apiClient';
import { API_ENDPOINTS } from '../../config/api';
import './RawDataPage.css';

type Domain = 'surveillance' | 'clinical' | 'genomic';
type TableOption = { name: string; label: string; columns: string[]; columnLabels?: string[] };
type DataRow = Record<string, unknown>;
type BrowseResponse = { columns: string[]; columnLabels?: string[]; rows: DataRow[]; total: number; page: number; size: number };
type RelatedSection = { title: string; columns: string[]; columnLabels?: string[]; rows: DataRow[] };
type RelatedResponse = { sections: RelatedSection[] };
const PAGE_SIZE = 50;
const API: Record<'surveillance' | 'clinical', string> = {
  surveillance: API_ENDPOINTS.SURVEILLANCE_DATA,
  clinical: API_ENDPOINTS.CLINICAL_DATA,
};

const RawDataPage: React.FC = () => {
  const location = useLocation();
  const requestedDomain = new URLSearchParams(location.search).get('domain');
  const [domain, setDomain] = useState<Domain>(requestedDomain === 'clinical' ? 'clinical' : 'surveillance');
  const [tables, setTables] = useState<TableOption[]>([]);
  const [table, setTable] = useState('');
  const [data, setData] = useState<BrowseResponse | null>(null);
  const [search, setSearch] = useState('');
  const [filters, setFilters] = useState<Record<string, string>>({});
  const [filterDraft, setFilterDraft] = useState<Record<string, string>>({});
  const [filterOpen, setFilterOpen] = useState(false);
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState('');
  const [direction, setDirection] = useState<'asc' | 'desc'>('asc');
  const [selected, setSelected] = useState<string[]>([]);
  const [expanded, setExpanded] = useState<string[]>([]);
  const [related, setRelated] = useState<Record<string, RelatedResponse>>({});
  const [relatedLoading, setRelatedLoading] = useState<string[]>([]);
  const [relatedErrors, setRelatedErrors] = useState<Record<string, string>>({});
  const [exporting, setExporting] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const base = domain === 'genomic' ? '' : API[domain];
  const primaryTable = tables[0];
  const activeFilterCount = Object.values(filters).filter(value => value.trim()).length;

  useEffect(() => {
    const requested = new URLSearchParams(location.search).get('domain');
    if (requested === 'surveillance' || requested === 'clinical') setDomain(requested);
  }, [location.search]);

  useEffect(() => {
    setTables([]); setData(null); setTable(''); setSelected([]); setExpanded([]); setRelated({}); setFilters({}); setFilterDraft({}); setPage(0); setSearch('');
    if (!base) return;
    apiFetch(`${base}/tables`)
      .then(async response => { if (!response.ok) throw new Error('Could not load available data'); return response.json(); })
      .then((result: TableOption[]) => { setTables(result); setTable(result[0]?.name ?? ''); })
      .catch(reason => setError(reason.message || 'Could not load available data'));
  }, [base]);

  useEffect(() => {
    if (!base || !table) return;
    let cancelled = false;
    const run = async () => {
      setLoading(true); setError('');
      try {
        const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE), search, sort, direction });
        Object.entries(filters).forEach(([column, value]) => { if (value.trim()) params.set(`filter.${column}`, value.trim()); });
        const response = await apiFetch(`${base}/${table}?${params.toString()}`);
        if (!response.ok) throw new Error(`Could not load records (${response.status})`);
        const result: BrowseResponse = await response.json();
        if (!cancelled) setData(result);
      } catch (reason) {
        if (!cancelled) setError(reason instanceof Error ? reason.message : 'Could not load records');
      } finally {
        if (!cancelled) setLoading(false);
      }
    };
    const timer = window.setTimeout(run, search ? 250 : 0);
    return () => { cancelled = true; window.clearTimeout(timer); };
  }, [base, table, page, search, sort, direction, filters]);

  const exportCsv = async () => {
    if (!base || !table) return;
    const params = new URLSearchParams({ search, sort, direction });
    Object.entries(filters).forEach(([column, value]) => { if (value.trim()) params.set(`filter.${column}`, value.trim()); });
    selected.forEach(key => params.append('selected', key));
    setExporting(true); setError('');
    try {
      const response = await apiFetch(`${base}/${table}/export?${params.toString()}`);
      if (!response.ok) throw new Error(`CSV export failed (${response.status})`);
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement('a');
      anchor.href = url; anchor.download = `${table}.csv`;
      document.body.appendChild(anchor); anchor.click(); anchor.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'CSV export failed');
    } finally {
      setExporting(false);
    }
  };

  const rowKey = (row: DataRow) => String(row.row_key);
  const allSelected = Boolean(data?.rows.length) && data!.rows.every(row => selected.includes(rowKey(row)));
  const toggleAll = () => setSelected(allSelected
    ? selected.filter(key => !data!.rows.some(row => rowKey(row) === key))
    : [...new Set([...selected, ...data!.rows.map(rowKey)])]);
  const toggleRow = (key: string) => setSelected(current => current.includes(key) ? current.filter(item => item !== key) : [...current, key]);

  const toggleExpanded = async (row: DataRow) => {
    const key = rowKey(row);
    if (expanded.includes(key)) { setExpanded(current => current.filter(item => item !== key)); return; }
    setExpanded(current => [...current, key]);
    if (related[key] || relatedLoading.includes(key)) return;
    setRelatedLoading(current => [...current, key]);
    setRelatedErrors(current => { const next = { ...current }; delete next[key]; return next; });
    try {
      const path = domain === 'surveillance'
        ? `${base}/isolate/${encodeURIComponent(String(row.record_id))}/${encodeURIComponent(String(row.year))}/related`
        : `${base}/fact_amr/${encodeURIComponent(String(row.fact_id))}/related`;
      const response = await apiFetch(path);
      if (!response.ok) throw new Error(`Could not load related records (${response.status})`);
      const result: RelatedResponse = await response.json();
      setRelated(current => ({ ...current, [key]: result }));
    } catch (reason) {
      setRelatedErrors(current => ({ ...current, [key]: reason instanceof Error ? reason.message : 'Could not load related records' }));
    } finally {
      setRelatedLoading(current => current.filter(item => item !== key));
    }
  };

  const applyFilters = () => { setFilters(filterDraft); setPage(0); setSelected([]); setFilterOpen(false); };
  const clearFilters = () => { setFilters({}); setFilterDraft({}); setPage(0); setSelected([]); setFilterOpen(false); };
  const labelFor = (column: string, index: number) => data?.columnLabels?.[index]
    ?? primaryTable?.columnLabels?.[index]
    ?? column.replaceAll('_', ' ');
  const cell = (value: unknown) => value == null || value === '' ? '-' : String(value);

  return (
    <main className="raw-data-page">
      <header className="raw-data-heading">
        <div>
          <div className="raw-data-eyebrow">DATA EXPLORER</div>
          <h1>Raw Data</h1>
          <p>Browse records and their linked results.</p>
        </div>
      </header>
      <section className="raw-data-panel">
        <Tabs value={domain} onChange={(_, value) => { setDomain(value); setError(''); }} variant="scrollable" scrollButtons="auto" className="raw-domain-tabs">
          <Tab value="surveillance" label="Surveillance" />
          <Tab value="clinical" label="Clinical" />
          <Tab value="genomic" label="Genomic" disabled />
        </Tabs>
        {domain === 'genomic' ? <div className="raw-empty">Genomic data browsing will be available when the Genomic service is ready.</div> : <>
          <div className="raw-primary-heading">
            <div>
              <span className="raw-data-eyebrow">PRIMARY TABLE</span>
              <h2>{primaryTable?.label ?? (domain === 'clinical' ? 'AMR records' : 'Isolates')}</h2>
              <p>{domain === 'clinical' ? 'Culture, patient, organism, antibiotic, and susceptibility records.' : 'Isolates with readable organism, location, and patient attributes.'}</p>
            </div>
            <Chip className={`raw-domain-chip raw-domain-chip-${domain}`} label={domain === 'clinical' ? 'Clinical' : 'Surveillance'} />
          </div>
          <div className="raw-toolbar">
            <TextField className="raw-global-search" size="small" value={search} placeholder="Search across all columns" inputProps={{ 'aria-label': 'Search across all columns' }} onChange={event => { setSearch(event.target.value); setPage(0); setSelected([]); }} />
            <div className="raw-toolbar-actions">
              <Button className="raw-filter-button" variant="outlined" startIcon={<FilterListIcon />} onClick={() => { setFilterDraft(filters); setFilterOpen(true); }}>
                Filters{activeFilterCount ? ` (${activeFilterCount})` : ''}
              </Button>
              <Button className="raw-export-button" variant="contained" startIcon={<DownloadOutlinedIcon />} onClick={exportCsv} disabled={!table || exporting}>
                {exporting ? 'Preparing CSV…' : 'Export CSV'}{selected.length ? ` (${selected.length})` : ''}
              </Button>
            </div>
          </div>
          {activeFilterCount > 0 && <div className="raw-active-filters" aria-label="Applied filters">
            {Object.entries(filters).filter(([, value]) => value.trim()).map(([column, value]) => {
              const index = data?.columns.indexOf(column) ?? -1;
              return <Chip key={column} className="raw-filter-chip" label={`${index >= 0 ? labelFor(column, index) : column}: ${value}`} onDelete={() => setFilters(current => { const next = { ...current }; delete next[column]; return next; })} size="small" />;
            })}
          </div>}
          {error && <div className="raw-error" role="alert">{error}</div>}
          <div className="raw-table-wrap">
            <table className="raw-table">
              <thead><tr>
                <th className="raw-select-column"><input type="checkbox" aria-label="Select page" checked={allSelected} onChange={toggleAll} /></th>
                <th className="raw-expand-column">Related</th>
                {data?.columns.map((column, index) => <th key={column} aria-sort={sort === column ? (direction === 'asc' ? 'ascending' : 'descending') : 'none'}>
                  <button className="raw-sort-button" onClick={() => { setSort(column); setDirection(current => sort === column && current === 'asc' ? 'desc' : 'asc'); }}>
                    {labelFor(column, index)}{sort === column ? (direction === 'asc' ? ' ↑' : ' ↓') : ''}
                  </button>
                </th>)}
              </tr></thead>
              <tbody>
                {loading ? <tr><td colSpan={(data?.columns.length ?? 0) + 2} className="raw-center"><CircularProgress size={25} /></td></tr>
                  : (data?.rows.length ?? 0) === 0 ? <tr><td colSpan={(data?.columns.length ?? 0) + 2} className="raw-center">No matching records</td></tr>
                    : data!.rows.map(row => {
                      const key = rowKey(row);
                      const isExpanded = expanded.includes(key);
                      const detail = related[key];
                      return <React.Fragment key={key}>
                        <tr className={`raw-data-row ${isExpanded ? 'raw-data-row-expanded' : ''}`} onClick={() => void toggleExpanded(row)} onKeyDown={event => { if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); void toggleExpanded(row); } }} tabIndex={0} aria-expanded={isExpanded}>
                          <td onClick={event => event.stopPropagation()}><input type="checkbox" aria-label={`Select row ${key}`} checked={selected.includes(key)} onChange={() => toggleRow(key)} /></td>
                          <td><IconButton size="small" className="raw-expand-button" aria-label={isExpanded ? 'Hide related records' : 'Show related records'}>{isExpanded ? <ExpandLessIcon /> : <ExpandMoreIcon />}</IconButton></td>
                          {data!.columns.map(column => <td key={column} title={cell(row[column])}>{isOrganismField(column) ? <ScientificName value={cell(row[column])} /> : cell(row[column])}</td>)}
                        </tr>
                        {isExpanded && <tr className="raw-related-row"><td colSpan={data!.columns.length + 2}>
                          {relatedLoading.includes(key) ? <div className="raw-related-loading"><CircularProgress size={22} /><span>Loading linked records…</span></div>
                            : relatedErrors[key] ? <div className="raw-error" role="alert">{relatedErrors[key]}</div>
                              : detail?.sections.length ? <div className="raw-related-sections">{detail.sections.map(section => <section className="raw-related-section" key={section.title}>
                                <div className="raw-related-section-heading"><h3>{section.title}</h3><Chip className="raw-count-chip" size="small" label={`${section.rows.length} records`} /></div>
                                {section.rows.length ? <div className="raw-related-table-wrap"><table className="raw-table raw-related-table"><thead><tr>{section.columns.map((column, index) => <th key={column}>{section.columnLabels?.[index] ?? column.replaceAll('_', ' ')}</th>)}</tr></thead>
                                  <tbody>{section.rows.map((child, index) => <tr key={String(child.id ?? child.fact_id ?? child.record_id ?? index)}>{section.columns.map(column => <td key={column} title={cell(child[column])}>{isOrganismField(column) ? <ScientificName value={cell(child[column])} /> : cell(child[column])}</td>)}</tr>)}</tbody></table></div>
                                  : <div className="raw-related-empty">No linked records for this row.</div>}
                              </section>)}</div>
                                : <div className="raw-related-empty">No linked records for this row.</div>}
                        </td></tr>}
                      </React.Fragment>;
                    })}
              </tbody>
            </table>
          </div>
          <footer className="raw-pagination">
            <div className="raw-pagination-summary"><Chip className="raw-count-chip" size="small" label={`${data?.total ?? 0} records`} /><span>{selected.length} selected</span></div>
            <div><Button className="raw-page-button" disabled={page === 0 || loading} onClick={() => setPage(current => current - 1)}>Previous</Button><span>Page {page + 1} of {Math.max(1, Math.ceil((data?.total ?? 0) / PAGE_SIZE))}</span><Button className="raw-page-button" disabled={!data || (page + 1) * PAGE_SIZE >= data.total || loading} onClick={() => setPage(current => current + 1)}>Next</Button></div>
          </footer>
        </>}
      </section>
      <Dialog open={filterOpen} onClose={() => setFilterOpen(false)} fullWidth maxWidth="md" PaperProps={{ className: 'raw-filter-dialog' }}>
        <DialogTitle className="raw-filter-dialog-title"><div><span className="raw-data-eyebrow">REFINE RECORDS</span><h2>Column filters</h2><p>Combine specific column filters with the global search.</p></div><Chip className="raw-count-chip" size="small" label={`${Object.values(filterDraft).filter(value => value.trim()).length} selected`} /></DialogTitle>
        <DialogContent className="raw-filter-dialog-content">
          <div className="raw-filter-grid">{(data?.columns ?? []).map((column, index) => <TextField key={column} size="small" label={labelFor(column, index)} value={filterDraft[column] ?? ''} onChange={event => setFilterDraft(current => ({ ...current, [column]: event.target.value }))} />)}</div>
        </DialogContent>
        <DialogActions className="raw-filter-dialog-actions"><Button className="raw-clear-button" onClick={clearFilters}>Clear all</Button><span className="raw-dialog-actions-spacer" /><Button className="raw-cancel-button" onClick={() => setFilterOpen(false)}>Cancel</Button><Button className="raw-apply-button" variant="contained" onClick={applyFilters}>Apply filters</Button></DialogActions>
      </Dialog>
    </main>
  );
};

export default RawDataPage;
