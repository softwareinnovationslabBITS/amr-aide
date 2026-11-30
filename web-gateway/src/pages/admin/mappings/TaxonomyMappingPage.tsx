import { ScientificName } from '../../../components/common/ScientificName';
import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Box,
  Button,
  TextField,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  CircularProgress,
  IconButton,
  Tooltip,
  MenuItem,
  Select,
  FormControl,
  InputLabel,
} from '@mui/material';
import AddIcon from '@mui/icons-material/Add';
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutline';
import EditOutlinedIcon from '@mui/icons-material/EditOutlined';
import SearchIcon from '@mui/icons-material/Search';
import BiotechIcon from '@mui/icons-material/Biotech';
import BugReportIcon from '@mui/icons-material/BugReport';
import HubIcon from '@mui/icons-material/Hub';
import ConfirmDialog from '../../../components/ConfirmDialog';
import {
  ingestionService,
  TaxonomyDrug,
  TaxonomyPathogen,
  TaxonomyGene,
} from '../../../services/ingestionService';
import { ROUTES } from '../../../config/routes';
import '../../../styles/admin/AdminPage.css';
import '../../../components/DataGrid.css';
import './TaxonomyMappingPage.css';

interface DeleteConfirmState {
  type: 'drug' | 'pathogen' | 'gene' | 'template' | null;
  id?: number | string;
  name?: string;
}

