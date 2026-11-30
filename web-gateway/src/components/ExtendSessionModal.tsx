import React from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../store';
import { hideExtendModal, cancelExtendModal, extendSessionRequest } from '../store/slices/authSlice';
import ConfirmDialog from './ConfirmDialog';
import { useSessionTimer } from '../hooks/useSessionTimer';

const ExtendSessionModal: React.FC = () => {
  const dispatch = useDispatch();
  const { showExtendModal, sessionExpiry } = useSelector((state: RootState) => state.auth);
  const countdown = useSessionTimer(sessionExpiry);

  if (!showExtendModal) return null;

  const handleExtend = () => {
    dispatch(extendSessionRequest());
    dispatch(hideExtendModal());
  };

  const handleCancel = () => {
    dispatch(cancelExtendModal());
  };

  return (
    <ConfirmDialog
      open={showExtendModal}
      title="Session Expiring Soon"
      message={
        <>
          Your session will expire in <strong>less than 5 minutes</strong>.
          <br /><br />
          Time remaining: <strong>{countdown}</strong>
          <br /><br />
          Would you like to extend your session to continue working?
        </>
      }
      onConfirm={handleExtend}
      onCancel={handleCancel}
      confirmButtonText="Extend Session"
      cancelButtonText="Cancel"
      confirmButtonColor="primary"
    />
  );
};

export default ExtendSessionModal;
