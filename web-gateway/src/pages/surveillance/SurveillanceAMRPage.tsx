import { ScientificName, ScientificNameList } from '../../components/common/ScientificName';
// Author: vishrut.bhushan
// AMR analytics dashboard with interactive choropleth map and chart visualizations

/**
 * Surveillance Analytics Page - single page with map, charts, and dataset info stacked vertically.
 */
import React, { useEffect, useState, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import {
  ComposableMap,
  Geographies,
  Geography,
  ZoomableGroup,
} from 'react-simple-maps';
import { scaleLinear } from 'd3-scale';
import {
  LineChart, Line, BarChart, Bar, Cell,
  XAxis, YAxis, CartesianGrid, Tooltip as RechartsTooltip,
  Legend as RechartsLegend, ResponsiveContainer,
} from 'recharts';
import {
  FormControl, InputLabel, Select, MenuItem, Checkbox, ListItemText,
  Box, Button, CircularProgress, TextField, Tabs, Tab, IconButton,
} from '@mui/material';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import ExpandLessIcon from '@mui/icons-material/ExpandLess';
import AddIcon from '@mui/icons-material/Add';
import RemoveIcon from '@mui/icons-material/Remove';
import TableViewIcon from '@mui/icons-material/TableView';
import type { RootState, AppDispatch } from '../../store';
import type {
  ResistanceFilterPayload,
  ChartFilterPayload,
  DropdownOption,
  CountryResistanceData,
  StateResistanceData,
  CategoryCountData,
  ResistanceCategoryData,
} from '../../types/surveillance';
import { fetchMapDataRequest, fetchStateDataRequest, backToNation } from '../../store/slices/surveillanceMapSlice';
import {
  fetchChartsAntibioticClassesRequest, fetchChartsCountriesRequest,
  applyChartsFiltersRequest, setMetric,
} from '../../store/slices/surveillanceChartsSlice';
import {
  fetchAntibioticClassesRequest,
  fetchPathogenGenusRequest, fetchYearsRequest,
} from '../../store/slices/surveillanceFilterSlice';
import './SurveillanceAMRPage.css';
import { apiFetch } from '../../utils/apiClient';
import { API_ENDPOINTS } from '../../config/api';
import RateChartHeader from '../../components/dashboard/RateChartHeader';
import { ROUTES } from '../../config/routes';

const WORLD_GEO_URL = 'https://cdn.jsdelivr.net/npm/world-atlas@2/countries-110m.json';
const US_GEO_URL = 'https://cdn.jsdelivr.net/npm/us-atlas@3/states-10m.json';

const MAP_FILTER_KEY = 'amr-filters';
const CHART_FILTER_KEY = 'amr-charts-filters';

/* ────────── Filter Component ────────── */

interface MapFilterProps {
  filters: ResistanceFilterPayload;
  onApply: (f: ResistanceFilterPayload) => void;
  onClear: () => void;
  mapLevel: string;
  onBackToNation: () => void;
}

const MapFilter: React.FC<MapFilterProps> = ({ filters: parentFilters, onApply, onClear, mapLevel, onBackToNation }) => {
  const dispatch = useDispatch<AppDispatch>();
  const { antibioticClasses = [], pathogenGenus = [], years = [] } = useSelector(
    (state: RootState) => state.surveillanceFilter,
  );
  const [local, setLocal] = useState<ResistanceFilterPayload>(parentFilters);
  const [pathogenSearch, setPathogenSearch] = useState('');
  const [abSearch, setAbSearch] = useState('');
  const [yearSearch, setYearSearch] = useState('');

  useEffect(() => {
    const saved = localStorage.getItem(MAP_FILTER_KEY);
    if (saved) {
      try {
        const parsed = JSON.parse(saved) as ResistanceFilterPayload;
        setLocal({
          antibioticClasses: parsed.antibioticClasses ?? [],
          pathogenGenus: parsed.pathogenGenus ?? [],
          years: parsed.years ?? [],
          type: parsed.type ?? 'resistance',
        });
      } catch { /* ignore */ }
    }
  }, []);

  useEffect(() => {
    localStorage.setItem(MAP_FILTER_KEY, JSON.stringify(local));
  }, [local]);

  const handleApply = () => onApply(local);
  const handleClear = () => {
    const empty: ResistanceFilterPayload = { antibioticClasses: [], pathogenGenus: [], years: [], type: 'resistance' };
    setLocal(empty);
    localStorage.removeItem(MAP_FILTER_KEY);
    onClear();
  };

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
    minWidth: { xs: 130, sm: 165 },
    maxWidth: { xs: 180, sm: 240 },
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
      paddingRight: '36px !important',
      fontSize: { xs: '12px', sm: '14px' },
    },
  };
  const menuProps = { PaperProps: { sx: { maxHeight: 250 } } };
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
    <Box sx={filterBoxSx}>
      <Box sx={{ color: '#505081', fontWeight: 'bold', fontSize: '14px', whiteSpace: 'nowrap' }}>Filter:</Box>

      {/* Pathogen */}
      <FormControl size="small" sx={{ minWidth: { xs: 130, sm: 165 }, maxWidth: { xs: 180, sm: 240 } }}>
        <InputLabel sx={{ fontSize: '14px' }}>Pathogen Genus</InputLabel>
        <Select multiple value={local.pathogenGenus} label="Pathogen Genus"
          renderValue={(sel) => (sel as string[]).length > 0 ? <ScientificNameList values={sel as string[]} /> : 'Select'}
          onChange={(e) => setLocal((p) => ({ ...p, pathogenGenus: typeof e.target.value === 'string' ? e.target.value.split(',') : e.target.value as string[] }))}
          onOpen={() => { dispatch(fetchPathogenGenusRequest()); setPathogenSearch(''); }}
          sx={selectSx} MenuProps={menuProps}
        >
          <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
            <TextField
              placeholder="Search..."
              size="small"
              fullWidth
              value={pathogenSearch}
              onChange={(e) => setPathogenSearch(e.target.value)}
              onClick={(e) => e.stopPropagation()}
              onKeyDown={(e) => e.stopPropagation()}
              sx={searchInputSx}
            />
          </MenuItem>
          {pathogenGenus.filter((i: DropdownOption) => i.value.toLowerCase().includes(pathogenSearch.toLowerCase())).map((item: DropdownOption) => (
            <MenuItem key={item.key} value={item.value}>
              <Checkbox checked={local.pathogenGenus.includes(item.value)} /><ListItemText primary={<ScientificName value={item.value} />} />
            </MenuItem>
          ))}
        </Select>
      </FormControl>

      {/* Anti-Bacterial */}
      <FormControl size="small" sx={{ minWidth: { xs: 130, sm: 165 }, maxWidth: { xs: 180, sm: 240 } }}>
        <InputLabel sx={{ fontSize: '14px' }}>Antibiotic Class</InputLabel>
        <Select multiple value={local.antibioticClasses} label="Antibiotic Class"
          renderValue={(sel) => (sel as string[]).length > 0 ? (sel as string[]).join(', ') : 'Select'}
          onChange={(e) => setLocal((p) => ({ ...p, antibioticClasses: typeof e.target.value === 'string' ? e.target.value.split(',') : e.target.value as string[] }))}
          onOpen={() => { dispatch(fetchAntibioticClassesRequest()); setAbSearch(''); }}
          sx={selectSx} MenuProps={menuProps}
        >
          <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
            <TextField
              placeholder="Search..."
              size="small"
              fullWidth
              value={abSearch}
              onChange={(e) => setAbSearch(e.target.value)}
              onClick={(e) => e.stopPropagation()}
              onKeyDown={(e) => e.stopPropagation()}
              sx={searchInputSx}
            />
          </MenuItem>
          {antibioticClasses.filter((i: DropdownOption) => i.value.toLowerCase().includes(abSearch.toLowerCase())).map((item: DropdownOption) => (
            <MenuItem key={item.value} value={item.value}>
              <Checkbox checked={local.antibioticClasses.includes(item.value)} /><ListItemText primary={item.value} />
            </MenuItem>
          ))}
        </Select>
      </FormControl>

      {/* Year */}
      <FormControl size="small" sx={{ minWidth: { xs: 110, sm: 130 }, maxWidth: { xs: 140, sm: 160 } }}>
        <InputLabel sx={{ fontSize: '14px' }}>Year</InputLabel>
        <Select multiple value={local.years} label="Year"
          renderValue={(sel) => (sel as string[]).length > 0 ? (sel as string[]).join(', ') : 'Select'}
          onChange={(e) => setLocal((p) => ({ ...p, years: typeof e.target.value === 'string' ? e.target.value.split(',') : e.target.value as string[] }))}
          onOpen={() => { dispatch(fetchYearsRequest()); setYearSearch(''); }}
          sx={selectSx} MenuProps={menuProps}
        >
          <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
            <TextField
              placeholder="Search..."
              size="small"
              fullWidth
              value={yearSearch}
              onChange={(e) => setYearSearch(e.target.value)}
              onClick={(e) => e.stopPropagation()}
              onKeyDown={(e) => e.stopPropagation()}
              sx={searchInputSx}
            />
          </MenuItem>
          {years.filter((i: DropdownOption) => i.value.toLowerCase().includes(yearSearch.toLowerCase())).map((item: DropdownOption) => (
            <MenuItem key={item.key} value={item.value}>
              <Checkbox checked={local.years.includes(item.value)} /><ListItemText primary={item.value} />
            </MenuItem>
          ))}
        </Select>
      </FormControl>

      {/* Type */}
      <FormControl size="small" sx={{ minWidth: { xs: 130, sm: 155 }, maxWidth: { xs: 160, sm: 190 } }}>
        <InputLabel sx={{ fontSize: '14px' }}>Type</InputLabel>
        <Select value={local.type} label="Type"
          onChange={(e) => setLocal((p) => ({ ...p, type: e.target.value as 'resistance' | 'susceptibility' }))}
          sx={{ ...selectSx, minWidth: { xs: 130, sm: 155 }, maxWidth: { xs: 160, sm: 190 }, '& .MuiOutlinedInput-input': { padding: '8px 12px' } }} MenuProps={{ PaperProps: { sx: { maxHeight: 200 } } }}
        >
          <MenuItem value="resistance">Resistance</MenuItem>
          <MenuItem value="susceptibility">Susceptibility</MenuItem>
        </Select>
      </FormControl>

      <Button onClick={handleApply} variant="contained" size="small"
        sx={{ textTransform: 'none', fontSize: { xs: '11px', sm: '13px' }, fontWeight: 600, borderRadius: '999px', px: { xs: 1, sm: 2 }, boxShadow: 'none', background: '#505081' }}>
        Apply
      </Button>
      <Button onClick={handleClear} variant="outlined" size="small"
        sx={{ textTransform: 'none', fontSize: { xs: '11px', sm: '13px' }, fontWeight: 600, borderRadius: '999px', px: { xs: 1, sm: 2 }, color: '#505081', borderColor: '#8686AC', backgroundColor: 'rgba(134,134,172,0.12)' }}>
        Clear all
      </Button>
      {mapLevel === 'states' && (
        <Button onClick={onBackToNation} variant="outlined" size="small"
          sx={{ textTransform: 'none', fontSize: { xs: '11px', sm: '13px' }, fontWeight: 600, borderRadius: '999px', px: { xs: 1, sm: 2 }, color: '#505081', borderColor: '#8686AC', backgroundColor: 'rgba(134,134,172,0.12)' }}>
          Back to Nation
        </Button>
      )}
    </Box>
  );
};

