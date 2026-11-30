// Author: vishrut.bhushan
// Custom hook that formats remaining JWT session time as countdown

import { useState, useEffect } from 'react';

/** Formats the remaining JWT session time as a mm:ss countdown string. */
export const useSessionTimer = (expiresAt: number | null): string => {
  const [displayTime, setDisplayTime] = useState<string>('--:--');

  useEffect(() => {
    if (!expiresAt) {
      setDisplayTime('--:--');
      return;
    }

    const updateTimer = () => {
      const now = Date.now();
      const remaining = Math.max(0, expiresAt - now);

      if (remaining <= 0) {
        setDisplayTime('00:00');
        return;
      }

      const totalSeconds = Math.floor(remaining / 1000);
      const minutes = Math.floor(totalSeconds / 60);
      const seconds = totalSeconds % 60;
      
      setDisplayTime(`${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`);
    };

    updateTimer();

    const interval = setInterval(updateTimer, 1000);

    return () => clearInterval(interval);
  }, [expiresAt]);

  return displayTime;
};
