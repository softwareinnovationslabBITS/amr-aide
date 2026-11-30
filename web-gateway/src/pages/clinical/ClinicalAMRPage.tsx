import { ScientificName, ScientificNameList } from '../../components/common/ScientificName';
// Author: vishrut.bhushan
// Clinical antibiogram matrix page with grouped columns and multi-select filters

import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import {
  Box,
  Button,
  Checkbox,
  CircularProgress,
  FormControl,
  InputLabel,
  ListItemText,
  MenuItem,
  Select,
  TextField,
  Tabs,
  Tab,
  IconButton,
} from '@mui/material';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import ExpandLessIcon from '@mui/icons-material/ExpandLess';
import TableViewIcon from '@mui/icons-material/TableView';
import {
  CartesianGrid,
  Bar,
  BarChart,
  Cell,
  ResponsiveContainer,
  Tooltip as RechartsTooltip,
  XAxis,
  YAxis,
} from 'recharts';
import type { AppDispatch, RootState } from '../../store';
import {
  clearAntibiogramFilters,
  fetchAntibiogramRequest,
  initializeAntibiogramRequest,
} from '../../store/slices/clinicalAntibiogramSlice';
import {
  fetchSummaryRequest,
  initializeSummaryRequest,
} from '../../store/slices/clinicalSummarySlice';
import {
  fetchScatterRequest,
  initializeScatterRequest,
} from '../../store/slices/clinicalScatterSlice';
import type {
  AntibiogramFilterPayload,
  EhrDistributionSummary,
  EhrResistanceSummary,
} from '../../types/clinical';
import './ClinicalAMRPage.css';
import { apiFetch } from '../../utils/apiClient';
import { API_ENDPOINTS } from '../../config/api';
import ExposureComparison from '../../components/dashboard/ExposureComparison';
import DragScrollViewport from '../../components/dashboard/DragScrollViewport';
import RateChartHeader from '../../components/dashboard/RateChartHeader';
import { ROUTES } from '../../config/routes';

const EMPTY_FILTERS: AntibiogramFilterPayload = {
  organisms: [],
  antibiotics: [],
};

