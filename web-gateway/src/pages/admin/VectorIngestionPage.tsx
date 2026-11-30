// Author: vishrut.bhushan
// Medical Concepts & Glossary Ingestion and Vector Knowledge Management

import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import {
  Box,
  Button,
  CircularProgress,
  TextField,
  Typography,
  Paper,
  Alert,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  IconButton,
  Tooltip,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Chip,
  Tabs,
  Tab,
  InputAdornment,
  Slider,
  Card,
  CardContent,
  Divider,
} from '@mui/material';
import CloudUploadIcon from '@mui/icons-material/CloudUpload';
import DeleteSweepIcon from '@mui/icons-material/DeleteSweep';
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutline';
import VisibilityIcon from '@mui/icons-material/Visibility';
import SearchIcon from '@mui/icons-material/Search';
import RefreshIcon from '@mui/icons-material/Refresh';
import ContentCopyIcon from '@mui/icons-material/ContentCopy';
import CheckIcon from '@mui/icons-material/Check';
import LibraryBooksIcon from '@mui/icons-material/LibraryBooks';
import AddCircleOutlineIcon from '@mui/icons-material/AddCircleOutline';
import PsychologyIcon from '@mui/icons-material/Psychology';
import CloseIcon from '@mui/icons-material/Close';

import ConfirmDialog from '../../components/ConfirmDialog';
import useNotification from '../../hooks/useNotification';
import { talkToDataService } from '../../services/talkToDataService';
import type { VectorDocument } from '../../types/talkToData';
import '../../styles/admin/AdminPage.css';
import './VectorIngestionPage.css';