const TaxonomyMappingPage: React.FC = () => {
  const [activeTab, setActiveTab] = useState<number>(0);
  const [search, setSearch] = useState<string>('');
  const [loading, setLoading] = useState<boolean>(false);

  // Data
  const [drugs, setDrugs] = useState<TaxonomyDrug[]>([]);
  const [pathogens, setPathogens] = useState<TaxonomyPathogen[]>([]);
  const [genes, setGenes] = useState<TaxonomyGene[]>([]);

  // Drug Modal
  const [drugModalOpen, setDrugModalOpen] = useState<boolean>(false);
  const [editingDrug, setEditingDrug] = useState<Partial<TaxonomyDrug>>({
    aliasName: '',
    canonicalName: '',
    drugClass: '',
    awareCategory: 'Watch',
  });

  // Pathogen Modal
  const [bugModalOpen, setBugModalOpen] = useState<boolean>(false);
  const [editingBug, setEditingBug] = useState<Partial<TaxonomyPathogen>>({
    aliasSpecies: '',
    canonicalSpecies: '',
    genus: '',
    family: '',
  });

  // Gene Modal
  const [geneModalOpen, setGeneModalOpen] = useState<boolean>(false);
  const [editingGene, setEditingGene] = useState<Partial<TaxonomyGene>>({
    aliasName: '',
    canonicalName: '',
    geneFamily: '',
  });

  // Delete Confirm Dialog
  const [deleteConfirm, setDeleteConfirm] = useState<DeleteConfirmState>({ type: null });
  const [deleteLoading, setDeleteLoading] = useState<boolean>(false);

  useEffect(() => {
    loadData();
  }, []);

  const loadData = async () => {
    setLoading(true);
    try {
      const [dList, pList, gList] = await Promise.all([
        ingestionService.fetchDrugs().catch((err) => {
          console.error('Failed to load drug taxonomies:', err);
          return [];
        }),
        ingestionService.fetchPathogens().catch((err) => {
          console.error('Failed to load pathogen taxonomies:', err);
          return [];
        }),
        ingestionService.fetchGenes().catch((err) => {
          console.error('Failed to load gene taxonomies:', err);
          return [];
        }),
      ]);
      setDrugs(dList);
      setPathogens(pList);
      setGenes(gList);
    } catch (err) {
      console.error('Failed to load mappings:', err);
    } finally {
      setLoading(false);
    }
  };


  // Save handlers
  const handleSaveDrug = async () => {
    if (!editingDrug.aliasName || !editingDrug.canonicalName || !editingDrug.drugClass) return;
    try {
      await ingestionService.saveDrug(editingDrug as TaxonomyDrug);
      setDrugModalOpen(false);
      loadData();
    } catch (err) {
      console.error('Failed to save drug mapping', err);
    }
  };

  const handleSaveBug = async () => {
    if (!editingBug.aliasSpecies || !editingBug.canonicalSpecies) return;
    try {
      await ingestionService.savePathogen(editingBug as TaxonomyPathogen);
      setBugModalOpen(false);
      loadData();
    } catch (err) {
      console.error('Failed to save pathogen mapping', err);
    }
  };

  const handleSaveGene = async () => {
    if (!editingGene.aliasName || !editingGene.canonicalName) return;
    try {
      await ingestionService.saveGene(editingGene as TaxonomyGene);
      setGeneModalOpen(false);
      loadData();
    } catch (err) {
      console.error('Failed to save gene mapping', err);
    }
  };

  // Delete handler
  const handleConfirmDelete = async () => {
    if (!deleteConfirm.type || deleteConfirm.id === undefined) return;
    setDeleteLoading(true);
    try {
      if (deleteConfirm.type === 'drug') {
        await ingestionService.deleteDrug(deleteConfirm.id as number);
      } else if (deleteConfirm.type === 'pathogen') {
        await ingestionService.deletePathogen(deleteConfirm.id as number);
      } else if (deleteConfirm.type === 'gene') {
        await ingestionService.deleteGene(deleteConfirm.id as number);
      }
      setDeleteConfirm({ type: null });
      loadData();
    } catch (err) {
      console.error('Delete action failed', err);
    } finally {
      setDeleteLoading(false);
    }
  };

  // Filtered data
  const q = search.trim().toLowerCase();

  const filteredDrugs = drugs.filter(
    (d) =>
      !q ||
      d.aliasName?.toLowerCase().includes(q) ||
      d.canonicalName?.toLowerCase().includes(q) ||
      d.drugClass?.toLowerCase().includes(q) ||
      d.awareCategory?.toLowerCase().includes(q)
  );

  const filteredPathogens = pathogens.filter(
    (p) =>
      !q ||
      p.aliasSpecies?.toLowerCase().includes(q) ||
      p.canonicalSpecies?.toLowerCase().includes(q) ||
      p.genus?.toLowerCase().includes(q) ||
      p.family?.toLowerCase().includes(q)
  );

  const filteredGenes = genes.filter(
    (g) =>
      !q ||
      g.aliasName?.toLowerCase().includes(q) ||
      g.canonicalName?.toLowerCase().includes(q) ||
      g.geneFamily?.toLowerCase().includes(q)
  );


  const renderAwareChip = (cat?: string) => {
    const c = (cat || '').toLowerCase();
    if (c === 'access') {
      return <span className="status-chip status-chip-valid">Access</span>;
    }
    if (c === 'watch') {
      return <span className="status-chip status-chip-validating">Watch</span>;
    }
    if (c === 'reserve') {
      return <span className="status-chip status-chip-failed">Reserve</span>;
    }
    return <span className="status-chip status-chip-inactive">{cat || 'Unknown'}</span>;
  };

  return (
    <div className="taxonomy-page-container">
      <div className="taxonomy-page-content">
        {/* Breadcrumbs */}
        <div className="taxonomy-breadcrumb">
          <Link to={ROUTES.ADMIN}>Admin</Link>
          <span>/</span>
          <span>Taxonomies & Mappings</span>
        </div>

        {/* Header */}
        <h1 className="taxonomy-title">Taxonomy & Ingestion Mapping Hub</h1>
        <p className="taxonomy-subtitle">
          Reference dictionaries for antibiotics (WHO AWaRe), organism taxonomy, and antimicrobial resistance gene markers.
        </p>

        {/* Tab Selector Pills */}
        <div className="taxonomy-tab-bar">
          <button
            type="button"
            className={`taxonomy-tab-pill ${activeTab === 0 ? 'taxonomy-tab-pill-active' : ''}`}
            onClick={() => setActiveTab(0)}
          >
            <BiotechIcon fontSize="small" />
            <span>Antibiotics & AWaRe</span>
            <span className="taxonomy-tab-badge">{drugs.length}</span>
          </button>

          <button
            type="button"
            className={`taxonomy-tab-pill ${activeTab === 1 ? 'taxonomy-tab-pill-active' : ''}`}
            onClick={() => setActiveTab(1)}
          >
            <BugReportIcon fontSize="small" />
            <span>Organisms & Taxonomy</span>
            <span className="taxonomy-tab-badge">{pathogens.length}</span>
          </button>

          <button
            type="button"
            className={`taxonomy-tab-pill ${activeTab === 2 ? 'taxonomy-tab-pill-active' : ''}`}
            onClick={() => setActiveTab(2)}
          >
            <HubIcon fontSize="small" />
            <span>Resistance Genes</span>
            <span className="taxonomy-tab-badge">{genes.length}</span>
          </button>
        </div>

        {/* Action Bar: Search & Add Button */}
        <div className="taxonomy-action-bar">
          <div className="taxonomy-search-box">
            <TextField
              size="small"
              fullWidth
              placeholder={
                activeTab === 0
                  ? 'Search drug aliases, canonical names, AWaRe classes...'
                  : activeTab === 1
                  ? 'Search organism aliases, species, genera, families...'
                  : 'Search gene aliases, canonical markers, families...'
              }
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              InputProps={{
                startAdornment: <SearchIcon sx={{ mr: 1, color: '#505081' }} />,
              }}
            />
          </div>

          {activeTab === 0 && (
            <Button
              className="taxonomy-add-btn"
              startIcon={<AddIcon />}
              onClick={() => {
                setEditingDrug({ aliasName: '', canonicalName: '', drugClass: '', awareCategory: 'Watch' });
                setDrugModalOpen(true);
              }}
            >
              Add Antibiotic Alias
            </Button>
          )}

          {activeTab === 1 && (
            <Button
              className="taxonomy-add-btn"
              startIcon={<AddIcon />}
              onClick={() => {
                setEditingBug({ aliasSpecies: '', canonicalSpecies: '', genus: '', family: '' });
                setBugModalOpen(true);
              }}
            >
              Add Organism Alias
            </Button>
          )}

          {activeTab === 2 && (
            <Button
              className="taxonomy-add-btn"
              startIcon={<AddIcon />}
              onClick={() => {
                setEditingGene({ aliasName: '', canonicalName: '', geneFamily: '' });
                setGeneModalOpen(true);
              }}
            >
              Add Resistance Gene
            </Button>
          )}
        </div>

        {/* Content Table Card */}
        {loading ? (
          <Box display="flex" justifyContent="center" alignItems="center" minHeight="360px">
            <CircularProgress sx={{ color: '#272757' }} />
          </Box>
        ) : (
          <div className="taxonomy-grid-wrapper">
            {/* TAB 0: ANTIBIOTICS & WHO AWARE */}
            {activeTab === 0 && (
              <table className="taxonomy-table">
                <thead>
                  <tr>
                    <th>Raw Alias</th>
                    <th>Canonical Drug Name</th>
                    <th>Drug Class</th>
                    <th>WHO AWaRe Category</th>
                    <th style={{ textAlign: 'center', width: '130px' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredDrugs.map((d) => (
                    <tr key={d.id || d.aliasName}>
                      <td>
                        <span className="taxonomy-alias-code">{d.aliasName}</span>
                      </td>
                      <td style={{ fontWeight: 600, color: '#272757' }}>{d.canonicalName}</td>
                      <td style={{ color: '#505081' }}>{d.drugClass}</td>
                      <td>{renderAwareChip(d.awareCategory)}</td>
                      <td style={{ textAlign: 'center' }}>
                        <Box display="flex" justifyContent="center" gap={1}>
                          <Tooltip title="Edit Mapping">
                            <IconButton
                              size="small"
                              className="data-grid-action-icon"
                              onClick={() => {
                                setEditingDrug(d);
                                setDrugModalOpen(true);
                              }}
                            >
                              <EditOutlinedIcon fontSize="small" sx={{ color: '#272757' }} />
                            </IconButton>
                          </Tooltip>
                          <Tooltip title="Delete Mapping">
                            <IconButton
                              size="small"
                              className="data-grid-action-icon"
                              onClick={() =>
                                setDeleteConfirm({
                                  type: 'drug',
                                  id: d.id,
                                  name: `${d.aliasName} -> ${d.canonicalName}`,
                                })
                              }
                            >
                              <DeleteOutlineIcon fontSize="small" sx={{ color: '#dc2626' }} />
                            </IconButton>
                          </Tooltip>
                        </Box>
                      </td>
                    </tr>
                  ))}
                  {filteredDrugs.length === 0 && (
                    <tr>
                      <td colSpan={5} style={{ textAlign: 'center', padding: '3rem', color: '#7a7a98' }}>
                        {search ? 'No antibiotic mappings matching your search.' : 'No antibiotic mappings loaded.'}
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            )}

            {/* TAB 1: ORGANISMS & TAXONOMY */}
            {activeTab === 1 && (
              <table className="taxonomy-table">
                <thead>
                  <tr>
                    <th>Raw Alias</th>
                    <th>Canonical Species</th>
                    <th>Genus</th>
                    <th>Family</th>
                    <th style={{ textAlign: 'center', width: '130px' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredPathogens.map((p) => (
                    <tr key={p.id || p.aliasSpecies}>
                      <td>
                        <span className="taxonomy-alias-code">{p.aliasSpecies}</span>
                      </td>
                      <td><ScientificName value={p.canonicalSpecies} /></td>
                      <td><ScientificName value={p.genus || '-'} /></td>
                      <td>{p.family || '-'}</td>
                      <td style={{ textAlign: 'center' }}>
                        <Box display="flex" justifyContent="center" gap={1}>
                          <Tooltip title="Edit Mapping">
                            <IconButton
                              size="small"
                              className="data-grid-action-icon"
                              onClick={() => {
                                setEditingBug(p);
                                setBugModalOpen(true);
                              }}
                            >
                              <EditOutlinedIcon fontSize="small" sx={{ color: '#272757' }} />
                            </IconButton>
                          </Tooltip>
                          <Tooltip title="Delete Mapping">
                            <IconButton
                              size="small"
                              className="data-grid-action-icon"
                              onClick={() =>
                                setDeleteConfirm({
                                  type: 'pathogen',
                                  id: p.id,
                                  name: `${p.aliasSpecies} -> ${p.canonicalSpecies}`,
                                })
                              }
                            >
                              <DeleteOutlineIcon fontSize="small" sx={{ color: '#dc2626' }} />
                            </IconButton>
                          </Tooltip>
                        </Box>
                      </td>
                    </tr>
                  ))}
                  {filteredPathogens.length === 0 && (
                    <tr>
                      <td colSpan={5} style={{ textAlign: 'center', padding: '3rem', color: '#7a7a98' }}>
                        {search ? 'No organism mappings matching your search.' : 'No organism mappings loaded.'}
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            )}

            {/* TAB 2: RESISTANCE GENES */}
            {activeTab === 2 && (
              <table className="taxonomy-table">
                <thead>
                  <tr>
                    <th>Dataset Alias / Marker</th>
                    <th>Canonical Gene</th>
                    <th>Gene Family</th>
                    <th style={{ textAlign: 'center', width: '130px' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredGenes.map((g) => (
                    <tr key={g.id || g.aliasName}>
                      <td>
                        <span className="taxonomy-alias-code">{g.aliasName}</span>
                      </td>
                      <td style={{ fontWeight: 600, color: '#272757' }}>{g.canonicalName}</td>
                      <td>{g.geneFamily ? <span className="status-chip status-chip-valid">{g.geneFamily}</span> : '-'}</td>
                      <td style={{ textAlign: 'center' }}>
                        <Box display="flex" justifyContent="center" gap={1}>
                          <Tooltip title="Edit Mapping">
                            <IconButton
                              size="small"
                              className="data-grid-action-icon"
                              onClick={() => {
                                setEditingGene(g);
                                setGeneModalOpen(true);
                              }}
                            >
                              <EditOutlinedIcon fontSize="small" sx={{ color: '#272757' }} />
                            </IconButton>
                          </Tooltip>
                          <Tooltip title="Delete Mapping">
                            <IconButton
                              size="small"
                              className="data-grid-action-icon"
                              onClick={() =>
                                setDeleteConfirm({
                                  type: 'gene',
                                  id: g.id,
                                  name: `${g.aliasName} -> ${g.canonicalName}`,
                                })
                              }
                            >
                              <DeleteOutlineIcon fontSize="small" sx={{ color: '#dc2626' }} />
                            </IconButton>
                          </Tooltip>
                        </Box>
                      </td>
                    </tr>
                  ))}
                  {filteredGenes.length === 0 && (
                    <tr>
                      <td colSpan={4} style={{ textAlign: 'center', padding: '3rem', color: '#7a7a98' }}>
                        {search ? 'No resistance gene mappings matching your search.' : 'No resistance gene mappings loaded.'}
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            )}
          </div>
        )}
      </div>



      {/* ── DRUG MODAL ──────────────────────────────────────────────── */}
      <Dialog
        open={drugModalOpen}
        onClose={() => setDrugModalOpen(false)}
        maxWidth="sm"
        fullWidth
        PaperProps={{ className: 'taxonomy-modal-paper' }}
      >
        <DialogTitle className="taxonomy-modal-title">
          {editingDrug.id ? 'Edit Antibiotic Mapping' : 'Add Antibiotic Alias'}
        </DialogTitle>
        <DialogContent className="taxonomy-modal-content">
          <Box display="flex" flexDirection="column" gap={2.5} pt={1}>
            <TextField
              label="Raw Dataset Alias (e.g. 'amk', 'amoxicillin-clav')"
              fullWidth
              size="small"
              value={editingDrug.aliasName || ''}
              onChange={(e) => setEditingDrug({ ...editingDrug, aliasName: e.target.value })}
            />
            <TextField
              label="Canonical Drug Name (e.g. 'Amikacin', 'Amoxicillin-clavulanate')"
              fullWidth
              size="small"
              value={editingDrug.canonicalName || ''}
              onChange={(e) => setEditingDrug({ ...editingDrug, canonicalName: e.target.value })}
            />
            <TextField
              label="Drug Class (e.g. 'Aminoglycoside', 'Penicillin')"
              fullWidth
              size="small"
              value={editingDrug.drugClass || ''}
              onChange={(e) => setEditingDrug({ ...editingDrug, drugClass: e.target.value })}
            />
            <FormControl fullWidth size="small">
              <InputLabel>WHO AWaRe Classification</InputLabel>
              <Select
                value={editingDrug.awareCategory || 'Watch'}
                label="WHO AWaRe Classification"
                onChange={(e) => setEditingDrug({ ...editingDrug, awareCategory: e.target.value })}
              >
                <MenuItem value="Access">Access (Green - Narrow spectrum, first-line)</MenuItem>
                <MenuItem value="Watch">Watch (Amber - Broad spectrum, higher resistance potential)</MenuItem>
                <MenuItem value="Reserve">Reserve (Red - Last-resort antibiotics)</MenuItem>
              </Select>
            </FormControl>
          </Box>
        </DialogContent>
        <DialogActions className="taxonomy-modal-actions">
          <Button className="taxonomy-btn-cancel" onClick={() => setDrugModalOpen(false)}>
            Cancel
          </Button>
          <Button className="taxonomy-btn-save" onClick={handleSaveDrug}>
            Save Mapping
          </Button>
        </DialogActions>
      </Dialog>

      {/* ── PATHOGEN MODAL ─────────────────────────────────────────── */}
      <Dialog
        open={bugModalOpen}
        onClose={() => setBugModalOpen(false)}
        maxWidth="sm"
        fullWidth
        PaperProps={{ className: 'taxonomy-modal-paper' }}
      >
        <DialogTitle className="taxonomy-modal-title">
          {editingBug.id ? 'Edit Organism Mapping' : 'Add Organism Alias'}
        </DialogTitle>
        <DialogContent className="taxonomy-modal-content">
          <Box display="flex" flexDirection="column" gap={2.5} pt={1}>
            <TextField
              label="Raw Dataset Alias (e.g. 'e. coli', 'k. pneumoniae', 'mrsa')"
              fullWidth
              size="small"
              value={editingBug.aliasSpecies || ''}
              onChange={(e) => setEditingBug({ ...editingBug, aliasSpecies: e.target.value })}
            />
            <TextField
              label="Canonical Species (e.g. 'Escherichia coli', 'Klebsiella pneumoniae')"
              fullWidth
              size="small"
              value={editingBug.canonicalSpecies || ''}
              onChange={(e) => setEditingBug({ ...editingBug, canonicalSpecies: e.target.value })}
            />
            <TextField
              label="Genus (Optional - auto-derived if omitted)"
              fullWidth
              size="small"
              placeholder="e.g. Escherichia"
              value={editingBug.genus || ''}
              onChange={(e) => setEditingBug({ ...editingBug, genus: e.target.value })}
            />
            <TextField
              label="Family (Optional - e.g. 'Enterobacteriaceae')"
              fullWidth
              size="small"
              value={editingBug.family || ''}
              onChange={(e) => setEditingBug({ ...editingBug, family: e.target.value })}
            />
          </Box>
        </DialogContent>
        <DialogActions className="taxonomy-modal-actions">
          <Button className="taxonomy-btn-cancel" onClick={() => setBugModalOpen(false)}>
            Cancel
          </Button>
          <Button className="taxonomy-btn-save" onClick={handleSaveBug}>
            Save Mapping
          </Button>
        </DialogActions>
      </Dialog>

      {/* ── GENE MODAL ──────────────────────────────────────────────── */}
      <Dialog
        open={geneModalOpen}
        onClose={() => setGeneModalOpen(false)}
        maxWidth="sm"
        fullWidth
        PaperProps={{ className: 'taxonomy-modal-paper' }}
      >
        <DialogTitle className="taxonomy-modal-title">
          {editingGene.id ? 'Edit Resistance Gene Mapping' : 'Add Resistance Gene Alias'}
        </DialogTitle>
        <DialogContent className="taxonomy-modal-content">
          <Box display="flex" flexDirection="column" gap={2.5} pt={1}>
            <TextField
              label="Raw Dataset Alias / Column (e.g. 'blaNDM-1', 'mcr-1', 'CTXM1')"
              fullWidth
              size="small"
              value={editingGene.aliasName || ''}
              onChange={(e) => setEditingGene({ ...editingGene, aliasName: e.target.value })}
            />
            <TextField
              label="Canonical Gene Name (e.g. 'NDM-1', 'MCR-1', 'CTX-M-1')"
              fullWidth
              size="small"
              value={editingGene.canonicalName || ''}
              onChange={(e) => setEditingGene({ ...editingGene, canonicalName: e.target.value })}
            />
            <TextField
              label="Gene Family (Optional - e.g. 'Carbapenemase', 'ESBL', 'Colistin Resistance')"
              fullWidth
              size="small"
              value={editingGene.geneFamily || ''}
              onChange={(e) => setEditingGene({ ...editingGene, geneFamily: e.target.value })}
            />
          </Box>
        </DialogContent>
        <DialogActions className="taxonomy-modal-actions">
          <Button className="taxonomy-btn-cancel" onClick={() => setGeneModalOpen(false)}>
            Cancel
          </Button>
          <Button className="taxonomy-btn-save" onClick={handleSaveGene}>
            Save Mapping
          </Button>
        </DialogActions>
      </Dialog>


      {/* ── DELETE CONFIRM DIALOG ──────────────────────────────────── */}
      <ConfirmDialog
        open={deleteConfirm.type !== null}
        title="Confirm Deletion"
        message={
          <>
            Are you sure you want to delete <strong>"{deleteConfirm.name}"</strong>?
            <br />
            This mapping will be permanently removed from the reference database.
          </>
        }
        confirmButtonText="Delete Mapping"
        confirmButtonColor="error"
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleteConfirm({ type: null })}
        isLoading={deleteLoading}
      />
    </div>
  );
};

export default TaxonomyMappingPage;