/* ────────── Legend Component ────────── */

const MapLegend: React.FC<{ type: 'resistance' | 'susceptibility' }> = ({ type }) => {
  const gradient = type === 'resistance'
    ? 'linear-gradient(to right, #fee0d2, #fc9272, #de2d26)'
    : 'linear-gradient(to right, #deebf7, #9ecae1, #3182bd)';
  return (
    <div className="amr-legend">
      <span className="amr-legend-title">{type === 'resistance' ? 'Resistance' : 'Susceptibility'} %</span>
      <div>
        <div className="amr-legend-gradient" style={{ background: gradient }} />
        <div className="amr-legend-labels"><span>0%</span><span>50%</span><span>100%</span></div>
      </div>
      <div className="amr-legend-na"><div className="amr-legend-na-box" /><span>No Data</span></div>
    </div>
  );
};

/* ────────── Charts Filter Component ────────── */

const AMRChartsFilter: React.FC = () => {
  const dispatch = useDispatch<AppDispatch>();
  const { antibioticClasses = [], countries = [] } = useSelector((state: RootState) => state.surveillanceCharts);
  const { pathogenGenus = [] } = useSelector((state: RootState) => state.surveillanceFilter);
  const [filters, setFilters] = useState<ChartFilterPayload>({ antibioticClasses: [], pathogenGenus: [], countries: [] });
  const [familySearch, setFamilySearch] = useState('');
  const [pathogenSearch, setPathogenSearch] = useState('');
  const [countrySearch, setCountrySearch] = useState('');

  useEffect(() => {
    dispatch(fetchChartsAntibioticClassesRequest());
    dispatch(fetchChartsCountriesRequest());
    dispatch(fetchPathogenGenusRequest());
  }, [dispatch]);

  useEffect(() => {
    const saved = localStorage.getItem(CHART_FILTER_KEY);
    if (saved) {
      try {
        const parsed = JSON.parse(saved) as ChartFilterPayload;
        setFilters({
          antibioticClasses: parsed.antibioticClasses ?? [],
          pathogenGenus: parsed.pathogenGenus ?? [],
          countries: parsed.countries ?? [],
        });
      } catch { /* noop */ }
    }
  }, []);

  useEffect(() => {
    localStorage.setItem(CHART_FILTER_KEY, JSON.stringify(filters));
  }, [filters]);

  const getCountryLabel = (iso3: string) => {
    const m = countries.find((c: DropdownOption) => c.key === iso3);
    return m ? m.value : iso3;
  };

  const handleApply = () => dispatch(applyChartsFiltersRequest(filters));
  const handleClear = () => {
    localStorage.removeItem(CHART_FILTER_KEY);
    const empty: ChartFilterPayload = { antibioticClasses: [], pathogenGenus: [], countries: [] };
    setFilters(empty);
    dispatch(applyChartsFiltersRequest(empty));
  };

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
    minWidth: { xs: 130, sm: 165 },
    maxWidth: { xs: 180, sm: 240 },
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
      paddingRight: '36px !important',
      fontSize: { xs: '12px', sm: '14px' },
    },
  };
  const menuProps = { PaperProps: { sx: { maxHeight: 250 } } };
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
    <Box sx={filterBoxSx}>
      <Box sx={{ color: '#505081', fontWeight: 'bold', fontSize: '14px', whiteSpace: 'nowrap' }}>Filter:</Box>
      <FormControl size="small" sx={{ minWidth: 180, maxWidth: 220 }}>
        <InputLabel sx={{ fontSize: '14px' }}>Antibiotic Class</InputLabel>
        <Select multiple value={filters.antibioticClasses} label="Antibiotic Class"
          renderValue={(sel) => (sel as string[]).length <= 2 ? (sel as string[]).join(', ') : `${(sel as string[]).length} selected`}
          onChange={(e) => setFilters((p) => ({ ...p, antibioticClasses: typeof e.target.value === 'string' ? e.target.value.split(',') : e.target.value as string[] }))}
          onOpen={() => setFamilySearch('')} sx={selectSx} MenuProps={menuProps}
        >
          <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
            <TextField
              placeholder="Search..."
              size="small"
              fullWidth
              value={familySearch}
              onChange={(e) => setFamilySearch(e.target.value)}
              onClick={(e) => e.stopPropagation()}
              onKeyDown={(e) => e.stopPropagation()}
              sx={searchInputSx}
            />
          </MenuItem>
          {antibioticClasses.filter((i: DropdownOption) => i.value.toLowerCase().includes(familySearch.toLowerCase())).map((item: DropdownOption) => (
            <MenuItem key={item.value} value={item.value}>
              <Checkbox checked={filters.antibioticClasses.includes(item.value)} /><ListItemText primary={item.value} />
            </MenuItem>
          ))}
        </Select>
      </FormControl>
      <FormControl size="small" sx={{ minWidth: 180, maxWidth: 220 }}>
        <InputLabel sx={{ fontSize: '14px' }}>Pathogen Genus</InputLabel>
        <Select multiple value={filters.pathogenGenus} label="Pathogen Genus"
          renderValue={(sel) => (sel as string[]).length <= 2 ? <ScientificNameList values={sel as string[]} /> : `${(sel as string[]).length} selected`}
          onChange={(e) => setFilters((p) => ({ ...p, pathogenGenus: typeof e.target.value === 'string' ? e.target.value.split(',') : e.target.value as string[] }))}
          onOpen={() => { dispatch(fetchPathogenGenusRequest()); setPathogenSearch(''); }} sx={selectSx} MenuProps={menuProps}
        >
          <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
            <TextField
              placeholder="Search..."
              size="small"
              fullWidth
              value={pathogenSearch}
              onChange={(e) => setPathogenSearch(e.target.value)}
              onClick={(e) => e.stopPropagation()}
              onKeyDown={(e) => e.stopPropagation()}
              sx={searchInputSx}
            />
          </MenuItem>
          {pathogenGenus.filter((i: DropdownOption) => i.value.toLowerCase().includes(pathogenSearch.toLowerCase())).map((item: DropdownOption) => (
            <MenuItem key={item.key} value={item.value}>
              <Checkbox checked={filters.pathogenGenus.includes(item.value)} /><ListItemText primary={<ScientificName value={item.value} />} />
            </MenuItem>
          ))}
        </Select>
      </FormControl>
      <FormControl size="small" sx={{ minWidth: 180, maxWidth: 220 }}>
        <InputLabel sx={{ fontSize: '14px' }}>Country</InputLabel>
        <Select multiple value={filters.countries} label="Country"
          renderValue={(sel) => (sel as string[]).length <= 2 ? (sel as string[]).map(getCountryLabel).join(', ') : `${(sel as string[]).length} selected`}
          onChange={(e) => setFilters((p) => ({ ...p, countries: typeof e.target.value === 'string' ? e.target.value.split(',') : e.target.value as string[] }))}
          onOpen={() => setCountrySearch('')} sx={selectSx} MenuProps={menuProps}
        >
          <MenuItem disableRipple disableTouchRipple sx={{ py: 0.5, cursor: 'default' }}>
            <TextField
              placeholder="Search..."
              size="small"
              fullWidth
              value={countrySearch}
              onChange={(e) => setCountrySearch(e.target.value)}
              onClick={(e) => e.stopPropagation()}
              onKeyDown={(e) => e.stopPropagation()}
              sx={searchInputSx}
            />
          </MenuItem>
          {countries.filter((i: DropdownOption) => i.value.toLowerCase().includes(countrySearch.toLowerCase())).map((item: DropdownOption) => (
            <MenuItem key={item.key} value={item.key}>
              <Checkbox checked={filters.countries.includes(item.key)} /><ListItemText primary={item.value} />
            </MenuItem>
          ))}
        </Select>
      </FormControl>
      <Button onClick={handleApply} variant="contained" size="small"
        sx={{ textTransform: 'none', fontSize: '13px', fontWeight: 600, borderRadius: '999px', px: 2, boxShadow: 'none', background: '#505081' }}>
        Apply
      </Button>
      <Button onClick={handleClear} variant="outlined" size="small"
        sx={{ textTransform: 'none', fontSize: '13px', fontWeight: 600, borderRadius: '999px', px: 2, color: '#505081', borderColor: '#8686AC', backgroundColor: 'rgba(134,134,172,0.12)' }}>
        Clear all
      </Button>
    </Box>
  );
};