const VectorIngestionPage: React.FC = () => {
  const { success: notifySuccess, error: notifyError } = useNotification();
  const [activeTab, setActiveTab] = useState(0);
  const collection = activeTab === 1 ? 'ttd_verified_exemplars' : 'medical_info';

  // Ingest form states
  const [title, setTitle] = useState('');
  const [text, setText] = useState('');
  const [isIngesting, setIsIngesting] = useState(false);

  // Document list states
  const [documents, setDocuments] = useState<VectorDocument[]>([]);
  const [isLoadingDocs, setIsLoadingDocs] = useState(false);
  const [filterQuery, setFilterQuery] = useState('');

  // Single document delete confirmation
  const [docToDelete, setDocToDelete] = useState<VectorDocument | null>(null);
  const [isDeletingDoc, setIsDeletingDoc] = useState(false);

  // Clear collection confirmation
  const [confirmClearOpen, setConfirmClearOpen] = useState(false);
  const [isClearing, setIsClearing] = useState(false);

  // Quick view modal state
  const [viewDoc, setViewDoc] = useState<VectorDocument | null>(null);
  const [copied, setCopied] = useState(false);

  // Similarity test query states
  const [testQuery, setTestQuery] = useState('');
  const [topK, setTopK] = useState<number>(5);
  const [isSearching, setIsSearching] = useState(false);
  const [searchResults, setSearchResults] = useState<VectorDocument[]>([]);
  const [hasSearched, setHasSearched] = useState(false);

  // Feedback notifications
  const [inlineError, setInlineError] = useState<string | null>(null);
  const [inlineSuccess, setInlineSuccess] = useState<string | null>(null);

  // Load documents
  const loadDocuments = useCallback(async () => {
    setIsLoadingDocs(true);
    setInlineError(null);
    try {
      const docs = await talkToDataService.listVectorDocuments(collection);
      setDocuments(docs);
    } catch (e: any) {
      const msg = e.message || 'Failed to load vector documents';
      setInlineError(msg);
      notifyError(msg);
    } finally {
      setIsLoadingDocs(false);
    }
  }, [collection, notifyError]);

  useEffect(() => {
    loadDocuments();
  }, [loadDocuments]);

  // Handle ingestion
  const handleIngest = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim() || !text.trim()) {
      setInlineError('Both Concept Title and Mapping Definition are mandatory.');
      return;
    }
    setIsIngesting(true);
    setInlineError(null);
    setInlineSuccess(null);

    try {
      await talkToDataService.ingestVector(collection, title.trim(), text.trim());
      const successMsg = `Concept "${title.trim()}" successfully embedded and chunked into Vector DB!`;
      setInlineSuccess(successMsg);
      notifySuccess(successMsg);
      setTitle('');
      setText('');
      await loadDocuments();
    } catch (e: any) {
      const msg = e.message || 'Failed to ingest vector';
      setInlineError(msg);
      notifyError(msg);
    } finally {
      setIsIngesting(false);
    }
  };

  // Handle single delete
  const handleConfirmDeleteDoc = async () => {
    if (!docToDelete) return;
    setIsDeletingDoc(true);
    setInlineError(null);
    setInlineSuccess(null);
    try {
      await talkToDataService.deleteVectorDocument(docToDelete.id, collection);
      const msg = `Deleted concept "${docToDelete.title}".`;
      notifySuccess(msg);
      setDocToDelete(null);
      await loadDocuments();
    } catch (e: any) {
      const msg = e.message || 'Failed to delete document';
      notifyError(msg);
    } finally {
      setIsDeletingDoc(false);
    }
  };

  // Handle clear entire vector DB
  const handleConfirmClearAll = async () => {
    setConfirmClearOpen(false);
    setIsClearing(true);
    setInlineError(null);
    setInlineSuccess(null);
    try {
      const res = await talkToDataService.clearVector(collection);
      const msg = res.status || 'Vector database cleared successfully!';
      notifySuccess(msg);
      setDocuments([]);
      setSearchResults([]);
    } catch (e: any) {
      const msg = e.message || 'Failed to clear vector database';
      notifyError(msg);
    } finally {
      setIsClearing(false);
    }
  };

  // Handle similarity test search
  const handleTestSearch = async () => {
    if (!testQuery.trim()) return;
    setIsSearching(true);
    setInlineError(null);
    setHasSearched(true);
    try {
      const matches = await talkToDataService.searchVector(testQuery.trim(), topK, collection);
      setSearchResults(matches);
    } catch (e: any) {
      const msg = e.message || 'Vector search failed';
      setInlineError(msg);
      notifyError(msg);
      setSearchResults([]);
    } finally {
      setIsSearching(false);
    }
  };

  const handleOpenQuickView = (doc: VectorDocument) => {
    setViewDoc(doc);
  };

  const handleCopyText = (content: string) => {
    if (!content) return;
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(content).then(() => {
        setCopied(true);
        setTimeout(() => setCopied(false), 2000);
      }).catch(() => {
        fallbackCopy(content);
      });
    } else {
      fallbackCopy(content);
    }
  };

  const fallbackCopy = (text: string) => {
    try {
      const textArea = document.createElement('textarea');
      textArea.value = text;
      textArea.style.position = 'fixed';
      textArea.style.left = '-999999px';
      textArea.style.top = '-999999px';
      document.body.appendChild(textArea);
      textArea.focus();
      textArea.select();
      document.execCommand('copy');
      document.body.removeChild(textArea);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch (e) {
      console.error('Copy failed', e);
    }
  };

  // Filtered documents list
  const filteredDocs = documents.filter((doc) => {
    if (!filterQuery.trim()) return true;
    const q = filterQuery.toLowerCase();
    return (
      doc.title.toLowerCase().includes(q) ||
      doc.text.toLowerCase().includes(q) ||
      (doc.fullDocument && doc.fullDocument.toLowerCase().includes(q)) ||
      doc.id.toLowerCase().includes(q)
    );
  });

  const getScoreColor = (score?: number): 'default' | 'primary' | 'secondary' | 'error' | 'info' | 'success' | 'warning' => {
    if (score === undefined || score === null) return 'default';
    if (score >= 0.75) return 'success';
    if (score >= 0.5) return 'primary';
    return 'warning';
  };

  return (
    <div className="admin-container">
      <div className="admin-content">
        {/* Breadcrumb */}
        <div className="admin-breadcrumb">
          <Link to="/home">Home</Link>
          <span>›</span>
          <Link to="/admin">Admin</Link>
          <span>›</span>
          <span>Knowledge Retrieval Database</span>
        </div>

        {/* Page Header */}
        <h1 className="admin-title">Knowledge Retrieval Database</h1>
        <p className="admin-subtitle">
          Manage clinical terminology, organism abbreviations, and antimicrobial definitions embedded for Talk to Data.
        </p>

        {/* Main Panel Card */}
        <div className="upload-panel vector-panel-card">
          {/* Header Action Bar */}
          <div className="upload-panel-header vector-panel-header">
            <div>
              <h2>Knowledge Repository &amp; Embedding</h2>
              <p>
                Embedded domain knowledge is split into semantic chunks and dynamically retrieved during NL2SQL generation.
              </p>
            </div>
            <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center' }}>
              <Button
                variant="outlined"
                size="small"
                startIcon={<RefreshIcon />}
                onClick={loadDocuments}
                disabled={isLoadingDocs}
                sx={{
                  textTransform: 'none',
                  borderRadius: '999px',
                  borderColor: 'rgba(80, 80, 129, 0.3)',
                  color: '#505081',
                  fontWeight: 600,
                  px: 2,
                }}
              >
                Refresh
              </Button>
              <Button
                variant="outlined"
                color="error"
                size="small"
                startIcon={<DeleteSweepIcon />}
                onClick={() => setConfirmClearOpen(true)}
                disabled={isClearing || documents.length === 0}
                sx={{
                  textTransform: 'none',
                  borderRadius: '999px',
                  fontWeight: 600,
                  px: 2,
                }}
              >
                {activeTab === 1 ? 'Clear All Exemplars' : 'Clear All'}
              </Button>
            </Box>
          </div>

          {/* Inline Feedback Alerts */}
          {inlineSuccess && (
            <Alert severity="success" onClose={() => setInlineSuccess(null)} className="vector-ingest-alert" sx={{ mb: 2.5 }}>
              {inlineSuccess}
            </Alert>
          )}
          {inlineError && (
            <Alert severity="error" onClose={() => setInlineError(null)} className="vector-ingest-alert" sx={{ mb: 2.5 }}>
              {inlineError}
            </Alert>
          )}

          {/* Tabs */}
          <Tabs
            value={activeTab}
            onChange={(_, val) => setActiveTab(val)}
            variant="scrollable"
            scrollButtons="auto"
            allowScrollButtonsMobile
            sx={{
              borderBottom: 1,
              borderColor: 'divider',
              mb: 3,
              '& .MuiTab-root': {
                textTransform: 'none',
                fontWeight: 600,
                fontSize: '0.95rem',
                color: '#505081',
                '&.Mui-selected': { color: '#272757' },
              },
              '& .MuiTabs-indicator': { backgroundColor: '#272757', height: 3 },
            }}
          >
            <Tab icon={<LibraryBooksIcon fontSize="small" />} iconPosition="start" label={activeTab === 0 ? `Clinical Guidelines (${documents.length})` : 'Clinical Guidelines'} />
            <Tab icon={<PsychologyIcon fontSize="small" />} iconPosition="start" label={activeTab === 1 ? `Verified Query Exemplars (${documents.length})` : 'Verified Query Exemplars'} />
            <Tab icon={<AddCircleOutlineIcon fontSize="small" />} iconPosition="start" label="Ingest New Concept" />
            <Tab icon={<SearchIcon fontSize="small" />} iconPosition="start" label="Cosine Similarity Search" />
          </Tabs>

          {/* TAB 0 & TAB 1: Clinical Guidelines or Verified Query Exemplars Table */}
          {(activeTab === 0 || activeTab === 1) && (
            <Box className="vector-tab-content">
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, gap: 2, flexWrap: 'wrap' }}>
                <TextField
                  placeholder={activeTab === 1 ? "Filter verified questions, SQL keywords, or ID..." : "Filter by title, content keyword, or ID..."}
                  size="small"
                  value={filterQuery}
                  onChange={(e) => setFilterQuery(e.target.value)}
                  sx={{ width: { xs: '100%', sm: 380 } }}
                  InputProps={{
                    startAdornment: (
                      <InputAdornment position="start">
                        <SearchIcon fontSize="small" sx={{ color: '#505081' }} />
                      </InputAdornment>
                    ),
                  }}
                />
                <Typography variant="body2" color="textSecondary" sx={{ fontWeight: 500 }}>
                  Showing <strong>{filteredDocs.length}</strong> of <strong>{documents.length}</strong> {activeTab === 1 ? 'exemplars' : 'entries'}
                </Typography>
              </Box>

              {isLoadingDocs ? (
                <Box sx={{ display: 'flex', justifyContent: 'center', py: 6 }}>
                  <CircularProgress size={36} sx={{ color: '#505081' }} />
                </Box>
              ) : filteredDocs.length === 0 ? (
                <Box className="vector-empty-state">
                  {activeTab === 1 ? (
                    <>
                      <PsychologyIcon sx={{ fontSize: 50, color: '#9e9eb8', mb: 1 }} />
                      <Typography variant="subtitle1" fontWeight={700} color="#272757">
                        {documents.length === 0 ? 'No verified query exemplars stored yet' : 'No matching exemplars found'}
                      </Typography>
                      {documents.length > 0 && (
                        <Typography variant="body2" color="textSecondary" sx={{ mb: 2, maxWidth: 500 }}>
                          Try adjusting your search filter.
                        </Typography>
                      )}
                    </>
                  ) : (
                    <>
                      <LibraryBooksIcon sx={{ fontSize: 50, color: '#9e9eb8', mb: 1 }} />
                      <Typography variant="subtitle1" fontWeight={700} color="#272757">
                        {documents.length === 0 ? 'No concepts stored in vector database yet' : 'No matching concepts found'}
                      </Typography>
                      <Typography variant="body2" color="textSecondary" sx={{ mb: 2, maxWidth: 450 }}>
                        {documents.length === 0
                          ? 'Add clinical acronyms, drug class groupings, or organism aliases to enhance Talk to Data resolution.'
                          : 'Try adjusting your search filter.'}
                      </Typography>
                      {documents.length === 0 && (
                        <Button
                          variant="contained"
                          size="small"
                          onClick={() => setActiveTab(2)}
                          sx={{
                            background: '#505081',
                            color: '#ffffff !important',
                            textTransform: 'none',
                            borderRadius: '999px',
                            px: 3,
                            fontWeight: 600,
                          }}
                        >
                          Add First Concept
                        </Button>
                      )}
                    </>
                  )}
                </Box>
              ) : (
                <TableContainer component={Paper} variant="outlined" sx={{ borderRadius: '12px', maxHeight: 460 }}>
                  <Table stickyHeader size="small" sx={{ minWidth: 640 }}>
                    <TableHead>
                      <TableRow>
                        <TableCell sx={{ fontWeight: 700, width: '30%', backgroundColor: '#f3f3fb', color: '#272757' }}>
                          {activeTab === 1 ? 'Question / Exemplar Title' : 'Concept Title'}
                        </TableCell>
                        <TableCell sx={{ fontWeight: 700, width: '45%', backgroundColor: '#f3f3fb', color: '#272757' }}>
                          {activeTab === 1 ? 'Verified SQL Content' : 'Definition Preview'}
                        </TableCell>
                        <TableCell sx={{ fontWeight: 700, width: '15%', backgroundColor: '#f3f3fb', color: '#272757' }}>
                          Date Added
                        </TableCell>
                        <TableCell align="center" sx={{ fontWeight: 700, width: '10%', backgroundColor: '#f3f3fb', color: '#272757' }}>
                          Actions
                        </TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {filteredDocs.map((doc) => (
                        <TableRow
                          key={doc.id}
                          hover
                          className="vector-table-row"
                          onClick={() => handleOpenQuickView(doc)}
                          sx={{ cursor: 'pointer' }}
                        >
                          <TableCell>
                            <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.5 }}>
                              <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'nowrap' }}>
                                <Typography
                                  variant="body2"
                                  fontWeight={600}
                                  sx={{
                                    color: '#272757',
                                    display: '-webkit-box',
                                    WebkitLineClamp: 1,
                                    WebkitBoxOrient: 'vertical',
                                    overflow: 'hidden',
                                    textOverflow: 'ellipsis',
                                    maxWidth: { xs: 180, sm: 260, md: 360 },
                                  }}
                                  title={doc.question || doc.title}
                                >
                                  {doc.question || doc.title}
                                </Typography>
                                {activeTab === 1 && (
                                  <>
                                    <Chip
                                      size="small"
                                      label={doc.domain || 'SURVEILLANCE'}
                                      sx={{
                                        fontSize: '0.70rem',
                                        height: 20,
                                        backgroundColor: '#e0e7ff',
                                        color: '#3730a3',
                                        fontWeight: 700,
                                        flexShrink: 0,
                                      }}
                                    />
                                    {doc.previousQuestion && (
                                      <Chip
                                        size="small"
                                        label="Follow-Up"
                                        sx={{
                                          fontSize: '0.68rem',
                                          height: 18,
                                          backgroundColor: '#fef3c7',
                                          color: '#92400e',
                                          fontWeight: 600,
                                          flexShrink: 0,
                                        }}
                                      />
                                    )}
                                  </>
                                )}
                              </Box>
                              {activeTab === 1 && doc.previousQuestion && (
                                <Typography
                                  variant="caption"
                                  sx={{
                                    color: '#64748b',
                                    fontStyle: 'italic',
                                    display: '-webkit-box',
                                    WebkitLineClamp: 1,
                                    WebkitBoxOrient: 'vertical',
                                    overflow: 'hidden',
                                    textOverflow: 'ellipsis',
                                    maxWidth: { xs: 180, sm: 260, md: 360 },
                                  }}
                                  title={`Prior: "${doc.previousQuestion}"`}
                                >
                                  Prior: "{doc.previousQuestion}"
                                </Typography>
                              )}
                            </Box>
                          </TableCell>
                          <TableCell>
                            {activeTab === 1 ? (
                              <Typography
                                component="pre"
                                sx={{
                                  m: 0,
                                  p: '4px 8px',
                                  backgroundColor: '#f8f9fc',
                                  borderRadius: '6px',
                                  border: '1px solid #e2e2ec',
                                  fontSize: '0.78rem',
                                  fontFamily: 'monospace',
                                  display: '-webkit-box',
                                  WebkitLineClamp: 1,
                                  WebkitBoxOrient: 'vertical',
                                  overflow: 'hidden',
                                  textOverflow: 'ellipsis',
                                  whiteSpace: 'nowrap',
                                  color: '#0f172a',
                                  maxWidth: { xs: 200, sm: 300, md: 450 },
                                }}
                                title={doc.sql || doc.text}
                              >
                                {doc.sql || doc.text}
                              </Typography>
                            ) : (
                              <Typography
                                variant="body2"
                                color="textSecondary"
                                sx={{
                                  display: '-webkit-box',
                                  WebkitLineClamp: 1,
                                  WebkitBoxOrient: 'vertical',
                                  overflow: 'hidden',
                                  textOverflow: 'ellipsis',
                                  fontSize: '0.85rem',
                                  lineHeight: 1.45,
                                  maxWidth: { xs: 200, sm: 300, md: 450 },
                                }}
                                title={doc.fullDocument || doc.text}
                              >
                                {doc.fullDocument || doc.text}
                              </Typography>
                            )}
                          </TableCell>
                          <TableCell>
                            <Typography variant="caption" color="textSecondary" sx={{ fontWeight: 500, whiteSpace: 'nowrap' }}>
                              {doc.createdAt
                                ? new Date(doc.createdAt).toLocaleDateString(undefined, {
                                    month: 'short',
                                    day: 'numeric',
                                    year: 'numeric',
                                  })
                                : 'Saved'}
                            </Typography>
                          </TableCell>
                          <TableCell align="center">
                            <Box sx={{ display: 'flex', justifyContent: 'center', gap: 0.5 }}>
                              <Tooltip title={activeTab === 1 ? "Quick View (SQL Exemplar)" : "Quick View (Full Text)"}>
                                <IconButton
                                  size="small"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    handleOpenQuickView(doc);
                                  }}
                                  sx={{ color: '#505081', '&:hover': { backgroundColor: 'rgba(80, 80, 129, 0.1)' } }}
                                  aria-label="quick view document"
                                >
                                  <VisibilityIcon fontSize="small" />
                                </IconButton>
                              </Tooltip>
                              <Tooltip title={activeTab === 1 ? "Delete Exemplar (Revoke Retrieval)" : "Delete Concept"}>
                                <IconButton
                                  size="small"
                                  color="error"
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    setDocToDelete(doc);
                                  }}
                                  aria-label="delete document"
                                >
                                  <DeleteOutlineIcon fontSize="small" />
                                </IconButton>
                              </Tooltip>
                            </Box>
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>
              )}
            </Box>
          )}

          {/* TAB 2: Ingest Form */}
          {activeTab === 2 && (
            <Box component="form" onSubmit={handleIngest} className="vector-tab-content">
              <Typography variant="subtitle1" fontWeight={700} sx={{ mb: 1, color: '#272757' }}>
                Add New Concept
              </Typography>
              <Typography variant="body2" color="textSecondary" sx={{ mb: 2.5 }}>
                Enter definitions, concepts, or guidelines to store in the knowledge retrieval database.
              </Typography>

              <TextField
                label="Title *"
                placeholder="Concept title"
                required
                fullWidth
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                sx={{ mb: 2.5 }}
              />

              <TextField
                label="Content *"
                placeholder="Enter definition or text"
                required
                multiline
                minRows={6}
                maxRows={12}
                fullWidth
                value={text}
                onChange={(e) => setText(e.target.value)}
                sx={{ mb: 3 }}
              />

              <Box sx={{ display: 'flex', justifyContent: 'flex-end', gap: 1.5, flexWrap: 'wrap', '& > button': { width: { xs: '100%', sm: 'auto' } } }}>
                <Button
                  variant="outlined"
                  onClick={() => {
                    setTitle('');
                    setText('');
                  }}
                  disabled={isIngesting || (!title && !text)}
                  sx={{
                    textTransform: 'none',
                    borderRadius: '999px',
                    borderColor: 'rgba(80, 80, 129, 0.3)',
                    color: '#505081',
                    fontWeight: 600,
                    px: 3,
                  }}
                >
                  Reset Form
                </Button>
                <Button
                  type="submit"
                  variant="contained"
                  disabled={isIngesting || !title.trim() || !text.trim()}
                  startIcon={isIngesting ? <CircularProgress size={18} color="inherit" /> : <CloudUploadIcon sx={{ color: '#ffffff !important' }} />}
                  sx={{
                    background: '#505081',
                    color: '#ffffff !important',
                    '&:hover': { background: '#3f3f6d' },
                    '&.Mui-disabled': {
                      color: '#8686ac !important',
                      background: 'rgba(80, 80, 129, 0.18) !important',
                    },
                    textTransform: 'none',
                    fontWeight: 600,
                    borderRadius: '999px',
                    px: 3.5,
                    py: 1,
                  }}
                >
                  <span style={{ color: '#ffffff' }}>{isIngesting ? 'Chunking & Embedding...' : 'Embed and Save'}</span>
                </Button>
              </Box>
            </Box>
          )}

          {/* TAB 3: Cosine Similarity Search */}
          {activeTab === 3 && (
            <Box className="vector-tab-content">
              <Typography variant="subtitle1" fontWeight={700} sx={{ mb: 0.5, color: '#272757' }}>
                Interactive Cosine Similarity Search
              </Typography>
              <Typography variant="body2" color="textSecondary" sx={{ mb: 2.5 }}>
                Execute cosine similarity search across indexed concept embeddings to inspect top-k matching <strong>semantic chunks</strong>.
              </Typography>

              <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2, mb: 3 }}>
                <TextField
                  label="Search Terms / Keywords"
                  placeholder="e.g. meropenem resistance, carbapenemase, blood culture, ESBL"
                  fullWidth
                  value={testQuery}
                  onChange={(e) => setTestQuery(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && testQuery.trim() && !isSearching) {
                      handleTestSearch();
                    }
                  }}
                />

                <Box sx={{ display: 'flex', alignItems: 'center', gap: 3, flexWrap: 'wrap' }}>
                  <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, minWidth: 260 }}>
                    <Typography variant="body2" fontWeight={600} sx={{ color: '#505081' }}>
                      Top K Chunks: <strong>{topK}</strong>
                    </Typography>
                    <Slider
                      value={topK}
                      min={1}
                      max={10}
                      step={1}
                      marks
                      valueLabelDisplay="auto"
                      onChange={(_, val) => setTopK(val as number)}
                      sx={{
                        width: 140,
                        color: '#505081',
                      }}
                    />
                  </Box>

                  <Button
                    variant="contained"
                    onClick={handleTestSearch}
                    disabled={isSearching || !testQuery.trim()}
                    startIcon={isSearching ? <CircularProgress size={18} color="inherit" /> : <SearchIcon sx={{ color: '#ffffff !important' }} />}
                    sx={{
                      background: '#505081',
                      color: '#ffffff !important',
                      '&:hover': { background: '#3f3f6d' },
                      '&.Mui-disabled': {
                        color: '#8686ac !important',
                        background: 'rgba(80, 80, 129, 0.18) !important',
                      },
                      textTransform: 'none',
                      fontWeight: 600,
                      borderRadius: '999px',
                      px: 3.5,
                      boxShadow: '0 4px 12px rgba(80, 80, 129, 0.25)',
                    }}
                  >
                    <span style={{ color: '#ffffff' }}>{isSearching ? 'Searching...' : 'Run Similarity Search'}</span>
                  </Button>
                </Box>
              </Box>

              <Divider sx={{ my: 2.5 }} />

              {isSearching ? (
                <Box sx={{ display: 'flex', justifyContent: 'center', py: 5 }}>
                  <CircularProgress size={32} sx={{ color: '#505081' }} />
                </Box>
              ) : hasSearched && searchResults.length === 0 ? (
                <Box className="vector-empty-state">
                  <SearchIcon sx={{ fontSize: 48, color: '#9e9eb8', mb: 1 }} />
                  <Typography variant="subtitle1" fontWeight={700} color="#272757">
                    No matching chunks found
                  </Typography>
                  <Typography variant="body2" color="textSecondary">
                    Try adjusting your search keywords or ingest more medical definitions.
                  </Typography>
                </Box>
              ) : searchResults.length > 0 ? (
                <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5 }}>
                  <Typography variant="subtitle2" fontWeight={700} sx={{ color: '#505081', mb: 0.5 }}>
                    Top {searchResults.length} Matching Chunks Retrieved:
                  </Typography>
                  {searchResults.map((result, idx) => (
                    <Card key={result.id || idx} variant="outlined" className="vector-result-card">
                      <CardContent sx={{ pb: '14px !important' }}>
                        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', mb: 1, flexWrap: 'wrap', gap: 1 }}>
                          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                            <Typography variant="subtitle1" fontWeight={700} color="#272757">
                              #{idx + 1} {result.title}
                            </Typography>
                            <Chip
                              size="small"
                              label={`Chunk ${(result.chunkIndex ?? 0) + 1} of ${result.totalChunks ?? 1}`}
                              variant="outlined"
                              sx={{ fontWeight: 600, fontSize: '0.72rem', height: 20, color: '#505081' }}
                            />
                            {result.score !== undefined && result.score !== null && (
                              <Chip
                                size="small"
                                label={`Similarity: ${(result.score * 100).toFixed(1)}%`}
                                color={getScoreColor(result.score)}
                                sx={{ fontWeight: 600, fontSize: '0.75rem' }}
                              />
                            )}
                          </Box>
                          <Tooltip title="Quick View (Chunk & Full Text)">
                            <IconButton size="small" onClick={() => handleOpenQuickView(result)} sx={{ color: '#505081' }}>
                              <VisibilityIcon fontSize="small" />
                            </IconButton>
                          </Tooltip>
                        </Box>
                        <Typography variant="body2" color="textSecondary" sx={{ whiteSpace: 'pre-line', lineHeight: 1.55, backgroundColor: '#fcfcff', p: 1.5, borderRadius: '8px', border: '1px solid rgba(80, 80, 129, 0.1)' }}>
                          {result.text}
                        </Typography>
                      </CardContent>
                    </Card>
                  ))}
                </Box>
              ) : null}
            </Box>
          )}
        </div>
      </div>

      {/* QUICK VIEW MODAL */}
      <Dialog
        open={Boolean(viewDoc)}
        onClose={() => setViewDoc(null)}
        maxWidth="md"
        fullWidth
        aria-labelledby="quick-view-dialog-title"
        PaperProps={{
          sx: {
            m: { xs: 1.5, sm: 3 },
            width: { xs: 'calc(100% - 24px)', sm: 'auto' },
            borderRadius: { xs: 2, sm: 3 },
          },
        }}
      >
        {viewDoc && (
          <>
            <DialogTitle
              id="quick-view-dialog-title"
              sx={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                backgroundColor: '#f6f6fb',
                borderBottom: '1px solid rgba(134, 134, 172, 0.2)',
                pb: 1.5,
              }}
            >
              <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                <VisibilityIcon sx={{ color: '#505081' }} />
                <Typography variant="h6" fontWeight={700} sx={{ color: '#272757' }}>
                  {viewDoc.title}
                </Typography>
              </Box>
              <IconButton size="small" onClick={() => setViewDoc(null)}>
                <CloseIcon fontSize="small" />
              </IconButton>
            </DialogTitle>
            <DialogContent dividers sx={{ py: 2.5 }}>
              <Box sx={{ display: 'flex', gap: 1, mb: 2, flexWrap: 'wrap', alignItems: 'center' }}>
                <Chip size="small" variant="outlined" label={`ID: ${viewDoc.documentId || viewDoc.id}`} />
                {viewDoc.createdAt && (
                  <Chip
                    size="small"
                    variant="outlined"
                    label={`Ingested: ${new Date(viewDoc.createdAt).toLocaleString()}`}
                  />
                )}
                {viewDoc.totalChunks !== undefined && viewDoc.totalChunks > 0 && (
                  <Chip
                    size="small"
                    variant="outlined"
                    color="primary"
                    label={`${viewDoc.totalChunks} ${viewDoc.totalChunks === 1 ? 'Chunk' : 'Chunks'}`}
                    sx={{ fontWeight: 600 }}
                  />
                )}
                {activeTab === 3 && viewDoc.chunkIndex !== undefined && (
                  <Chip
                    size="small"
                    variant="outlined"
                    label={`Matched: Chunk ${(viewDoc.chunkIndex ?? 0) + 1}`}
                    sx={{ fontWeight: 600 }}
                  />
                )}
                {viewDoc.score !== undefined && viewDoc.score !== null && (
                  <Chip
                    size="small"
                    color={getScoreColor(viewDoc.score)}
                    label={`Similarity: ${(viewDoc.score * 100).toFixed(1)}%`}
                    sx={{ fontWeight: 600 }}
                  />
                )}
              </Box>

              {activeTab === 1 ? (
                <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
                  {viewDoc.previousQuestion && (
                    <Box sx={{ p: 1.5, backgroundColor: '#fef3c7', borderRadius: '8px', border: '1px solid #fde68a' }}>
                      <Typography variant="caption" sx={{ fontWeight: 700, color: '#92400e', display: 'block', mb: 0.5 }}>
                        Prior Conversation Turn Context:
                      </Typography>
                      <Typography variant="body2" sx={{ color: '#78350f' }}>
                        "{viewDoc.previousQuestion}"
                      </Typography>
                    </Box>
                  )}

                  <div>
                    <Typography variant="subtitle2" fontWeight={700} sx={{ color: '#272757', mb: 0.5 }}>
                      Question:
                    </Typography>
                    <Typography variant="body1" sx={{ color: '#1e293b', fontWeight: 500, mb: 1.5 }}>
                      {viewDoc.question || viewDoc.title}
                    </Typography>
                  </div>

                  <div>
                    <Typography variant="subtitle2" fontWeight={700} sx={{ color: '#272757', mb: 0.5 }}>
                      Verified SQL Query:
                    </Typography>
                    <Paper
                      variant="outlined"
                      sx={{
                        p: 2,
                        backgroundColor: '#0f172a',
                        color: '#f8fafc',
                        borderRadius: '8px',
                        fontFamily: 'monospace',
                        fontSize: '0.85rem',
                        lineHeight: 1.5,
                        whiteSpace: 'pre-wrap',
                        overflowX: 'auto',
                        maxHeight: 250,
                      }}
                    >
                      {viewDoc.sql || viewDoc.text}
                    </Paper>
                  </div>

                  {viewDoc.summary && (
                    <div>
                      <Typography variant="subtitle2" fontWeight={700} sx={{ color: '#272757', mb: 0.5 }}>
                        Clinical Summary &amp; Explanation:
                      </Typography>
                      <Paper
                        variant="outlined"
                        sx={{
                          p: 1.5,
                          backgroundColor: '#f8fafc',
                          borderRadius: '8px',
                          fontSize: '0.88rem',
                          color: '#334155',
                          lineHeight: 1.5,
                        }}
                      >
                        {viewDoc.summary}
                      </Paper>
                    </div>
                  )}
                </Box>
              ) : (
                <>
                  <Typography variant="subtitle2" fontWeight={700} sx={{ color: '#272757', mb: 1 }}>
                    {activeTab === 3
                      ? `Matched Semantic Chunk (Chunk ${(viewDoc.chunkIndex ?? 0) + 1} of ${viewDoc.totalChunks ?? 1}):`
                      : 'Full Document Content:'}
                  </Typography>

                  <Paper
                    variant="outlined"
                    sx={{
                      p: 2.5,
                      backgroundColor: '#fbfbfe',
                      borderRadius: '10px',
                      maxHeight: 380,
                      overflowY: 'auto',
                      fontFamily: 'inherit',
                      fontSize: '0.94rem',
                      lineHeight: 1.65,
                      whiteSpace: 'pre-wrap',
                      color: '#1a1a2e',
                      borderColor: 'rgba(80, 80, 129, 0.2)',
                    }}
                  >
                    {activeTab === 3 ? viewDoc.text : (viewDoc.fullDocument || viewDoc.text)}
                  </Paper>
                </>
              )}
            </DialogContent>
            <DialogActions sx={{ px: 3, py: 2, display: 'flex', justifyContent: 'space-between' }}>
              <Button
                size="small"
                startIcon={copied ? <CheckIcon color="success" /> : <ContentCopyIcon />}
                onClick={() =>
                  handleCopyText(
                    activeTab === 1
                      ? viewDoc.sql || viewDoc.text
                      : activeTab === 3
                      ? viewDoc.text
                      : viewDoc.fullDocument || viewDoc.text
                  )
                }
                color={copied ? 'success' : 'inherit'}
                sx={{ textTransform: 'none', fontWeight: 600 }}
              >
                {copied ? 'Copied to Clipboard!' : activeTab === 1 ? 'Copy SQL' : activeTab === 3 ? 'Copy Chunk Text' : 'Copy Full Document'}
              </Button>
              <Button
                onClick={() => setViewDoc(null)}
                variant="contained"
                sx={{
                  textTransform: 'none',
                  borderRadius: '8px',
                  fontWeight: 600,
                  background: '#505081',
                  color: '#ffffff !important',
                }}
              >
                <span style={{ color: '#ffffff' }}>Close</span>
              </Button>
            </DialogActions>
          </>
        )}
      </Dialog>

      {/* SINGLE DOCUMENT DELETE CONFIRMATION DIALOG */}
      <ConfirmDialog
        open={Boolean(docToDelete)}
        title={activeTab === 1 ? "Delete Verified Query Exemplar" : "Delete Stored Concept"}
        message={
          <span>
            Are you sure you want to delete <strong>"{docToDelete?.title}"</strong> from collection <strong>"{collection}"</strong>?
            {activeTab === 1 ? " The agent will no longer retrieve this query pattern for few-shot learning." : " This will permanently remove its semantic chunks from Qdrant."}
          </span>
        }
        onConfirm={handleConfirmDeleteDoc}
        onCancel={() => setDocToDelete(null)}
        isLoading={isDeletingDoc}
        confirmButtonColor="error"
        confirmButtonText={activeTab === 1 ? "Delete Exemplar" : "Delete Concept"}
        cancelButtonText="Cancel"
      />

      {/* CLEAR ALL DIALOG */}
      <ConfirmDialog
        open={confirmClearOpen}
        title={activeTab === 1 ? "Clear All Verified Exemplars" : "Clear Entire Vector Database"}
        message={
          <span>
            Are you sure you want to delete all stored vector representations in the{' '}
            <strong>{collection}</strong> collection? This action will permanently wipe all entries in this repository.
          </span>
        }
        onConfirm={handleConfirmClearAll}
        onCancel={() => setConfirmClearOpen(false)}
        isLoading={isClearing}
        confirmButtonColor="error"
        confirmButtonText="Clear All Data"
        cancelButtonText="Cancel"
      />
    </div>
  );
};

export default VectorIngestionPage;
