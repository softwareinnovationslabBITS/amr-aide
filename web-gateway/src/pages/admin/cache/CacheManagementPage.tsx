// Author: vishrut.bhushan
// Redis cache management with per-domain clear actions

import React, { useEffect, useRef, useState } from 'react';
import BiotechIcon from '@mui/icons-material/Biotech';
import MedicalInformationIcon from '@mui/icons-material/MedicalInformation';
import HubIcon from '@mui/icons-material/Hub';
import DeleteSweepIcon from '@mui/icons-material/DeleteSweep';
import ConfirmDialog from '../../../components/ConfirmDialog';
import useNotification from '../../../hooks/useNotification';
import { cacheService } from '../../../services/cacheService';
import type { CacheType } from '../../../types/admin';
import '../../HomePage.css';
import '../../../styles/admin/AdminPage.css';

/** Cache management page with per-domain clear actions. */
const CacheManagementPage: React.FC = () => {
  const { success, error, warning, info } = useNotification();
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [selectedCache, setSelectedCache] = useState<CacheType | null>(null);
  const [isClearing, setIsClearing] = useState(false);
  const [lastClearedAt, setLastClearedAt] = useState<Record<CacheType, string>>({
    SURVEILLANCE: '',
    CLINICAL: '',
    GENOMIC: '',
  });
  const [isLoadingTimestamps, setIsLoadingTimestamps] = useState(false);
  const surveillanceStreamCleanupRef = useRef<(() => void) | null>(null);
  const clinicalStreamCleanupRef = useRef<(() => void) | null>(null);

  const stopSurveillanceStream = () => {
    if (surveillanceStreamCleanupRef.current) {
      surveillanceStreamCleanupRef.current();
      surveillanceStreamCleanupRef.current = null;
    }
  };

  const stopClinicalStream = () => {
    if (clinicalStreamCleanupRef.current) {
      clinicalStreamCleanupRef.current();
      clinicalStreamCleanupRef.current = null;
    }
  };

  const handleClearClick = (cacheType: CacheType) => {
    setSelectedCache(cacheType);
    setConfirmOpen(true);
  };

  const formatLastCleared = (value: string) => {
    const parsed = new Date(value);
    if (Number.isNaN(parsed.getTime())) return value;
    return parsed.toLocaleString('en-US', {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });
  };

  const getLastClearedDisplay = (value: string) => {
    if (!value || !value.trim()) {
      return 'Not available';
    }
    return formatLastCleared(value);
  };

  const monitorSurveillanceCacheOperation = (operationId: string) => {
    stopSurveillanceStream();

    surveillanceStreamCleanupRef.current = cacheService.streamSurveillanceCacheOperation(
      operationId,
      (operation) => {
        if (operation.lastClearedAt) {
          setLastClearedAt((current) => ({ ...current, SURVEILLANCE: operation.lastClearedAt || current.SURVEILLANCE }));
        }
        if (operation.status === 'success') {
          success(operation.message || 'Surveillance Cache completed successfully.');
          stopSurveillanceStream();
          return false;
        }

        if (operation.status === 'failed') {
          error(operation.message || 'Surveillance Cache failed.');
          stopSurveillanceStream();
          return false;
        }

        return true;
      },
      (err) => {
        stopSurveillanceStream();
        warning(err.message || 'Surveillance Cache stream interrupted.');
      }
    );
  };

  const monitorClinicalCacheOperation = (operationId: string) => {
    stopClinicalStream();

    clinicalStreamCleanupRef.current = cacheService.streamClinicalCacheOperation(
      operationId,
      (operation) => {
        if (operation.lastClearedAt) {
          setLastClearedAt((current) => ({ ...current, CLINICAL: operation.lastClearedAt || current.CLINICAL }));
        }
        if (operation.status === 'success') {
          success(operation.message || 'Clinical Cache completed successfully.');
          stopClinicalStream();
          return false;
        }

        if (operation.status === 'failed') {
          error(operation.message || 'Clinical Cache failed.');
          stopClinicalStream();
          return false;
        }

        return true;
      },
      (err) => {
        stopClinicalStream();
        warning(err.message || 'Clinical Cache stream interrupted.');
      }
    );
  };

  const handleConfirmClear = async () => {
    if (!selectedCache) return;

    setIsClearing(true);
    try {
      let result;
      switch (selectedCache) {
        case 'SURVEILLANCE':
          result = await cacheService.clearSurveillanceCache();
          if (result.lastClearedAt) setLastClearedAt((current) => ({ ...current, SURVEILLANCE: result.lastClearedAt || current.SURVEILLANCE }));
          if (result.operationId) {
            info('Surveillance cache maintenance started in background. You can continue using the app.');
            monitorSurveillanceCacheOperation(result.operationId);
          }
          break;
        case 'CLINICAL':
          result = await cacheService.clearClinicalCache();
          if (result.lastClearedAt) setLastClearedAt((current) => ({ ...current, CLINICAL: result.lastClearedAt || current.CLINICAL }));
          if (result.operationId) {
            info('Clinical cache maintenance started in background. You can continue using the app.');
            monitorClinicalCacheOperation(result.operationId);
          }
          break;
        case 'GENOMIC':
          result = await cacheService.clearGenomicCache();
          break;
      }

      if (selectedCache === 'GENOMIC') {
        success(result?.message || 'Genomic cache maintenance completed successfully.');
      }
    } catch (err: any) {
      error(err.message || `Error clearing ${selectedCache} cache`);
    } finally {
      setIsClearing(false);
      setConfirmOpen(false);
      setSelectedCache(null);
    }
  };

  useEffect(() => () => {
    stopSurveillanceStream();
    stopClinicalStream();
  }, []);

  useEffect(() => {
    const loadCacheTimestamps = async () => {
      setIsLoadingTimestamps(true);
      try {
        const [surveillance, clinical] = await Promise.all([
          cacheService.getSurveillanceLastClearedAt(),
          cacheService.getClinicalLastClearedAt(),
        ]);
        setLastClearedAt((current) => ({
          ...current,
          SURVEILLANCE: surveillance.lastClearedAt || current.SURVEILLANCE,
          CLINICAL: clinical.lastClearedAt || current.CLINICAL,
        }));
      } catch (err: any) {
        warning(err.message || 'Unable to load cache timestamps.');
      } finally {
        setIsLoadingTimestamps(false);
      }
    };

    void loadCacheTimestamps();
  }, [warning]);

  const getConfirmMessage = (cacheType: CacheType | null) => {
    let name = 'cache';
    if (cacheType === 'SURVEILLANCE') name = 'Surveillance';
    else if (cacheType === 'CLINICAL') name = 'Clinical';
    else if (cacheType === 'GENOMIC') name = 'Genomic';
    return `Are you sure you want to reset the ${name} cache?`;
  };

  const handleCancelClear = () => {
    stopSurveillanceStream();
    stopClinicalStream();
    setConfirmOpen(false);
    setSelectedCache(null);
  };

  return (
    <div className="admin-container">
      <div className="admin-content">
        <h1 className="admin-title">Cache Management</h1>
        <p className="admin-subtitle">
          Reset Cache and Materialized Views
        </p>
        {isLoadingTimestamps ? (
          <p className="admin-subtitle" style={{ marginTop: 8 }}>Loading timestamps...</p>
        ) : null}

        <div className="features-grid cache-management-grid">
          <div className="feature-card cache-card">
            <div className="feature-icon">
              <BiotechIcon />
            </div>
            <div className="feature-content">
              <h2>Surveillance Cache</h2>
              <p>Clears cache and refresh views</p>
              <p className="cache-meta-row">
                <span className="cache-meta-pill">{getLastClearedDisplay(lastClearedAt.SURVEILLANCE)}</span>
              </p>
              <button
                className="cache-clear-btn"
                onClick={() => handleClearClick('SURVEILLANCE')}
              >
                <DeleteSweepIcon />
                <span>Reset</span>
              </button>
            </div>
          </div>

          <div className="feature-card cache-card">
            <div className="feature-icon">
              <MedicalInformationIcon />
            </div>
            <div className="feature-content">
              <h2>Clinical Cache</h2>
              <p>Clears cache and refresh views</p>
              <p className="cache-meta-row">
                <span className="cache-meta-pill">{getLastClearedDisplay(lastClearedAt.CLINICAL)}</span>
              </p>
              <button
                className="cache-clear-btn"
                onClick={() => handleClearClick('CLINICAL')}
              >
                <DeleteSweepIcon />
                <span>Reset</span>
              </button>
            </div>
          </div>

          <div className="feature-card cache-card">
            <div className="feature-icon">
              <HubIcon />
            </div>
            <div className="feature-content">
              <h2>Genomic Cache</h2>
              <p>Clears cache and refresh views</p>
              <button
                className="cache-clear-btn"
                onClick={() => handleClearClick('GENOMIC')}
              >
                <DeleteSweepIcon />
                <span>Reset</span>
              </button>
            </div>
          </div>
        </div>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        title='Reset'
        message={getConfirmMessage(selectedCache)}
        onConfirm={handleConfirmClear}
        onCancel={handleCancelClear}
        confirmButtonText='Reset'
        cancelButtonText="Cancel"
        confirmButtonColor="error"
        isLoading={isClearing}
      />
    </div>
  );
};

export default CacheManagementPage;