const ClinicalAMRPage: React.FC = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch<AppDispatch>();
  const {
    loading,
    error,
    data,
    filters,
    availableOrganisms,
    availableAntibiotics,
  } = useSelector((state: RootState) => state.clinicalAntibiogram);

  const {
    loading: scatterLoading,
    error: scatterError,
    points: scatterPoints,
  } = useSelector((state: RootState) => state.clinicalScatter);

  const {
    loading: summaryLoading,
    error: summaryError,
    wardData,
    ageData,
    wardDistributionData,
    ageDistributionData,
    awareData,
    cultureSourceData,
    mdrData,
  } = useSelector((state: RootState) => state.clinicalSummary);

  const [matrixMinimized, setMatrixMinimized] = useState(false);
  const [scatterMinimized, setScatterMinimized] = useState(false);
  const [summaryMinimized, setSummaryMinimized] = useState(false);
  const [summaryTab, setSummaryTab] = useState(0);
  const [patternKind, setPatternKind] = useState<'top-organisms'|'top-antibiotic-classes'|'class-co-resistance'>('top-organisms');
  const [patternMinCount, setPatternMinCount] = useState(10);
  const [chartMinimums, setChartMinimums] = useState<Record<string, number>>({});
  const chartMinimum = (chart: string) => chartMinimums[chart] ?? 10;
  const setChartMinimum = (chart: string, value: number) => setChartMinimums(previous => ({ ...previous, [chart]: value }));
  const [patternRows, setPatternRows] = useState<Array<Record<string, any>>>([]);
  const [patternLoading, setPatternLoading] = useState(false);
  const [patternError, setPatternError] = useState('');

  const [localFilters, setLocalFilters] = useState<AntibiogramFilterPayload>(EMPTY_FILTERS);
  const [organismSearch, setOrganismSearch] = useState('');
  const [antibioticSearch, setAntibioticSearch] = useState('');
  const [tooltip, setTooltip] = useState<{
    x: number;
    y: number;
    organism: string;
    antibiotic: string;
    pairIsolates: number | string;
    resistant: number | string;
    organismIsolates: number;
    resistanceLabel: string;
  } | null>(null);

  useEffect(() => {
    dispatch(initializeAntibiogramRequest());
  }, [dispatch]);

  useEffect(() => {
    dispatch(initializeSummaryRequest());
  }, [dispatch]);

  useEffect(() => {
    dispatch(initializeScatterRequest());
  }, [dispatch]);

  useEffect(() => {
    setLocalFilters(filters);
  }, [filters]);

  const matrixColumns = useMemo(
    () => data.antibioticClasses.flatMap((group) =>
      group.antibiotics.map((antibiotic) => ({
        className: group.className,
        antibiotic,
      }))),
    [data.antibioticClasses],
  );

  const organismRows = useMemo(
    () => Object.values(data.organismData).sort((a, b) => a.organismName.localeCompare(b.organismName)),
    [data.organismData],
  );

  const organismRowsByFamily = useMemo(() => {
    const grouped = new Map<string, typeof organismRows>();
    organismRows.forEach((row) => {
      const family = row.organismFamily || 'Others';
      const current = grouped.get(family) || [];
      current.push(row);
      grouped.set(family, current);
    });

    return Array.from(grouped.entries())
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([family, rows]) => ({
        family,
        rows: rows.sort((a, b) => a.organismName.localeCompare(b.organismName)),
      }));
  }, [organismRows]);

  const filteredOrganismOptions = useMemo(
    () => availableOrganisms.filter((name) => name.toLowerCase().includes(organismSearch.toLowerCase())),
    [availableOrganisms, organismSearch],
  );

  const filteredAntibioticOptions = useMemo(
    () => availableAntibiotics.filter((name) => name.toLowerCase().includes(antibioticSearch.toLowerCase())),
    [availableAntibiotics, antibioticSearch],
  );

  const formatFilterLabel = (values: string[], allLabel: string) => {
    if (!values || values.length === 0) {
      return allLabel;
    }
    if (values.length === 1) {
      return values[0];
    }
    return `${values.length} selected`;
  };

  const scatterOrganismLabel = useMemo(
    () => formatFilterLabel(filters.organisms, 'All organisms'),
    [filters.organisms],
  );

  const scatterAntibioticLabel = useMemo(
    () => formatFilterLabel(filters.antibiotics, 'All antibiotics'),
    [filters.antibiotics],
  );

  useEffect(() => {
    if (summaryTab !== 4) return;
    const params = new URLSearchParams();
    filters.organisms.forEach(v => params.append('organisms', v));
    filters.antibiotics.forEach(v => params.append('antibiotics', v));
    params.set('minCount',String(patternMinCount)); params.set('limit','10');
    setPatternLoading(true); setPatternError('');
    apiFetch(`${API_ENDPOINTS.CLINICAL}/charts/exploratory/${patternKind}?${params.toString()}`)
      .then(async response => { if(!response.ok) throw new Error(`Chart request failed (${response.status})`); return response.json(); })
      .then(setPatternRows).catch(error=>setPatternError(error.message||'Chart data unavailable'))
      .finally(()=>setPatternLoading(false));
  }, [summaryTab, patternKind, patternMinCount, filters]);

  const handleApply = () => {
    dispatch(fetchAntibiogramRequest(localFilters));
    dispatch(fetchSummaryRequest(localFilters));
    dispatch(fetchScatterRequest(localFilters));
  };

  const handleClear = () => {
    setLocalFilters(EMPTY_FILTERS);
    dispatch(clearAntibiogramFilters());
    dispatch(fetchAntibiogramRequest(EMPTY_FILTERS));
    dispatch(fetchSummaryRequest(EMPTY_FILTERS));
    dispatch(fetchScatterRequest(EMPTY_FILTERS));
  };

  const getValueClass = (value: number | undefined) => {
    if (value === undefined || Number.isNaN(value)) {
      return 'ehr-cell-na';
    }
    if (value < 10) return 'ehr-cell-v-low';
    if (value < 25) return 'ehr-cell-low';
    if (value < 50) return 'ehr-cell-mid';
    if (value < 75) return 'ehr-cell-high';
    return 'ehr-cell-v-high';
  };

  const getPairPercentage = (row: typeof organismRows[number], antibiotic: string) => {
    const stats = row.pairStats?.[antibiotic];
    if (stats && stats.totalTested > 0) {
      return (stats.resistantCount / stats.totalTested) * 100;
    }
    return row.resistancePercentages[antibiotic];
  };

  const buildCellTooltip = (row: typeof organismRows[number], antibiotic: string) => {
    const stats = row.pairStats?.[antibiotic];
    const pct = getPairPercentage(row, antibiotic);
    return {
      organism: row.organismName,
      antibiotic,
      pairIsolates: stats?.totalTested ?? '-',
      resistant: stats?.resistantCount ?? '-',
      organismIsolates: row.totalIsolates,
      resistanceLabel: pct === undefined || Number.isNaN(pct) ? '-' : `${pct.toFixed(1)}%`,
    };
  };

  const renderCellValue = (value: number | undefined) => {
    if (value === undefined || Number.isNaN(value)) {
      return '-';
    }
    return `${value.toFixed(1)}%`;
  };

  const scatterAntibioticPoints = useMemo(
    () => scatterPoints.filter((point) => point.exposureGroup === 'antibiotic'),
    [scatterPoints],
  );

  const scatterOrganismPoints = useMemo(
    () => scatterPoints.filter((point) => point.exposureGroup === 'organism'),
    [scatterPoints],
  );

  const renderSummaryTooltip = ({ active, payload }: any) => {
    if (!active || !payload?.length) {
      return null;
    }
    const entry: EhrResistanceSummary = payload[0].payload;
    const rate = Number.isFinite(entry.resistanceRate) ? `${entry.resistanceRate.toFixed(1)}%` : '-';
    return (
      <div className="ehr-chart-tooltip">
        <div className="ehr-chart-tooltip-title">{entry.category}</div>
        <div>Resistance rate: {rate}</div>
        <div>Total isolates: {entry.totalCount}</div>
        <div>Resistant: {entry.resistantCount}</div>
        <div>Susceptible: {entry.susceptibleCount}</div>
        <div>Intermediate: {entry.intermediateCount}</div>
      </div>
    );
  };

  const renderDistributionTooltip = ({ active, payload }: any) => {
    if (!active || !payload?.length) {
      return null;
    }
    const entry: EhrDistributionSummary = payload[0].payload;
    const pct = Number.isFinite(entry.percentage) ? `${entry.percentage.toFixed(1)}%` : '-';
    return (
      <div className="ehr-chart-tooltip">
        <div className="ehr-chart-tooltip-title">{entry.category}</div>
        <div>Share: {pct}</div>
        <div>Total isolates: {entry.totalCount}</div>
      </div>
    );
  };


  const buildDistributionFromResistance = (items: EhrResistanceSummary[]): EhrDistributionSummary[] => {
    const safeItems = items || [];
    const total = safeItems.reduce((sum, item) => sum + (item.totalCount ?? 0), 0);
    return safeItems.map((item) => ({
      category: item.category,
      totalCount: item.totalCount,
      percentage: total > 0 ? (item.totalCount * 100) / total : 0,
    }));
  };

  const awareDistribution = useMemo(
    () => buildDistributionFromResistance(awareData),
    [awareData],
  );

  const cultureSourceDistribution = useMemo(
    () => buildDistributionFromResistance(cultureSourceData),
    [cultureSourceData],
  );

  const AWARE_COLORS: Record<string, string> = {
    access: '#8686AC',
    watch: '#505081',
    reserve: '#272757',
    unknown: '#8686AC',
    others: '#8686AC',
  };
  const awareColor = (category: string | null | undefined) =>
    AWARE_COLORS[(category || 'unknown').trim().toLowerCase()] || AWARE_COLORS.unknown;


  const hasSummaryData = useMemo(
    () => wardDistributionData.length > 0
      || wardData.length > 0
      || ageDistributionData.length > 0
      || ageData.length > 0
      || awareData.length > 0
      || cultureSourceData.length > 0
      || mdrData.length > 0,
    [
      wardDistributionData,
      wardData,
      ageDistributionData,
      ageData,
      awareData,
      cultureSourceData,
        mdrData,
    ],
  );

  const filterBoxSx = {
    display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap' as const,
    backgroundColor: '#f5f5f9', padding: { xs: '8px 12px', sm: '12px 16px' }, borderRadius: '8px',
    border: '1px solid rgba(134,134,172,0.2)', margin: { xs: 1, sm: 2 },
    columnGap: { xs: 1, sm: 2 },
  };

  const selectSx = {
    minHeight: 40,
    backgroundColor: '#fff',
    borderRadius: '10px',
    minWidth: { xs: 180, sm: 260 },
    maxWidth: { xs: 220, sm: 320 },
    '& .MuiOutlinedInput-notchedOutline': {
      borderColor: 'rgba(134,134,172,0.38)',
    },
    '&:hover .MuiOutlinedInput-notchedOutline': {
      borderColor: '#505081',
    },
    '&.Mui-focused .MuiOutlinedInput-notchedOutline': {
      borderColor: '#505081',
      borderWidth: '1px',
    },
    '& .MuiSelect-select': {
      color: '#272757',
      fontWeight: 500,
      padding: { xs: '8px 6px', sm: '8px 8px' },
      overflow: 'hidden',
      textOverflow: 'ellipsis',
      whiteSpace: 'nowrap',
      maxWidth: '100%',
      paddingRight: '32px',
      fontSize: { xs: '12px', sm: '14px' },
    },
  };

  const menuProps = {
    PaperProps: {
      sx: {
        maxHeight: 320,
        width: 340,
        maxWidth: '90vw',
      },
    },
  };

  const searchInputSx = {
    my: 1,
    mx: 1,
    '& .MuiInputBase-root': {
      fontSize: '0.87rem',
      color: '#272757',
      backgroundColor: '#fff',
      borderRadius: '8px',
    },
  };

  return (
    <div className="ehr-page">
      <div className="ehr-page-heading">
        <div>
          <h1 className="ehr-page-title">Clinical Dashboard</h1>
          <p className="ehr-page-description">
            Hospital electronic health records, clinical antibiograms, exposure trends, and patient encounter insights.
          </p>
        </div>
        <Button className="raw-data-entry" variant="outlined" startIcon={<TableViewIcon />} onClick={() => navigate(`${ROUTES.RAW_DATA}?domain=clinical`)}>
          Browse Data
        </Button>
      </div>

      <div className="ehr-section">
        <div className="ehr-section-body">
          <Box sx={filterBoxSx}>
            <Box sx={{ color: '#505081', fontWeight: 'bold', fontSize: '14px', whiteSpace: 'nowrap' }}>Filter:</Box>

            <FormControl size="small" sx={{ minWidth: { xs: 180, sm: 250 } }}>
              <InputLabel sx={{ fontSize: '14px' }}>Organisms</InputLabel>
              <Select
                multiple
                value={localFilters.organisms}
                label="Organisms"
                renderValue={(selected) => {
                  const values = selected as string[];
                  return values.length <= 2 ? <ScientificNameList values={values} /> : `${values.length} selected`;
                }}
                onChange={(event) => {
                  const value = event.target.value;
                  setLocalFilters((prev) => ({
                    ...prev,
                    organisms: typeof value === 'string' ? value.split(',') : value,
                  }));
                }}
                onOpen={() => setOrganismSearch('')}
                sx={selectSx}
                MenuProps={menuProps}
              >
                <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
                  <TextField
                    placeholder="Search..."
                    size="small"
                    fullWidth
                    value={organismSearch}
                    onChange={(event) => setOrganismSearch(event.target.value)}
                    onClick={(event) => event.stopPropagation()}
                    onKeyDown={(event) => event.stopPropagation()}
                    sx={searchInputSx}
                  />
                </MenuItem>
                {filteredOrganismOptions.map((item) => (
                  <MenuItem key={item} value={item} sx={{ maxWidth: '100%' }}>
                    <Checkbox checked={localFilters.organisms.includes(item)} />
                    <ListItemText
                      primary={<ScientificName value={item} />}
                      primaryTypographyProps={{ noWrap: true, title: item, fontSize: '0.85rem' }}
                    />
                  </MenuItem>
                ))}
              </Select>
            </FormControl>

            <FormControl size="small" sx={{ minWidth: { xs: 180, sm: 250 } }}>
              <InputLabel sx={{ fontSize: '14px' }}>Antibiotics</InputLabel>
              <Select
                multiple
                value={localFilters.antibiotics}
                label="Antibiotics"
                renderValue={(selected) => {
                  const values = selected as string[];
                  return values.length <= 2 ? values.join(', ') : `${values.length} selected`;
                }}
                onChange={(event) => {
                  const value = event.target.value;
                  setLocalFilters((prev) => ({
                    ...prev,
                    antibiotics: typeof value === 'string' ? value.split(',') : value,
                  }));
                }}
                onOpen={() => setAntibioticSearch('')}
                sx={selectSx}
                MenuProps={menuProps}
              >
                <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
                  <TextField
                    placeholder="Search..."
                    size="small"
                    fullWidth
                    value={antibioticSearch}
                    onChange={(event) => setAntibioticSearch(event.target.value)}
                    onClick={(event) => event.stopPropagation()}
                    onKeyDown={(event) => event.stopPropagation()}
                    sx={searchInputSx}
                  />
                </MenuItem>
                {filteredAntibioticOptions.map((item) => (
                  <MenuItem key={item} value={item} sx={{ maxWidth: '100%' }}>
                    <Checkbox checked={localFilters.antibiotics.includes(item)} />
                    <ListItemText
                      primary={item}
                      primaryTypographyProps={{ noWrap: true, title: item, fontSize: '0.85rem' }}
                    />
                  </MenuItem>
                ))}
              </Select>
            </FormControl>

            <Button
              onClick={handleApply}
              variant="contained"
              size="small"
              sx={{
                textTransform: 'none',
                fontSize: { xs: '11px', sm: '13px' },
                fontWeight: 600,
                borderRadius: '999px',
                px: { xs: 1, sm: 2 },
                boxShadow: 'none',
                background: '#505081',
              }}
            >
              Apply
            </Button>

            <Button
              onClick={handleClear}
              variant="outlined"
              size="small"
              sx={{
                textTransform: 'none',
                fontSize: { xs: '11px', sm: '13px' },
                fontWeight: 600,
                borderRadius: '999px',
                px: { xs: 1, sm: 2 },
                color: '#505081',
                borderColor: '#8686AC',
                backgroundColor: 'rgba(134,134,172,0.12)',
              }}
            >
              Clear all
            </Button>
          </Box>
        </div>
      </div>

      <div className="ehr-section">
        <div className="ehr-section-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <div>
            <span className="ehr-section-title">Antibiogram Matrix</span>
            <span className="ehr-section-subtitle" style={{ marginLeft: 12 }}>Rows: Organisms · Columns: Antibiotics grouped by class · Drag to pan</span>
          </div>
          <IconButton
            size="small"
            onClick={() => setMatrixMinimized(!matrixMinimized)}
            sx={{ color: '#505081' }}
            title={matrixMinimized ? 'Expand section' : 'Minimize section'}
          >
            {matrixMinimized ? <ExpandMoreIcon /> : <ExpandLessIcon />}
          </IconButton>
        </div>
        {!matrixMinimized && (
          <div className="ehr-section-body">
          {loading ? (
            <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'center', py: 6 }}>
              <CircularProgress size={28} />
            </Box>
          ) : error ? (
            <div className="ehr-empty">Failed to load antibiogram data: {error}</div>
          ) : organismRows.length === 0 || matrixColumns.length === 0 ? (
            <div className="ehr-empty">No data available for selected filters.</div>
          ) : (
            <>
              <DragScrollViewport onInteract={() => setTooltip(null)} className="ehr-matrix-wrap" label="Antibiogram matrix. Drag to pan; use arrow keys or scrollbars to navigate.">
                <table className="ehr-matrix">
                  <thead>
                    <tr>
                      <th className="ehr-fixed-col ehr-class-head" rowSpan={2}>Organism</th>
                      <th className="ehr-fixed-col-2 ehr-class-head" rowSpan={2}>Isolates</th>
                      {data.antibioticClasses.map((group) => (
                        <th key={group.className} className="ehr-class-head" colSpan={group.antibiotics.length}>
                          {group.className}
                        </th>
                      ))}
                    </tr>
                    <tr>
                      {matrixColumns.map((column) => (
                        <th key={`${column.className}-${column.antibiotic}`} className="ehr-sub-head ehr-abx-label">
                          <span className="ehr-abx-name">{column.antibiotic}</span>
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {organismRowsByFamily.map((group) => (
                      <React.Fragment key={group.family}>
                        <tr className="ehr-family-row">
                          <td className="ehr-fixed-col ehr-family-cell" title={group.family}>
                            <span className="organism-name" style={{ fontWeight: 700 }}>{group.family}</span>
                          </td>
                          <td className="ehr-fixed-col-2 ehr-family-spacer"></td>
                          <td colSpan={matrixColumns.length} className="ehr-family-rest"></td>
                        </tr>
                        {group.rows.map((row) => (
                          <tr key={row.organismName}>
                            <td className="ehr-fixed-col ehr-row-org">
                              <span className="organism-name" title={row.organismName}><ScientificName value={row.organismName} /></span>
                            </td>
                            <td className="ehr-fixed-col-2 ehr-isolates">{row.totalIsolates}</td>
                            {matrixColumns.map((column) => {
                              const value = getPairPercentage(row, column.antibiotic);
                              return (
                                <td
                                  key={`${row.organismName}-${column.antibiotic}`}
                                  className={getValueClass(value)}
                                  onMouseEnter={(event) => {
                                    const details = buildCellTooltip(row, column.antibiotic);
                                    setTooltip({
                                      x: event.clientX,
                                      y: event.clientY,
                                      ...details,
                                    });
                                  }}
                                  onMouseMove={(event) => {
                                    setTooltip((prev) => (prev ? { ...prev, x: event.clientX, y: event.clientY } : null));
                                  }}
                                  onMouseLeave={() => setTooltip(null)}
                                >
                                  {renderCellValue(value)}
                                </td>
                              );
                            })}
                          </tr>
                        ))}
                      </React.Fragment>
                    ))}
                  </tbody>
                </table>
              </DragScrollViewport>

              <div className="ehr-legend">
                <span className="ehr-legend-item"><span className="ehr-legend-box ehr-cell-v-low" />&lt;10%</span>
                <span className="ehr-legend-item"><span className="ehr-legend-box ehr-cell-low" />10-24.9%</span>
                <span className="ehr-legend-item"><span className="ehr-legend-box ehr-cell-mid" />25-49.9%</span>
                <span className="ehr-legend-item"><span className="ehr-legend-box ehr-cell-high" />50-74.9%</span>
                <span className="ehr-legend-item"><span className="ehr-legend-box ehr-cell-v-high" />&gt;=75%</span>
                <span className="ehr-legend-item"><span className="ehr-legend-box ehr-cell-na" />Not tested</span>
              </div>

              <div className="ehr-meta">
                <span>Total isolates (all rows): {data.totalIsolates}</span>
                <span>Organisms shown: {organismRows.length}</span>
                <span>Antibiotics shown: {matrixColumns.length}</span>
              </div>

              {tooltip && (
                <div className="ehr-tooltip" style={{ left: tooltip.x + 12, top: tooltip.y - 28 }}>
                  <div className="ehr-tooltip-title">{tooltip.organism}</div>
                  <div>Antibiotic: {tooltip.antibiotic}</div>
                  <div>Pair isolates: {tooltip.pairIsolates}</div>
                  <div>Resistant: {tooltip.resistant}</div>
                  <div>Organism isolates: {tooltip.organismIsolates}</div>
                  <div>Resistance: {tooltip.resistanceLabel}</div>
                </div>
              )}
            </>
          )}
        </div>
        )}
      </div>

      <div className="ehr-section">
        <div className="ehr-section-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span className="ehr-section-title">Exposure vs Resistance</span>
          <IconButton
            size="small"
            onClick={() => setScatterMinimized(!scatterMinimized)}
            sx={{ color: '#505081' }}
            title={scatterMinimized ? 'Expand section' : 'Minimize section'}
          >
            {scatterMinimized ? <ExpandMoreIcon /> : <ExpandLessIcon />}
          </IconButton>
        </div>
        {!scatterMinimized && (
          <div className="ehr-section-body">
          {scatterLoading ? (
            <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'center', py: 6 }}>
              <CircularProgress size={28} />
            </Box>
          ) : scatterError ? (
            <div className="ehr-empty">Failed to load scatter data: {scatterError}</div>
          ) : scatterPoints.length === 0 ? (
            <div className="ehr-empty">No scatter data available for the selected filters.</div>
          ) : (
            <div className="ehr-scatter-wrap">
              <div className="ehr-pattern-controls">
                <span className="ehr-pattern-chip">{scatterOrganismLabel}</span>
                <span className="ehr-pattern-chip">{scatterAntibioticLabel}</span>
              </div>
              <div className="ehr-chart-pair">
                <ExposureComparison title="Prior antibiotic class exposure" kind="class" points={scatterAntibioticPoints} minimum={chartMinimum('prior-class')} onMinimumChange={value => setChartMinimum('prior-class', value)} />
                <ExposureComparison title="Prior organism genus exposure" kind="genus" points={scatterOrganismPoints} minimum={chartMinimum('prior-genus')} onMinimumChange={value => setChartMinimum('prior-genus', value)} />
              </div>

            </div>
          )}
        </div>
        )}
      </div>

      <div className="ehr-section">
        <div className="ehr-section-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span className="ehr-section-title">Resistance &amp; Distribution Analytics</span>
          <IconButton
            size="small"
            onClick={() => setSummaryMinimized(!summaryMinimized)}
            sx={{ color: '#505081' }}
            title={summaryMinimized ? 'Expand section' : 'Minimize section'}
          >
            {summaryMinimized ? <ExpandMoreIcon /> : <ExpandLessIcon />}
          </IconButton>
        </div>
        {!summaryMinimized && (
          <>
            <Box sx={{ px: { xs: 2, sm: 3 }, pt: 1, borderBottom: '1px solid rgba(134,134,172,0.2)' }}>
              <Tabs
                value={summaryTab}
                onChange={(_, val) => setSummaryTab(val)}
                textColor="primary"
                indicatorColor="primary"
                variant="scrollable"
                scrollButtons="auto"
                sx={{
                  '& .MuiTab-root': {
                    textTransform: 'none',
                    fontWeight: 600,
                    fontSize: '0.86rem',
                    minWidth: 120,
                    color: '#8686AC',
                    '&.Mui-selected': {
                      color: '#505081',
                    },
                  },
                  '& .MuiTabs-indicator': {
                    backgroundColor: '#505081',
                    height: 3,
                    borderRadius: '3px 3px 0 0',
                  },
                }}
              >
                <Tab label="Demographics &amp; Wards" />
                <Tab label="WHO AWaRe Stewardship" />
                <Tab label="Culture Sources" />
                <Tab label="Resistance Breadth" />
                <Tab label="Resistance Patterns" />
              </Tabs>
            </Box>

            <div className="ehr-section-body">
              {summaryLoading ? (
                <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'center', py: 6 }}>
                  <CircularProgress size={28} />
                </Box>
              ) : summaryError ? (
                <div className="ehr-empty">Failed to load summary charts: {summaryError}</div>
              ) : !hasSummaryData ? (
                <div className="ehr-empty">No summary data available for selected filters.</div>
              ) : summaryTab === 0 ? (
                /* Tab 0: Demographics & Wards */
                <div className="ehr-chart-pairs">
                  <div className="ehr-chart-pair">
                    <div className="ehr-chart-card">
                      <div className="ehr-chart-title">Ward Distribution</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={wardDistributionData} layout="vertical" margin={{left: 8, right: 16}}><CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" /><XAxis type="number" stroke="#8686AC"/><YAxis type="category" dataKey="category" width={140} stroke="#8686AC" tick={{fontSize:11}}/><RechartsTooltip content={renderDistributionTooltip} /><Bar dataKey="totalCount" name="totalCount" fill="#505081" radius={[0,4,4,0]} /></BarChart>
                      </ResponsiveContainer>
                    </div>

                    <div className="ehr-chart-card">
                      <div className="ehr-chart-title">Resistance by Ward</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={wardData} barSize={34} barCategoryGap="18%">
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                          <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                          <RechartsTooltip content={renderSummaryTooltip} />
                          <Bar dataKey="resistanceRate" name="Resistance %" fill="#505081" radius={[4, 4, 0, 0]} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                  </div>

                  <div className="ehr-chart-pair">
                    <div className="ehr-chart-card">
                      <div className="ehr-chart-title">Age Group Distribution</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={ageDistributionData} layout="vertical" margin={{left: 8, right: 16}}><CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" /><XAxis type="number" stroke="#8686AC"/><YAxis type="category" dataKey="category" width={140} stroke="#8686AC" tick={{fontSize:11}}/><RechartsTooltip content={renderDistributionTooltip} /><Bar dataKey="totalCount" name="totalCount" fill="#505081" radius={[0,4,4,0]} /></BarChart>
                      </ResponsiveContainer>
                    </div>

                    <div className="ehr-chart-card">
                      <div className="ehr-chart-title">Resistance by Age Group</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={ageData} barSize={34} barCategoryGap="18%">
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                          <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                          <RechartsTooltip content={renderSummaryTooltip} />
                          <Bar dataKey="resistanceRate" name="Resistance %" fill="#505081" radius={[4, 4, 0, 0]} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                  </div>
                </div>
              ) : summaryTab === 1 ? (
                /* Tab 1: WHO AWaRe Stewardship */
                <div>
                  <div className="ehr-chart-pairs">
                    <div className="ehr-chart-pair">
                      <div className="ehr-chart-card">
                        <div className="ehr-chart-title">Hospital AWaRe Classification Distribution</div>
                        <ResponsiveContainer width="100%" height={320}>
                          <BarChart data={awareDistribution} layout="vertical" margin={{left: 8, right: 16}}><CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" /><XAxis type="number" stroke="#8686AC"/><YAxis type="category" dataKey="category" width={140} stroke="#8686AC" tick={{fontSize:11}}/><RechartsTooltip content={renderDistributionTooltip} /><Bar dataKey="totalCount" name="totalCount" radius={[0,4,4,0]}>{awareDistribution.map((entry,idx)=><Cell key={idx} fill={awareColor(entry.category)} />)}</Bar></BarChart>
                        </ResponsiveContainer>
                      </div>

                      <div className="ehr-chart-card">
                        <div className="ehr-chart-title">Resistance Rates by WHO AWaRe Category</div>
                        <ResponsiveContainer width="100%" height={320}>
                          <BarChart data={awareData} barSize={44} barCategoryGap="20%">
                            <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                            <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                            <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                            <RechartsTooltip content={renderSummaryTooltip} />
                            <Bar dataKey="resistanceRate" name="Resistance %" radius={[4, 4, 0, 0]}>
                              {awareData.map((entry, idx) => (
                                <Cell key={idx} fill={awareColor(entry.category)} />
                              ))}
                            </Bar>
                          </BarChart>
                        </ResponsiveContainer>
                      </div>
                    </div>
                  </div>
                </div>
              ) : summaryTab === 2 ? (
                /* Tab 3: Culture Sources */
                <div>
                  <div className="ehr-chart-pairs">
                    <div className="ehr-chart-pair">
                      <div className="ehr-chart-card">
                        <div className="ehr-chart-title">Specimen Source Distribution (Top Sources)</div>
                        <ResponsiveContainer width="100%" height={310}>
                          <BarChart data={(cultureSourceDistribution || []).slice(0, 8)} barSize={34} barCategoryGap="16%">
                            <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                            <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 11 }} />
                            <YAxis type="number" stroke="#8686AC" tick={{ fontSize: 11 }} />
                            <RechartsTooltip content={renderDistributionTooltip} />
                            <Bar dataKey="totalCount" name="Cultures" fill="#505081" radius={[4, 4, 0, 0]} />
                          </BarChart>
                        </ResponsiveContainer>
                      </div>

                      <div className="ehr-chart-card">
                        <div className="ehr-chart-title">Resistance Rates by Culture Source</div>
                        <ResponsiveContainer width="100%" height={310}>
                          <BarChart data={(cultureSourceData || []).slice(0, 8)} barSize={34} barCategoryGap="16%">
                            <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                            <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 11 }} />
                            <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                            <RechartsTooltip content={renderSummaryTooltip} />
                            <Bar dataKey="resistanceRate" name="Resistance %" fill="#505081" radius={[4, 4, 0, 0]} />
                          </BarChart>
                        </ResponsiveContainer>
                      </div>
                    </div>
                  </div>
                </div>
              ) : summaryTab === 3 ? (
                /* Tab 4: Resistance breadth */
                <div>
                  <div className="ehr-chart-card" style={{ maxWidth: 640, margin: '0 auto' }}>
                    <div className="ehr-chart-title">Known Resistant Classes per Culture</div>
                    <p className="ehr-section-subtitle">Distribution of resistant antimicrobial classes observed across patient cultures.</p>
                    <ResponsiveContainer width="100%" height={330}>
                      <BarChart data={mdrData} layout="vertical" margin={{left: 8, right: 16}}><CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" /><XAxis type="number" stroke="#8686AC"/><YAxis type="category" dataKey="category" width={140} stroke="#8686AC" tick={{fontSize:11}}/><RechartsTooltip content={renderDistributionTooltip} /><Bar dataKey="totalCount" name="totalCount" fill="#505081" radius={[0,4,4,0]} /></BarChart>
                    </ResponsiveContainer>
                  </div>
                </div>
              ) : (
                <div className="ehr-patterns">
                  <div className="ehr-pattern-controls">
                    <FormControl size="small"><InputLabel>View</InputLabel><Select value={patternKind} label="View" onChange={e=>setPatternKind(e.target.value as typeof patternKind)}>
                      <MenuItem value="top-organisms">Top organisms</MenuItem><MenuItem value="top-antibiotic-classes">Top antibiotic classes</MenuItem><MenuItem value="class-co-resistance">Class co-resistance</MenuItem>
                    </Select></FormControl><span className="ehr-pattern-chip">Current organism and antibiotic filters apply</span>
                  </div>
                  <RateChartHeader title={patternKind === 'top-organisms' ? 'Top organisms' : patternKind === 'top-antibiotic-classes' ? 'Top antibiotic classes' : 'Class co-resistance'} titleClassName="ehr-chart-title" minimum={patternMinCount} onMinimumChange={setPatternMinCount} minimumLabel={patternKind === 'class-co-resistance' ? 'Minimum cultures' : 'Minimum tests'} />
                  {patternError&&<div className="ehr-empty">{patternError}</div>}
                  {patternLoading?<div className="ehr-empty">Loading chart…</div>:patternKind==='class-co-resistance'?<div className="ehr-pattern-table-wrap"><table className="ehr-pattern-table"><thead><tr><th>Class A</th><th>Class B</th><th>Co-resistant cultures</th><th>Culture pairs</th><th>Rate</th></tr></thead><tbody>{patternRows.map((r,i)=><tr key={i}><td>{r.class_a}</td><td>{r.class_b}</td><td>{r.co_resistant}</td><td>{r.cultures}</td><td>{r.rate}%</td></tr>)}</tbody></table>{!patternRows.length&&<div className="ehr-empty">No class pairs meet the minimum count.</div>}</div>:<div className="ehr-pattern-list">{patternRows.map((r,i)=><div className="ehr-pattern-row" key={i}><strong>{i+1}. {patternKind === 'top-organisms' ? <ScientificName value={r.label} /> : r.label}</strong><span>{r.rate}% resistant</span><small>{r.resistant}/{r.tested} tested resistant</small></div>)}{!patternRows.length&&<div className="ehr-empty">No groups meet the minimum count.</div>}</div>}
                </div>
              )}
            </div>
          </>
        )}
      </div>
    </div>
  );
};

export default ClinicalAMRPage;
