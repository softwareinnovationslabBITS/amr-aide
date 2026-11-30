// Author: vishrut.bhushan
// Custom hook providing typed notification dispatch helpers

import { useCallback } from 'react';
import { useDispatch } from 'react-redux';
import { addNotification, type NotificationType } from '../store/slices/notificationSlice';

interface NotificationOptions {
  duration?: number; // milliseconds, undefined = no auto-dismiss
}

interface NotificationHook {
  notify: (type: NotificationType, message: string, options?: NotificationOptions) => void;
  success: (message: string, options?: NotificationOptions) => void;
  error: (message: string, options?: NotificationOptions) => void;
  warning: (message: string, options?: NotificationOptions) => void;
  info: (message: string, options?: NotificationOptions) => void;
}

/** Provides typed notification dispatch helpers (success, error, warning, info). */
export const useNotification = (): NotificationHook => {
  const dispatch = useDispatch();

  const notify = useCallback(
    (type: NotificationType, message: string, options?: NotificationOptions) => {
      dispatch(
        addNotification({
          type,
          message,
          duration: options?.duration,
        })
      );
    },
    [dispatch]
  );

  const success = useCallback(
    (message: string, options?: NotificationOptions) => {
      notify('success', message, options);
    },
    [notify]
  );

  const error = useCallback(
    (message: string, options?: NotificationOptions) => {
      notify('error', message, options);
    },
    [notify]
  );

  const warning = useCallback(
    (message: string, options?: NotificationOptions) => {
      notify('warning', message, options);
    },
    [notify]
  );

  const info = useCallback(
    (message: string, options?: NotificationOptions) => {
      notify('info', message, options);
    },
    [notify]
  );

  return {
    notify,
    success,
    error,
    warning,
    info,
  };
};

export default useNotification;