/** Surveillance analytics dashboard with interactive map and chart visualizations. */
const SurveillanceAMRPage: React.FC = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch<AppDispatch>();
  const { countryData, stateData, mapLevel, loading: mapLoading, error: mapError, filters: mapFilters } = useSelector((s: RootState) => s.surveillanceMap);
  const {
    trendData,
    sourceData,
    ageData,
    patientTypeData,
    sourceResistanceData,
    ageResistanceData,
    awareData,
    filters: chartFilters,
    metric,
    loading: chartsLoading,
  } = useSelector((s: RootState) => s.surveillanceCharts);

  type MapPosition = { coordinates: [number, number]; zoom: number };
  const [mapPositions, setMapPositions] = useState<Record<'countries' | 'states', MapPosition>>({
    countries: { coordinates: [0, 0], zoom: 1 },
    states: { coordinates: [-96, 38], zoom: 1 },
  });
  const mapPosition = mapPositions[mapLevel];
  const setMapPosition = (update: MapPosition | ((position: MapPosition) => MapPosition)) => {
    setMapPositions(previous => ({
      ...previous,
      [mapLevel]: typeof update === 'function' ? update(previous[mapLevel]) : update,
    }));
  };
  const [mapMinimized, setMapMinimized] = useState(false);
  const [chartsMinimized, setChartsMinimized] = useState(false);
  const [activeTab, setActiveTab] = useState(0);
  const [patternView, setPatternView] = useState<'top-pathogens'|'top-antibiotics'|'pathogen-class-heatmap'|'high-resistance-pairs'>('top-pathogens');
  const [patternThreshold, setPatternThreshold] = useState(90);
  const [patternMinCount, setPatternMinCount] = useState(10);
  const [patternRows, setPatternRows] = useState<Array<Record<string, any>>>([]);
  const [patternLoading, setPatternLoading] = useState(false);
  const [patternError, setPatternError] = useState('');

  const [tooltip, setTooltip] = useState<{
    x: number;
    y: number;
    name: string;
    resistanceLabel: string;
    totalPairs: number;
    resistantCount: number;
    intermediateCount: number;
    susceptibleCount: number;
  } | null>(null);

  // Initial data load
  useEffect(() => {
    dispatch(fetchMapDataRequest({ antibioticClasses: [], pathogenGenus: [], years: [], type: 'resistance' }));
    dispatch(applyChartsFiltersRequest({ antibioticClasses: [], pathogenGenus: [], countries: [] }));
  }, [dispatch]);

  useEffect(() => {
    if (activeTab !== 2) return;
    const params = new URLSearchParams();
    chartFilters.antibioticClasses.forEach(v => params.append('antibioticClasses', v));
    chartFilters.pathogenGenus.forEach(v => params.append('pathogenGenus', v));
    chartFilters.countries.forEach(v => params.append('countries', v));
    params.set('threshold', String(patternThreshold)); params.set('minCount', String(patternMinCount)); params.set('limit', '10');
    setPatternLoading(true); setPatternError('');
    apiFetch(`${API_ENDPOINTS.SURVEILLANCE}/charts/exploratory/${patternView}?${params.toString()}`)
      .then(async response => { if (!response.ok) throw new Error(`Chart request failed (${response.status})`); return response.json(); })
      .then(setPatternRows).catch(error => setPatternError(error.message || 'Chart data unavailable'))
      .finally(() => setPatternLoading(false));
  }, [activeTab, patternView, patternThreshold, patternMinCount, chartFilters]);

  const colorScale = useCallback((value: number | null) => {
    if (value == null) return '#ddd';
    const isResistance = mapFilters.type === 'resistance';
    const scale = scaleLinear<string>()
      .domain([0, 50, 100])
      .range(isResistance ? ['#fee0d2', '#fc9272', '#de2d26'] : ['#deebf7', '#9ecae1', '#3182bd']);
    return scale(value);
  }, [mapFilters.type]);

  const handleCountryClick = useCallback((geo: any) => {
    const name: string = geo.properties.name || '';
    if (name === 'United States of America' || name === 'United States') {
      dispatch(fetchStateDataRequest(mapFilters));
    }
  }, [dispatch, mapFilters]);

  const handleApplyMapFilter = useCallback((f: ResistanceFilterPayload) => {
    if (mapLevel === 'states') {
      dispatch(fetchStateDataRequest(f));
    } else {
      dispatch(fetchMapDataRequest(f));
    }
  }, [dispatch, mapLevel]);

  const handleClearMapFilter = useCallback(() => {
    const empty: ResistanceFilterPayload = { antibioticClasses: [], pathogenGenus: [], years: [], type: 'resistance' };
    if (mapLevel === 'states') {
      dispatch(fetchStateDataRequest(empty));
    } else {
      dispatch(fetchMapDataRequest(empty));
    }
  }, [dispatch, mapLevel]);

  const handleBackToNation = useCallback(() => {
    dispatch(backToNation());
    dispatch(fetchMapDataRequest(mapFilters));
  }, [dispatch, mapFilters]);

  const metricKey = metric === 'resistance' ? 'resistanceRate' : 'susceptibilityRate';
  const metricLabel = metric === 'resistance' ? 'Resistance %' : 'Susceptibility %';
  const metricColor = metric === 'resistance' ? '#505081' : '#8686AC';


  const renderCategoryTooltip = ({ active, payload }: any) => {
    if (!active || !payload || payload.length === 0) return null;
    const data = payload[0].payload as ResistanceCategoryData;
    const value = metric === 'resistance' ? data.resistanceRate : data.susceptibilityRate;
    return (
      <div className="amr-chart-tooltip">
        <div className="amr-chart-tooltip-title">{data.category}</div>
        <div>{metricLabel}: {Number.isFinite(value) ? `${value.toFixed(1)}%` : '-'}</div>
        <div>Total samples: {data.totalSamples}</div>
        <div>Resistant: {data.resistantCount}</div>
        <div>Susceptible: {data.susceptibleCount}</div>
      </div>
    );
  };

  const buildDistributionData = (items: ResistanceCategoryData[]): CategoryCountData[] => {
    const safeItems = items || [];
    const total = safeItems.reduce((sum, item) => sum + (item.totalSamples ?? 0), 0);
    return safeItems.map((item) => ({
      category: item.category,
      count: item.totalSamples,
      percentage: total > 0 ? (item.totalSamples * 100) / total : 0,
    }));
  };

  const patientTypeDistributionData = React.useMemo(
    () => buildDistributionData(patientTypeData),
    [patientTypeData],
  );

  const awareDistributionData = React.useMemo(
    () => buildDistributionData(awareData),
    [awareData],
  );

  const AWARE_COLORS: Record<string, string> = {
    Access: '#8686AC',
    Watch: '#505081',
    Reserve: '#272757',
    Unknown: '#8686AC',
    Others: '#8686AC',
  };

  type MapEntry = CountryResistanceData | StateResistanceData;

  const dataLookup: Map<string, MapEntry> = mapLevel === 'countries'
    ? new Map<string, MapEntry>(countryData.map((d): [string, MapEntry] => [d.countryCode, d]))
    : new Map<string, MapEntry>(stateData.map((d): [string, MapEntry] => [d.stateCode, d]));

  // world-atlas@2 uses numeric geo.id (e.g. 56 for Belgium), not ISO alpha-3,
  // and geo.properties.ISO_A3 does not exist in that dataset.
  // Build a normalised name-based fallback so every country resolves correctly.
  const normGeoName = (s: string) => s.toLowerCase().replace(/[.,'"()]/g, '').trim();
  const dataLookupByName = new Map<string, CountryResistanceData>(
    countryData.map((d): [string, CountryResistanceData] => [normGeoName(d.countryName), d]),
  );
  const stateLookupByName = new Map<string, StateResistanceData>(
    stateData.map((d): [string, StateResistanceData] => [normGeoName(d.stateName), d]),
  );
  const countryNameEntries: Array<[string, CountryResistanceData]> = Array.from(dataLookupByName.entries());

  return (
    <div className="amr-page">
      <div className="amr-page-heading">
        <div>
          <h1 className="amr-page-title">Surveillance</h1>
          <p className="amr-page-description">Population-level in-vitro AST surveillance data analysis and visualization</p>
        </div>
        <Button className="raw-data-entry" variant="outlined" startIcon={<TableViewIcon />} onClick={() => navigate(`${ROUTES.RAW_DATA}?domain=surveillance`)}>
          Browse Data
        </Button>
      </div>

      {/* ── Map Section ── */}
      <div className="amr-section">
        <div className="amr-section-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span className="amr-section-title">
            {mapLevel === 'countries' ? 'World Resistance Map' : 'United States - State View'}
          </span>
          <IconButton
            size="small"
            onClick={() => setMapMinimized(!mapMinimized)}
            sx={{ color: '#505081' }}
            title={mapMinimized ? 'Expand section' : 'Minimize section'}
          >
            {mapMinimized ? <ExpandMoreIcon /> : <ExpandLessIcon />}
          </IconButton>
        </div>
        {!mapMinimized && (
          <>
            <MapFilter filters={mapFilters} onApply={handleApplyMapFilter} onClear={handleClearMapFilter}
              mapLevel={mapLevel} onBackToNation={handleBackToNation} />
            <div className="amr-section-body">
              {mapLoading ? (
                <div className="amr-map-loading"><CircularProgress sx={{ color: '#505081' }} /></div>
              ) : mapError ? (
                <Box role="alert" sx={{ p: 2, color: '#505081', backgroundColor: '#f5f5f9', border: '1px solid #e0e0eb', borderRadius: 2 }}>
                  Unable to load map data. Please try again.
                  <Button onClick={() => handleApplyMapFilter(mapFilters)} sx={{ ml: 1, color: '#272757', textTransform: 'none' }}>Retry</Button>
                </Box>
              ) : (
                <div className="amr-map-wrapper">
                  <div className="amr-map-zoom-controls" aria-label="Map zoom controls">
                    <IconButton size="small" aria-label="Zoom in" disabled={mapPosition.zoom >= 4} onClick={() => setMapPosition(position => ({ ...position, zoom: Math.min(4, position.zoom * 1.4) }))}><AddIcon fontSize="small" /></IconButton>
                    <IconButton size="small" aria-label="Zoom out" disabled={mapPosition.zoom <= 0.5} onClick={() => setMapPosition(position => ({ ...position, zoom: Math.max(0.5, position.zoom / 1.4) }))}><RemoveIcon fontSize="small" /></IconButton>
                  </div>
                  <ComposableMap key={mapLevel} preserveAspectRatio="xMidYMid slice"
                    projection={mapLevel === 'countries' ? 'geoMercator' : 'geoAlbersUsa'}
                    projectionConfig={mapLevel === 'countries' ? { scale: 150, center: [0, 20] } : { scale: 1000 }}
                    width={960}
                    height={420}
                  >
                    <ZoomableGroup center={mapPosition.coordinates} zoom={mapPosition.zoom} minZoom={0.5} maxZoom={4} onMoveEnd={position => {
                      if (Array.isArray(position.coordinates) && position.coordinates.length === 2 && position.coordinates.every(Number.isFinite) && Number.isFinite(position.zoom)) {
                        setMapPosition({ coordinates: position.coordinates as [number, number], zoom: position.zoom });
                      }
                    }} filterZoomEvent={(event: Event) => event.type !== 'wheel' && event.type !== 'dblclick'}>
                      <Geographies geography={mapLevel === 'countries' ? WORLD_GEO_URL : US_GEO_URL}>
                        {({ geographies }: { geographies: any[] }) =>
                          geographies.map((geo: any) => {
                            const id = mapLevel === 'countries'
                              ? geo.id || geo.properties.ISO_A3
                              : geo.id;
                            const geoNorm = normGeoName(geo.properties?.name || '');
                            let entry: MapEntry | undefined = dataLookup.get(String(id));
                            if (!entry && mapLevel === 'countries') {
                              entry = dataLookupByName.get(geoNorm);
                              if (!entry) {
                                for (const [key, val] of countryNameEntries) {
                                  if (geoNorm.includes(key) || key.includes(geoNorm)) {
                                    entry = val;
                                    break;
                                  }
                                }
                              }
                            } else if (!entry && mapLevel === 'states') {
                              entry = stateLookupByName.get(geoNorm);
                            }
                            const pct = entry?.resistancePercentage ?? null;
                            const name = mapLevel === 'countries'
                              ? ((entry as CountryResistanceData | undefined)?.countryName || geo.properties.name)
                              : ((entry as StateResistanceData | undefined)?.stateName || geo.properties.name);
                            return (
                              <Geography
                                key={geo.rsmKey}
                                geography={geo}
                                fill={colorScale(pct)}
                                stroke="#f2f2fb"
                                strokeWidth={0.7}
                                style={{
                                  default: {
                                    outline: 'none',
                                    stroke: '#f2f2fb',
                                    strokeWidth: 0.7,
                                    strokeLinejoin: 'round',
                                    vectorEffect: 'non-scaling-stroke',
                                  },
                                  hover: {
                                    outline: 'none',
                                    opacity: 0.9,
                                    stroke: '#1f2147',
                                    strokeWidth: 1.2,
                                    strokeLinejoin: 'round',
                                    vectorEffect: 'non-scaling-stroke',
                                  },
                                  pressed: {
                                    outline: 'none',
                                    stroke: '#1f2147',
                                    strokeWidth: 1.2,
                                    strokeLinejoin: 'round',
                                    vectorEffect: 'non-scaling-stroke',
                                  },
                                }}
                                onClick={() => mapLevel === 'countries' && handleCountryClick(geo)}
                                onMouseEnter={(e: React.MouseEvent) => {
                                  const resistanceLabel = pct != null ? `${pct.toFixed(1)}%` : 'No data';
                                  setTooltip({
                                    x: e.clientX,
                                    y: e.clientY,
                                    name,
                                    resistanceLabel,
                                    totalPairs: entry?.totalPairs ?? 0,
                                    resistantCount: entry?.resistantCount ?? 0,
                                    intermediateCount: entry?.intermediateCount ?? 0,
                                    susceptibleCount: entry?.susceptibleCount ?? 0,
                                  });
                                }}
                                onMouseMove={(e: React.MouseEvent) => {
                                  setTooltip((prev) => prev ? { ...prev, x: e.clientX, y: e.clientY } : null);
                                }}
                                onMouseLeave={() => setTooltip(null)}
                              />
                            );
                          })
                        }
                      </Geographies>
                    </ZoomableGroup>
                  </ComposableMap>
                  {tooltip && (
                    <div className="amr-tooltip" style={{ left: tooltip.x + 12, top: tooltip.y - 28 }}>
                      <div className="amr-tooltip-title">{tooltip.name}</div>
                      <div>{mapFilters.type === 'resistance' ? 'Resistance' : 'Susceptibility'}: {tooltip.resistanceLabel}</div>
                      <div>Total pairs: {tooltip.totalPairs}</div>
                      <div>Resistant: {tooltip.resistantCount}</div>
                      <div>Intermediate: {tooltip.intermediateCount}</div>
                      <div>Susceptible: {tooltip.susceptibleCount}</div>
                    </div>
                  )}
                </div>
              )}
              <MapLegend type={mapFilters.type} />
            </div>
          </>
        )}
      </div>

      {/* ── Charts Section ── */}
      <div className="amr-section">
        <div className="amr-section-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span className="amr-section-title">Charts &amp; Analytics</span>
          <IconButton
            size="small"
            onClick={() => setChartsMinimized(!chartsMinimized)}
            sx={{ color: '#505081' }}
            title={chartsMinimized ? 'Expand section' : 'Minimize section'}
          >
            {chartsMinimized ? <ExpandMoreIcon /> : <ExpandLessIcon />}
          </IconButton>
        </div>
        {!chartsMinimized && (
          <>
            <AMRChartsFilter />

            <Box sx={{ px: { xs: 2, sm: 3 }, pt: 1, borderBottom: '1px solid rgba(134,134,172,0.2)' }}>
              <Tabs
                value={activeTab}
                onChange={(_, val) => setActiveTab(val)}
                textColor="primary"
                indicatorColor="primary"
                sx={{
                  '& .MuiTab-root': {
                    textTransform: 'none',
                    fontWeight: 600,
                    fontSize: '0.88rem',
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
                <Tab label="Epidemiological Trends" />
                <Tab label="WHO AWaRe Stewardship" />
                <Tab label="Resistance Patterns" />
              </Tabs>
            </Box>

            <div className="amr-section-body">
              {chartsLoading ? (
                <div className="amr-map-loading"><CircularProgress sx={{ color: '#505081' }} /></div>
              ) : activeTab === 0 ? (
                <div className="amr-charts-grid">
                  {/* Trend Line Chart */}
                  <div className="amr-chart-card amr-chart-wide">
                    <div className="amr-chart-title">Resistance / Susceptibility Trend Over Time</div>
                    <div className="amr-metric-toggle">
                      <button className={`amr-metric-btn ${metric === 'resistance' ? 'active' : ''}`}
                        onClick={() => dispatch(setMetric('resistance'))}>Resistance</button>
                      <button className={`amr-metric-btn ${metric === 'susceptibility' ? 'active' : ''}`}
                        onClick={() => dispatch(setMetric('susceptibility'))}>Susceptibility</button>
                    </div>
                    <ResponsiveContainer width="100%" height={300}>
                      <LineChart data={trendData}>
                        <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                        <XAxis dataKey="year" stroke="#8686AC" />
                        <YAxis stroke="#8686AC" domain={[0, 100]} />
                        <RechartsTooltip />
                        <RechartsLegend />
                        {metric === 'resistance' ? (
                          <Line type="monotone" dataKey="resistanceRate" name="Resistance %" stroke="#272757" strokeWidth={2.5} dot={{ r: 3 }} />
                        ) : (
                          <Line type="monotone" dataKey="susceptibilityRate" name="Susceptibility %" stroke="#505081" strokeWidth={2.5} dot={{ r: 3 }} />
                        )}
                      </LineChart>
                    </ResponsiveContainer>
                  </div>

                  <div className="amr-chart-pair">
                    <div className="amr-chart-card">
                      <div className="amr-chart-title">Patient Type Distribution</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={patientTypeDistributionData} layout="vertical" margin={{left: 8, right: 16}}><CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" /><XAxis type="number" stroke="#8686AC"/><YAxis type="category" dataKey="category" width={140} stroke="#8686AC" tick={{fontSize:11}}/><RechartsTooltip /><Bar dataKey="count" name="count" fill="#505081" radius={[0,4,4,0]} /></BarChart>
                      </ResponsiveContainer>
                    </div>

                    <div className="amr-chart-card">
                      <div className="amr-chart-title">Resistance by Patient Type</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={patientTypeData} barSize={34} barCategoryGap="18%">
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                          <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                          <RechartsTooltip content={renderCategoryTooltip} />
                          <Bar dataKey={metricKey} name={metricLabel} fill={metricColor} radius={[0, 4, 4, 0]} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                  </div>

                  <div className="amr-chart-pair">
                    <div className="amr-chart-card">
                      <div className="amr-chart-title">Source Distribution (Top 10)</div>
                      <ResponsiveContainer width="100%" height={300}>
                        <BarChart data={sourceData} barSize={34} barCategoryGap="18%">
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                          <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <YAxis type="number" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <RechartsTooltip />
                          <Bar dataKey="count" name="Count" fill="#505081" radius={[0, 4, 4, 0]} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>

                    <div className="amr-chart-card">
                      <div className="amr-chart-title">Source Resistance Rates (Top 10)</div>
                      <ResponsiveContainer width="100%" height={300}>
                        <BarChart data={sourceResistanceData} barSize={34} barCategoryGap="18%">
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                          <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                          <RechartsTooltip content={renderCategoryTooltip} />
                          <Bar dataKey={metricKey} name={metricLabel} fill={metricColor} radius={[0, 4, 4, 0]} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                  </div>

                  <div className="amr-chart-pair">
                    <div className="amr-chart-card">
                      <div className="amr-chart-title">Age Group Distribution</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={ageData} layout="vertical" margin={{left: 8, right: 16}}><CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" /><XAxis type="number" stroke="#8686AC"/><YAxis type="category" dataKey="category" width={140} stroke="#8686AC" tick={{fontSize:11}}/><RechartsTooltip /><Bar dataKey="count" name="count" fill="#505081" radius={[0,4,4,0]} /></BarChart>
                      </ResponsiveContainer>
                    </div>

                    <div className="amr-chart-card">
                      <div className="amr-chart-title">Age Group Resistance Rates</div>
                      <ResponsiveContainer width="100%" height={310}>
                        <BarChart data={ageResistanceData} barSize={34} barCategoryGap="18%">
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                          <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                          <RechartsTooltip content={renderCategoryTooltip} />
                          <Bar dataKey={metricKey} name={metricLabel} fill={metricColor} radius={[0, 4, 4, 0]} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                  </div>
                </div>
              ) : activeTab === 1 ? (
                /* WHO AWaRe Stewardship Tab */
                <div>
                  <div className="amr-chart-pair">
                    <div className="amr-chart-card">
                      <div className="amr-chart-title">WHO AWaRe Group Distribution</div>
                      <ResponsiveContainer width="100%" height={320}>
                        <BarChart data={awareDistributionData} layout="vertical" margin={{left: 8, right: 16}}><CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" /><XAxis type="number" stroke="#8686AC"/><YAxis type="category" dataKey="category" width={140} stroke="#8686AC" tick={{fontSize:11}}/><Bar dataKey="count" name="count" fill="#505081" radius={[0,4,4,0]} /></BarChart>
                      </ResponsiveContainer>
                    </div>

                    <div className="amr-chart-card">
                      <div className="amr-chart-title">Resistance Rates by WHO AWaRe Group</div>
                      <ResponsiveContainer width="100%" height={320}>
                        <BarChart data={awareData} barSize={44} barCategoryGap="20%">
                          <CartesianGrid strokeDasharray="3 3" stroke="rgba(134,134,172,0.2)" />
                          <XAxis dataKey="category" type="category" stroke="#8686AC" tick={{ fontSize: 12 }} />
                          <YAxis type="number" stroke="#8686AC" domain={[0, 100]} tickFormatter={(v) => `${v}%`} />
                          <RechartsTooltip content={renderCategoryTooltip} />
                          <Bar dataKey="resistanceRate" name="Resistance %" radius={[4, 4, 0, 0]}>
                            {(awareData || []).map((entry, idx) => (
                              <Cell key={idx} fill={AWARE_COLORS[entry.category] || metricColor} />
                            ))}
                          </Bar>
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                  </div>
                </div>
              ) : (
                <div className="amr-patterns">
                  <div className="amr-pattern-controls">
                    <FormControl size="small"><InputLabel>View</InputLabel><Select value={patternView} label="View" onChange={e=>setPatternView(e.target.value as typeof patternView)}>
                      <MenuItem value="top-pathogens">Top organisms</MenuItem><MenuItem value="top-antibiotics">Top antibiotics</MenuItem><MenuItem value="pathogen-class-heatmap">Organism × antibiotic class</MenuItem><MenuItem value="high-resistance-pairs">High-resistance pairs</MenuItem>
                    </Select></FormControl>
                    {patternView==='high-resistance-pairs' && <FormControl size="small"><InputLabel>Threshold</InputLabel><Select value={patternThreshold} label="Threshold" onChange={e=>setPatternThreshold(Number(e.target.value))}><MenuItem value={80}>≥80%</MenuItem><MenuItem value={90}>≥90%</MenuItem><MenuItem value={95}>≥95%</MenuItem></Select></FormControl>}
                    <span className="amr-pattern-chip">Filters applied: class, organism, country</span>
                  </div>
                  <RateChartHeader title={patternView === 'top-pathogens' ? 'Top organisms' : patternView === 'top-antibiotics' ? 'Top antibiotics' : patternView === 'pathogen-class-heatmap' ? 'Organism × antibiotic class' : 'High-resistance pairs'} titleClassName="amr-chart-title" minimum={patternMinCount} onMinimumChange={setPatternMinCount} />
                  {patternError && <div className="amr-pattern-empty">{patternError}</div>}
                  {patternLoading ? <div className="amr-pattern-empty"><CircularProgress size={24}/></div> : patternView==='pathogen-class-heatmap' ? (
                    <div className="amr-heatmap-wrap"><table className="amr-heatmap"><thead><tr><th>Organism genus</th><th>Antibiotic class</th><th>Resistance</th><th>Tests</th></tr></thead><tbody>{patternRows.map((r,i)=><tr key={i}><td><ScientificName value={r.pathogen||'Unknown'} /></td><td>{r.antibiotic_class||'Unclassified'}</td><td><span className="amr-rate-chip">{r.rate}%</span></td><td>{r.tested}</td></tr>)}</tbody></table>{!patternRows.length&&<div className="amr-pattern-empty">No groups meet the minimum test count.</div>}</div>
                  ) : patternView==='high-resistance-pairs' ? <div className="amr-pattern-list">{patternRows.map((r,i)=><div className="amr-pattern-row" key={i}><strong><ScientificName value={r.pathogen} /></strong><span>{r.antibiotic}</span><b>{r.rate}%</b><small>{r.resistant}/{r.tested} resistant</small></div>)}{!patternRows.length&&<div className="amr-pattern-empty">No organism and antibiotic pairs meet this threshold.</div>}</div> : <div className="amr-pattern-list">{patternRows.map((r,i)=><div className="amr-pattern-row" key={i}><strong>{i+1}. {patternView === 'top-pathogens' ? <ScientificName value={r.label} /> : r.label}</strong><span>{r.rate}% resistant</span><small>{r.resistant}/{r.tested} tested resistant</small></div>)}{!patternRows.length&&<div className="amr-pattern-empty">No groups meet the minimum test count.</div>}</div>}
                </div>
              )}
            </div>
          </>
        )}
      </div>

    </div>
  );
};

export { SurveillanceAMRPage as AMRPage };
export default SurveillanceAMRPage;
