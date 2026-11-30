// Author: vishrut.bhushan
// Toast notification stack with auto-dismiss and manual close

import React, { useEffect } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../store';
import { removeNotification } from '../store/slices/notificationSlice';
import './Notification.css';

const getNotificationTitle = (type: string): string => {
  switch (type) {
    case 'success':
      return 'Success';
    case 'error':
      return 'Error';
    case 'warning':
      return 'Warning';
    case 'info':
      return 'Information';
    default:
      return 'Notification';
  }
};

/** Toast notification stack with auto-dismiss and close button. */
const Notification: React.FC = () => {
  const dispatch = useDispatch();
  const notifications = useSelector((state: RootState) => state.notification.notifications);

  useEffect(() => {
    const timers = notifications.map((notification) => {
      if (notification.duration) {
        return setTimeout(() => {
          dispatch(removeNotification(notification.id));
        }, notification.duration);
      }
      return null;
    });

    return () => {
      timers.forEach((timer) => {
        if (timer) clearTimeout(timer);
      });
    };
  }, [notifications, dispatch]);

  if (notifications.length === 0) {
    return null;
  }

  return (
    <div className="notification-container">
      {notifications.map((notification) => (
        <div
          key={notification.id}
          className={`notification notification-${notification.type}`}
          role="alert"
          aria-live="polite"
        >
          <button
            className="notification-close"
            onClick={() => dispatch(removeNotification(notification.id))}
            aria-label="Close notification"
            type="button"
          >
            ✕
          </button>
          <div className="notification-content">
            <div className="notification-header">
              <span className="notification-title">{getNotificationTitle(notification.type)}</span>
            </div>
            <div className="notification-body">
              <span className="notification-message">{notification.message}</span>
            </div>
          </div>
        </div>
      ))}
    </div>
  );
};

export default Notification;
