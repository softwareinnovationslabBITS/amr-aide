import { ScientificName, isOrganismField } from '../../components/common/ScientificName';
// Author: vishrut.bhushan
// Talk to Data page for conversational NL2SQL queries and multi-turn follow-ups

import React, { useCallback, useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  FormControl,
  IconButton,
  InputLabel,
  MenuItem,
  Select,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material';
import ChatBubbleOutlineIcon from '@mui/icons-material/ChatBubbleOutline';
import SendIcon from '@mui/icons-material/Send';
import RefreshIcon from '@mui/icons-material/Refresh';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined';
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined';
import HistoryIcon from '@mui/icons-material/History';
import AddIcon from '@mui/icons-material/Add';
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutline';
import DeleteSweepIcon from '@mui/icons-material/DeleteSweep';
import ThumbUpOutlinedIcon from '@mui/icons-material/ThumbUpOutlined';
import ThumbUpIcon from '@mui/icons-material/ThumbUp';
import ConfirmDialog from '../../components/ConfirmDialog';
import type { RootState, AppDispatch } from '../../store';
import type { ConversationSession, StoredTurn, TalkToDataDomain, TalkToDataResponse } from '../../types/talkToData';
import {
  clearQuery,
  setDomain,
  submitQueryRequest,
} from '../../store/slices/talkToDataSlice';
import { talkToDataService } from '../../services/talkToDataService';
import useNotification from '../../hooks/useNotification';
import './TalkToDataPage.css';

interface ChatTurn {
  id: string;
  question: string;
  response: TalkToDataResponse;
}

const DOMAIN_OPTIONS: TalkToDataDomain[] = ['SURVEILLANCE', 'CLINICAL'];

const TalkToDataPage: React.FC = () => {
  const dispatch = useDispatch<AppDispatch>();
  const { user } = useSelector((state: RootState) => state.auth);
  const isAdmin = user?.role === 'ADMIN';
  const { domain, isSubmitting, error, response } = useSelector((state: RootState) => state.talkToData);
  const { success: notifySuccess, error: notifyError } = useNotification();
  const [question, setQuestion] = useState('');
  const [followUpQuestion, setFollowUpQuestion] = useState('');
  const [chatHistory, setChatHistory] = useState<ChatTurn[]>([]);
  const [lastSubmittedQuestion, setLastSubmittedQuestion] = useState('');
  const [currentConversationId, setCurrentConversationId] = useState<string | null>(null);

  // Conversation History sessions
  const [sessions, setSessions] = useState<ConversationSession[]>([]);
  const [isLoadingSessions, setIsLoadingSessions] = useState(false);
  const [isLoadingTurns, setIsLoadingTurns] = useState(false);
  const [isSidebarOpen, setIsSidebarOpen] = useState(() =>
    typeof window !== 'undefined' ? window.innerWidth > 900 : true
  );
  const [feedbackMap, setFeedbackMap] = useState<Record<string, boolean>>({});
  const [confirmClearAllOpen, setConfirmClearAllOpen] = useState(false);
  const [isClearingAll, setIsClearingAll] = useState(false);

  const handleClearAllHistory = async () => {
    setIsClearingAll(true);
    try {
      await talkToDataService.deleteAllConversations();
      setSessions([]);
      handleClear();
      notifySuccess('All conversations cleared');
      setConfirmClearAllOpen(false);
    } catch (e: any) {
      notifyError('Failed to clear conversation history');
    } finally {
      setIsClearingAll(false);
    }
  };

  const handleFeedback = async (
    turnId: string,
    questionText: string,
    sqlText: string,
    turnDomain: string,
    summaryText?: string,
    previousQuestionText?: string,
    previousSqlText?: string
  ) => {
    try {
      setFeedbackMap((prev) => ({ ...prev, [turnId]: true }));
      await talkToDataService.submitFeedback({
        turnId,
        helpful: true,
        question: questionText,
        sql: sqlText,
        domain: turnDomain,
        summary: summaryText,
        previousQuestion: previousQuestionText,
        previousSql: previousSqlText,
      });
      notifySuccess('Feedback saved: Indexed as verified few-shot exemplar');
    } catch (err: any) {
      notifyError(err.message || 'Failed to submit feedback');
    }
  };

  const loadSessions = useCallback(async () => {
    setIsLoadingSessions(true);
    try {
      const data = await talkToDataService.listConversations();
      setSessions(data || []);
    } catch (e) {
      console.warn('Failed to load past conversations', e);
    } finally {
      setIsLoadingSessions(false);
    }
  }, []);

  useEffect(() => {
    loadSessions();
  }, [loadSessions]);

  // Append new response to history when received
  useEffect(() => {
    if (response && lastSubmittedQuestion) {
      if (response.conversationId) {
        setCurrentConversationId(response.conversationId);
      }
      setChatHistory((prev) => {
        // Prevent duplicate appending
        if (prev.length > 0 && prev[prev.length - 1].question === lastSubmittedQuestion && prev[prev.length - 1].response === response) {
          return prev;
        }
        return [
          ...prev,
          {
            id: Date.now().toString(),
            question: lastSubmittedQuestion,
            response,
          },
        ];
      });
      setLastSubmittedQuestion('');
      setFollowUpQuestion('');
      loadSessions();
    }
  }, [response, lastSubmittedQuestion, loadSessions]);

  const handleSubmitInitial = useCallback(() => {
    if (!question.trim()) return;
    const q = question.trim();
    setLastSubmittedQuestion(q);
    dispatch(submitQueryRequest({
      domain,
      question: q,
      conversationId: currentConversationId || undefined,
    }));
  }, [dispatch, domain, question, currentConversationId]);

  const handleSubmitFollowUp = useCallback(() => {
    if (!followUpQuestion.trim() || chatHistory.length === 0) return;
    const latestTurn = chatHistory[chatHistory.length - 1];
    const q = followUpQuestion.trim();
    setLastSubmittedQuestion(q);
    dispatch(
      submitQueryRequest({
        domain,
        question: q,
        previousQuestion: latestTurn.question,
        previousSql: latestTurn.response.sql,
        conversationId: currentConversationId || latestTurn.response.conversationId,
      })
    );
  }, [dispatch, domain, followUpQuestion, chatHistory, currentConversationId]);

  const handleClear = useCallback(() => {
    setQuestion('');
    setFollowUpQuestion('');
    setChatHistory([]);
    setLastSubmittedQuestion('');
    setCurrentConversationId(null);
    dispatch(clearQuery());
  }, [dispatch]);

  const handleSelectSession = async (session: ConversationSession) => {
    if (session.id === currentConversationId) return;
    setIsLoadingTurns(true);
    try {
      const turns = await talkToDataService.getConversationTurns(session.id);
      const mappedTurns: ChatTurn[] = turns.map((t: StoredTurn) => {
        let columns: string[] = [];
        let rows: Array<Record<string, unknown>> = [];
        let contextInfo: any = undefined;
        try {
          if (t.resultColumns) {
            columns = typeof t.resultColumns === 'string' ? JSON.parse(t.resultColumns) : t.resultColumns;
          }
        } catch (e) {}
        try {
          if (t.resultRows) {
            rows = typeof t.resultRows === 'string' ? JSON.parse(t.resultRows) : t.resultRows;
          }
        } catch (e) {}
        try {
          if (t.contextInfo) {
            contextInfo = typeof t.contextInfo === 'string' ? JSON.parse(t.contextInfo) : t.contextInfo;
          }
        } catch (e) {}
        return {
          id: t.id,
          question: t.question,
          response: {
            domain: session.domain,
            sql: t.generatedSql || '',
            columns: Array.isArray(columns) ? columns : [],
            rows: Array.isArray(rows) ? rows : [],
            summary: t.summary || '',
            elapsedMs: t.elapsedMs || 0,
            conversationId: t.conversationId,
            contextInfo,
          },
        };
      });
      dispatch(setDomain(session.domain));
      setCurrentConversationId(session.id);
      setChatHistory(mappedTurns);
      setQuestion('');
      setFollowUpQuestion('');
      dispatch(clearQuery());
      if (typeof window !== 'undefined' && window.innerWidth <= 900) {
        setIsSidebarOpen(false);
      }
    } catch (e: any) {
      notifyError('Failed to load conversation history');
    } finally {
      setIsLoadingTurns(false);
    }
  };

  const handleDeleteSession = async (e: React.MouseEvent, sessionId: string) => {
    e.stopPropagation();
    try {
      await talkToDataService.deleteConversation(sessionId);
      setSessions((prev) => prev.filter((s) => s.id !== sessionId));
      if (currentConversationId === sessionId) {
        handleClear();
      }
      notifySuccess('Conversation deleted');
    } catch (e: any) {
      notifyError('Failed to delete conversation');
    }
  };

  const handleDomainChange = useCallback(
    (value: TalkToDataDomain) => {
      dispatch(setDomain(value));
      handleClear();
    },
    [dispatch, handleClear]
  );

  const formatSessionDate = (dateStr: string) => {
    if (!dateStr) return '';
    try {
      const d = new Date(dateStr);
      return d.toLocaleDateString(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' });
    } catch {
      return dateStr;
    }
  };

  const renderFormattedSummary = (summaryText: string) => {
    if (!summaryText) return null;

    const lines = summaryText.split('\n');
    const elements: React.ReactNode[] = [];
    let currentListItems: React.ReactNode[] = [];
    let listType: 'ul' | 'ol' | null = null;

    const formatInline = (str: string): React.ReactNode => {
      const parts = str.split(/(\*\*.*?\*\*|\*.*?\*|`.*?`)/g);
      return parts.map((part, i) => {
        if (part.startsWith('**') && part.endsWith('**')) {
          return <strong key={i} style={{ color: '#272757', fontWeight: 600 }}>{part.slice(2, -2)}</strong>;
        }
        if (part.startsWith('*') && part.endsWith('*')) {
          return <em key={i}>{part.slice(1, -1)}</em>;
        }
        if (part.startsWith('`') && part.endsWith('`')) {
          return (
            <code
              key={i}
              style={{
                backgroundColor: '#f0f0f8',
                padding: '2px 6px',
                borderRadius: '4px',
                fontSize: '0.9em',
                color: '#505081',
              }}
            >
              {part.slice(1, -1)}
            </code>
          );
        }
        return part;
      });
    };

    const flushList = () => {
      if (currentListItems.length > 0) {
        if (listType === 'ol') {
          elements.push(
            <ol key={`ol-${elements.length}`} style={{ margin: '6px 0', paddingLeft: '22px' }}>
              {currentListItems}
            </ol>
          );
        } else {
          elements.push(
            <ul key={`ul-${elements.length}`} style={{ margin: '6px 0', paddingLeft: '22px' }}>
              {currentListItems}
            </ul>
          );
        }
        currentListItems = [];
        listType = null;
      }
    };

    lines.forEach((line, idx) => {
      const trimmed = line.trim();
      if (!trimmed) {
        flushList();
        return;
      }

      const numberedMatch = trimmed.match(/^(\d+)\.\s+(.*)$/);
      if (numberedMatch) {
        if (listType !== 'ol') flushList();
        listType = 'ol';
        currentListItems.push(
          <li key={idx} style={{ marginBottom: '4px', lineHeight: 1.5 }}>
            {formatInline(numberedMatch[2])}
          </li>
        );
        return;
      }

      const bulletMatch = trimmed.match(/^[-*•]\s+(.*)$/);
      if (bulletMatch) {
        if (listType !== 'ul') flushList();
        listType = 'ul';
        currentListItems.push(
          <li key={idx} style={{ marginBottom: '4px', lineHeight: 1.5 }}>
            {formatInline(bulletMatch[1])}
          </li>
        );
        return;
      }

      flushList();
      elements.push(
        <p key={idx} style={{ margin: '6px 0', lineHeight: 1.6, color: '#333333' }}>
          {formatInline(trimmed)}
        </p>
      );
    });

    flushList();
    return <div className="talk-data-formatted-summary">{elements}</div>;
  };

  return (
    <div className="talk-data-container">
      <div className="talk-data-content">
        <div className="talk-data-title-row">
          <ChatBubbleOutlineIcon sx={{ fontSize: 30, color: '#505081' }} />
          <h1 className="talk-data-title">Talk to Data</h1>
          <Box sx={{ ml: 'auto', display: 'flex', gap: 1 }}>
            <Button
              size="small"
              variant={isSidebarOpen ? 'contained' : 'outlined'}
              onClick={() => setIsSidebarOpen((v) => !v)}
              startIcon={<HistoryIcon />}
              sx={{
                textTransform: 'none',
                fontWeight: 600,
                borderRadius: '8px',
                px: 1.5,
                borderColor: '#8686ac !important',
                color: isSidebarOpen ? '#ffffff !important' : '#505081 !important',
                background: isSidebarOpen ? '#505081 !important' : 'transparent',
              }}
            >
              History {sessions.length > 0 ? `(${sessions.length})` : ''}
            </Button>
          </Box>
        </div>
        <p className="talk-data-subtitle">
          Ask questions across Surveillance and Clinical datasets with multi-turn conversational follow-ups
        </p>

        <Alert
          severity="info"
          icon={<WarningAmberOutlinedIcon sx={{ fontSize: 22, color: '#d32f2f' }} />}
          sx={{
            mb: 3,
            mt: 1,
            borderRadius: '10px',
            backgroundColor: '#f5f5f9',
            border: '1px solid #dfe0eb',
            borderLeft: '5px solid #d32f2f',
            color: '#505081',
            fontSize: '0.86rem',
            lineHeight: 1.55,
            boxShadow: '0 1px 4px rgba(39, 39, 87, 0.06)',
            padding: '10px 16px',
            alignItems: 'flex-start',
            '& .MuiAlert-message': {
              width: '100%',
              color: '#505081',
              pt: 0.2,
            },
          }}
        >
          <strong style={{ color: '#272757', fontWeight: 700 }}>Medical &amp; Surveillance Notice:</strong>{' '}
          Information and analytics generated here are sourced from aggregated Surveillance datasets and microbiological standards. This tool is designed strictly for epidemiological research and clinical analytics. Always consult a qualified medical professional or clinical microbiologist before making any clinical, diagnostic, or prescription decisions.
        </Alert>

        <div className="talk-data-layout">
          {/* History Sidebar */}
          {isSidebarOpen && (
            <aside className="talk-data-sidebar">
              <div className="talk-data-sidebar-header">
                <div className="talk-data-sidebar-title">
                  <HistoryIcon sx={{ fontSize: 20, color: '#505081' }} />
                  <span>Chat History</span>
                </div>
                <Box sx={{ display: 'flex', gap: 0.6, alignItems: 'center' }}>
                  <Tooltip title="Clear all conversation history">
                    <span>
                      <Button
                        size="small"
                        variant="outlined"
                        color="error"
                        startIcon={<DeleteSweepIcon sx={{ fontSize: 16 }} />}
                        onClick={() => setConfirmClearAllOpen(true)}
                        disabled={sessions.length === 0}
                        sx={{
                          textTransform: 'none',
                          fontSize: '11px',
                          fontWeight: 600,
                          borderRadius: '6px',
                          whiteSpace: 'nowrap',
                          minWidth: 'auto',
                          py: 0.3,
                          px: 0.8,
                          lineHeight: 1.2,
                          '& .MuiButton-startIcon': { mr: 0.4, ml: 0 },
                        }}
                      >
                        Clear All
                      </Button>
                    </span>
                  </Tooltip>
                  <Tooltip title="Start a new chat">
                    <Button
                      size="small"
                      variant="outlined"
                      startIcon={<AddIcon sx={{ fontSize: 16 }} />}
                      onClick={handleClear}
                      sx={{
                        textTransform: 'none',
                        fontSize: '11px',
                        fontWeight: 600,
                        borderRadius: '6px',
                        borderColor: '#8686ac !important',
                        color: '#505081 !important',
                        whiteSpace: 'nowrap',
                        minWidth: 'auto',
                        py: 0.3,
                        px: 0.8,
                        lineHeight: 1.2,
                        '& .MuiButton-startIcon': { mr: 0.4, ml: 0 },
                      }}
                    >
                      New
                    </Button>
                  </Tooltip>
                </Box>
              </div>

              <div className="talk-data-sidebar-list">
                {isLoadingSessions ? (
                  <Box sx={{ display: 'flex', justifyContent: 'center', p: 3 }}>
                    <CircularProgress size={24} />
                  </Box>
                ) : sessions.length === 0 ? (
                  <div className="talk-data-sidebar-empty">
                    No past conversations found. Ask your first clinical query to begin!
                  </div>
                ) : (
                  sessions.map((sess) => {
                    const isActive = sess.id === currentConversationId;
                    return (
                      <div
                        key={sess.id}
                        className={`talk-data-session-item ${isActive ? 'active' : ''}`}
                        onClick={() => handleSelectSession(sess)}
                      >
                        <div className="talk-data-session-top">
                          <span className="talk-data-session-title" title={sess.title}>
                            {sess.title}
                          </span>
                          <Tooltip title="Delete conversation">
                            <IconButton
                              size="small"
                              className="talk-data-session-delete"
                              onClick={(e) => handleDeleteSession(e, sess.id)}
                            >
                              <DeleteOutlineIcon sx={{ fontSize: 16 }} />
                            </IconButton>
                          </Tooltip>
                        </div>
                        <div className="talk-data-session-meta">
                          <Chip
                            size="small"
                            label={sess.domain}
                            sx={{
                              height: '18px',
                              fontSize: '10px',
                              fontWeight: 700,
                              backgroundColor: sess.domain === 'SURVEILLANCE' ? '#eef2ff' : '#ecfdf5',
                              color: sess.domain === 'SURVEILLANCE' ? '#3730a3' : '#065f46',
                            }}
                          />
                          <span>{formatSessionDate(sess.updatedAt || sess.createdAt)}</span>
                        </div>
                      </div>
                    );
                  })
                )}
              </div>
            </aside>
          )}

          {/* Main Panel */}
          <main className="talk-data-main-panel">
            {isLoadingTurns ? (
              <Box sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '300px' }}>
                <CircularProgress size={32} />
              </Box>
            ) : chatHistory.length === 0 ? (
              <div className="talk-data-card">
                <div className="talk-data-card-header">
                  <h2>Ask a Question</h2>
                  <p>Choose a domain and describe the clinical insight you need</p>
                </div>

                <div className="talk-data-form">
                  <FormControl size="small" className="talk-data-domain">
                    <InputLabel id="talk-data-domain-label">Domain</InputLabel>
                    <Select
                      labelId="talk-data-domain-label"
                      value={domain}
                      label="Domain"
                      onChange={(e) => handleDomainChange(e.target.value as TalkToDataDomain)}
                    >
                      {DOMAIN_OPTIONS.map((opt) => (
                        <MenuItem key={opt} value={opt}>
                          {opt === 'SURVEILLANCE' ? 'Surveillance' : opt === 'CLINICAL' ? 'Clinical' : opt}
                        </MenuItem>
                      ))}
                    </Select>
                  </FormControl>

                  <TextField
                    className="talk-data-question"
                    label="What clinical question do you want to explore?"
                    value={question}
                    onChange={(e) => setQuestion(e.target.value)}
                    multiline
                    minRows={2}
                    maxRows={5}
                    size="small"
                  />
                </div>

                <div className="talk-data-actions">
                  <Button
                    variant="contained"
                    onClick={handleSubmitInitial}
                    disabled={!question.trim() || isSubmitting}
                    startIcon={isSubmitting ? <CircularProgress size={18} color="inherit" /> : <ChatBubbleOutlineIcon sx={{ color: 'inherit' }} />}
                    sx={{
                      textTransform: 'none',
                      fontWeight: 600,
                      fontSize: '14px',
                      borderRadius: '10px',
                      padding: '10px 28px',
                      color: '#ffffff !important',
                      background: '#505081 !important',
                      '&:hover': { background: '#3f3f6d !important' },
                      '&.Mui-disabled': {
                        background: '#b0b0c8 !important',
                        color: 'rgba(255, 255, 255, 0.8) !important',
                      },
                    }}
                  >
                    {isSubmitting ? 'Running Query...' : 'Run Query'}
                  </Button>
                  <Button
                    variant="outlined"
                    onClick={handleClear}
                    sx={{
                      textTransform: 'none',
                      fontWeight: 600,
                      fontSize: '14px',
                      borderRadius: '10px',
                      padding: '10px 28px',
                      color: '#505081 !important',
                      borderColor: '#8686AC !important',
                      '&:hover': {
                        borderColor: '#505081 !important',
                        backgroundColor: 'rgba(80, 80, 129, 0.08) !important',
                        color: '#272757 !important',
                      },
                    }}
                  >
                    Clear
                  </Button>
                </div>

                {error && (
                  <Box className="talk-data-error">
                    <Typography variant="body2" sx={{ color: '#d32f2f' }}>
                      {error}
                    </Typography>
                  </Box>
                )}
              </div>
            ) : (
              <div className="talk-data-thread">
                <div className="talk-data-thread-header">
                  <div className="talk-data-thread-domain">
                    <span className="talk-data-results-pill">{domain} Active Session</span>
                  </div>
                  <Button
                    variant="outlined"
                    size="small"
                    onClick={handleClear}
                    startIcon={<RefreshIcon sx={{ color: 'inherit' }} />}
                    sx={{
                      textTransform: 'none',
                      fontWeight: 600,
                      fontSize: '13px',
                      color: '#505081 !important',
                      borderColor: '#8686AC !important',
                      '&:hover': {
                        borderColor: '#505081 !important',
                        backgroundColor: 'rgba(80, 80, 129, 0.08) !important',
                        color: '#272757 !important',
                      },
                    }}
                  >
                    New Conversation
                  </Button>
                </div>

                {chatHistory.map((turn, index) => (
                  <div key={turn.id} className="talk-data-turn">
                    <div className="talk-data-turn-question">
                      <div className="talk-data-turn-badge">Q{index + 1}</div>
                      <div className="talk-data-turn-text">{turn.question}</div>
                    </div>

                    <div className="talk-data-results">
                      <div className="talk-data-summary-card">
                        <h3>Summary</h3>
                        {renderFormattedSummary(turn.response.summary)}
                        {turn.response.warnings && turn.response.warnings.length > 0 && (
                          <div className="talk-data-warnings">
                            {turn.response.warnings.map((warning, idx) => (
                              <span key={idx} className="talk-data-warning-chip">
                                {warning}
                              </span>
                            ))}
                          </div>
                        )}
                      </div>

                      {/* Minimized Model Context & Knowledge Inspector */}
                      {turn.response.contextInfo && (
                        <Accordion
                          defaultExpanded={false}
                          disableGutters
                          sx={{
                            backgroundColor: '#fbfbfd',
                            border: '1px solid #e2e2ec',
                            borderRadius: '10px !important',
                            boxShadow: 'none',
                            '&:before': { display: 'none' },
                            mb: 2,
                          }}
                        >
                          <AccordionSummary
                            expandIcon={<ExpandMoreIcon sx={{ color: '#505081' }} />}
                            sx={{ minHeight: '44px', px: 2 }}
                          >
                            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap' }}>
                              <InfoOutlinedIcon sx={{ fontSize: 18, color: '#505081' }} />
                              <Typography sx={{ fontSize: '13px', fontWeight: 600, color: '#272757' }}>
                                Model Context & Knowledge Retrieved
                              </Typography>
                              {turn.response.contextInfo.toolCalls && turn.response.contextInfo.toolCalls.length > 0 ? (
                                <Chip
                                  size="small"
                                  label={`${turn.response.contextInfo.toolCalls.length} Tool ${turn.response.contextInfo.toolCalls.length === 1 ? 'Call' : 'Calls'}`}
                                  sx={{ height: '22px', fontSize: '11px', backgroundColor: '#eef2ff', color: '#3730a3', fontWeight: 600 }}
                                />
                              ) : (
                                <Chip
                                  size="small"
                                  label="Direct Schema Synthesis"
                                  sx={{ height: '22px', fontSize: '11px', backgroundColor: '#f5f5f9', color: '#505081', fontWeight: 600 }}
                                />
                              )}
                              {turn.response.contextInfo.defaultContext?.tablesLoaded && (
                                <Chip
                                  size="small"
                                  label={`${turn.response.contextInfo.defaultContext.tablesLoaded.length} Tables Injected`}
                                  sx={{ height: '22px', fontSize: '11px', backgroundColor: '#f5f5fa', color: '#505081' }}
                                />
                              )}
                            </Box>
                          </AccordionSummary>
                          <AccordionDetails sx={{ px: 2, pt: 0, pb: 2, borderTop: '1px solid #ececf5' }}>
                            {/* Default Pre-Injected Context */}
                            <Box sx={{ mt: 1, mb: 1.5 }}>
                              <Typography sx={{ fontSize: '12px', fontWeight: 700, color: '#505081', textTransform: 'uppercase', letterSpacing: '0.5px', mb: 0.5 }}>
                                Pre-Injected Context
                              </Typography>
                              <Typography sx={{ fontSize: '12.5px', color: '#444' }}>
                                <strong>Domain:</strong> {turn.response.contextInfo.defaultContext?.domain || turn.response.domain}
                              </Typography>
                              {turn.response.contextInfo.defaultContext?.groundedDbValues && (
                                <Typography sx={{ fontSize: '12.5px', color: '#444', mt: 0.5 }}>
                                  <strong>Auto-Grounded Values:</strong> {turn.response.contextInfo.defaultContext.groundedDbValues}
                                </Typography>
                              )}
                              {Array.isArray(turn.response.contextInfo.defaultContext?.tablesLoaded) && turn.response.contextInfo.defaultContext.tablesLoaded.length > 0 && (
                                <Typography sx={{ fontSize: '12.5px', color: '#444', mt: 0.5 }}>
                                  <strong>Schema Tables:</strong> {turn.response.contextInfo.defaultContext.tablesLoaded.join(', ')}
                                </Typography>
                              )}
                            </Box>

                            {/* Tool Calls & Chunks */}
                            {Array.isArray(turn.response.contextInfo.toolCalls) && turn.response.contextInfo.toolCalls.length > 0 ? (
                              <Box sx={{ mt: 1.5 }}>
                                <Typography sx={{ fontSize: '12px', fontWeight: 700, color: '#505081', textTransform: 'uppercase', letterSpacing: '0.5px', mb: 0.8 }}>
                                  Autonomous Tool Executions & Knowledge Grounding
                                </Typography>
                                {turn.response.contextInfo.toolCalls.map((tc, idx) => (
                                  <Box key={idx} sx={{ p: 1.2, mb: 1, backgroundColor: '#ffffff', borderRadius: '6px', border: '1px solid #e8e8f0' }}>
                                    <Typography sx={{ fontSize: '12.5px', fontWeight: 600, color: '#272757' }}>
                                      Round {tc.turn}: <code>{tc.toolName}</code>{' '}
                                      {Array.isArray(tc.keywords) && tc.keywords.length > 0
                                        ? `(Keywords: ${tc.keywords.join(', ')})`
                                        : tc.table
                                        ? `(Table: ${tc.table}${tc.column ? `, Column: ${tc.column}` : ''})`
                                        : ''}
                                    </Typography>
                                    {Array.isArray(tc.chunks) && tc.chunks.length > 0 ? (
                                      <Box sx={{ mt: 0.8, display: 'flex', flexDirection: 'column', gap: 0.6 }}>
                                        {tc.chunks.map((ch, cidx) => (
                                          <Box key={cidx} sx={{ p: 1, backgroundColor: '#f8f9fa', borderRadius: '4px', borderLeft: '3px solid #505081' }}>
                                            <Box sx={{ display: 'flex', justifyContent: 'space-between', mb: 0.4 }}>
                                              <Typography sx={{ fontSize: '11.5px', fontWeight: 700, color: '#272757' }}>
                                                {ch.title} ({ch.section})
                                              </Typography>
                                              {ch.score && (
                                                <Chip
                                                  size="small"
                                                  label={`Score: ${ch.score.toFixed(3)}`}
                                                  sx={{ height: '18px', fontSize: '10px', backgroundColor: '#e2e8f0' }}
                                                />
                                              )}
                                            </Box>
                                            <Typography sx={{ fontSize: '11.5px', color: '#555', fontStyle: 'italic' }}>
                                              "{ch.preview}"
                                            </Typography>
                                          </Box>
                                        ))}
                                      </Box>
                                    ) : (
                                      <Typography sx={{ fontSize: '12px', color: '#888', mt: 0.5 }}>
                                        {tc.toolName === 'search_knowledge' ? 'No knowledge chunks matched.' : 'Schema inspection completed.'}
                                      </Typography>
                                    )}
                                  </Box>
                                ))}
                              </Box>
                            ) : null}

                            {/* Self-Correction & Repair Cycles */}
                            <Box sx={{ mt: 1.5, pt: 1, borderTop: '1px solid #ececf5', display: 'flex', gap: 3 }}>
                              <Typography sx={{ fontSize: '12px', color: '#505081' }}>
                                <strong>Self-Repair Attempts:</strong> {turn.response.contextInfo.sqlAttempts || 1}
                              </Typography>
                              <Typography sx={{ fontSize: '12px', color: '#505081' }}>
                                <strong>Domain Protection:</strong> {turn.response.contextInfo.guardrailPassed ? 'Passed' : 'N/A'}
                              </Typography>
                            </Box>
                          </AccordionDetails>
                        </Accordion>
                      )}

                      <div className="talk-data-sql-card">
                        <div className="talk-data-sql-header">
                          <span className="talk-data-label">Generated SQL</span>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                            <span className="talk-data-timing">{turn.response.elapsedMs} ms</span>
                            {isAdmin && (
                              <Tooltip title={feedbackMap[turn.id] ? "Approved as verified exemplar" : "Approve as verified few-shot exemplar"}>
                                <IconButton
                                  size="small"
                                  onClick={() =>
                                    handleFeedback(
                                      turn.id,
                                      turn.question,
                                      turn.response.sql,
                                      turn.response.domain || domain,
                                      turn.response.summary,
                                      index > 0 ? chatHistory[index - 1].question : undefined,
                                      index > 0 ? chatHistory[index - 1].response.sql : undefined
                                    )
                                  }
                                  sx={{
                                    color: feedbackMap[turn.id] ? '#505081 !important' : '#8686AC !important',
                                    padding: '3px',
                                    '&:hover': { color: '#505081 !important', backgroundColor: 'rgba(39, 39, 87, 0.06)' },
                                  }}
                                >
                                  {feedbackMap[turn.id] ? <ThumbUpIcon sx={{ fontSize: 16 }} /> : <ThumbUpOutlinedIcon sx={{ fontSize: 16 }} />}
                                </IconButton>
                              </Tooltip>
                            )}
                          </div>
                        </div>
                        <pre className="talk-data-sql-code">
                          <code>{turn.response.sql}</code>
                        </pre>
                      </div>

                      {turn.response.rows && turn.response.rows.length > 0 ? (
                        <div className="talk-data-table-card">
                          <div className="talk-data-table-header">
                            <span className="talk-data-label">
                              Rows ({turn.response.rows.length})
                            </span>
                          </div>
                          <div className="talk-data-table-container">
                            <table className="talk-data-table">
                              <thead>
                                <tr>
                                  {turn.response.columns.map((col) => (
                                    <th key={col}>{col}</th>
                                  ))}
                                </tr>
                              </thead>
                              <tbody>
                                {turn.response.rows.map((row, rIdx) => (
                                  <tr key={rIdx}>
                                    {turn.response.columns.map((col) => (
                                      <td key={col}>{isOrganismField(col) ? <ScientificName value={row[col]} /> : String(row[col] ?? '')}</td>
                                    ))}
                                  </tr>
                                ))}
                              </tbody>
                            </table>
                          </div>
                        </div>
                      ) : (
                        <div className="talk-data-empty-card">
                          <p>No rows returned for this query</p>
                        </div>
                      )}
                    </div>
                  </div>
                ))}

                {/* Follow-up Section */}
                <div className="talk-data-followup-card">
                  <h3>Ask a Follow-up Question</h3>
                  <p className="talk-data-followup-hint">
                    Refine, filter, or slice the previous results while maintaining context
                  </p>

                  <div className="talk-data-followup-row">
                    <TextField
                      value={followUpQuestion}
                      onChange={(e) => setFollowUpQuestion(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' && !e.shiftKey) {
                          e.preventDefault();
                          handleSubmitFollowUp();
                        }
                      }}
                      size="small"
                      fullWidth
                    />
                    <Button
                      variant="contained"
                      onClick={handleSubmitFollowUp}
                      disabled={!followUpQuestion.trim() || isSubmitting}
                      startIcon={isSubmitting ? <CircularProgress size={18} color="inherit" /> : <SendIcon sx={{ color: 'inherit' }} />}
                      sx={{
                        textTransform: 'none',
                        fontWeight: 600,
                        borderRadius: '8px',
                        padding: '8px 22px',
                        whiteSpace: 'nowrap',
                        color: '#ffffff !important',
                        background: '#505081 !important',
                        '&:hover': { background: '#3f3f6d !important' },
                        '&.Mui-disabled': {
                          background: '#b0b0c8 !important',
                          color: 'rgba(255, 255, 255, 0.8) !important',
                        },
                      }}
                    >
                      {isSubmitting ? 'Thinking...' : 'Follow Up'}
                    </Button>
                  </div>
                </div>
              </div>
            )}
          </main>
        </div>
      </div>

      <ConfirmDialog
        open={confirmClearAllOpen}
        title="Clear All Chat History?"
        message="This will permanently delete all your conversation sessions. This action cannot be undone."
        onConfirm={handleClearAllHistory}
        onCancel={() => setConfirmClearAllOpen(false)}
        isLoading={isClearingAll}
        confirmButtonColor="error"
        confirmButtonText="Clear All"
        cancelButtonText="Cancel"
      />
    </div>
  );
};

export default TalkToDataPage;
