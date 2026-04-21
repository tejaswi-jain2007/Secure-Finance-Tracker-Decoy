import { useState, useEffect } from 'react';
import { ClockApp } from './components/ClockApp';
import { FinanceTracker } from './components/FinanceTracker';
import { SecureStorage } from './utils/storage';

export default function App() {
  const [isUnlocked, setIsUnlocked] = useState(false);
  const [passwordTime, setPasswordTime] = useState('03:33');

  // Initialize storage on mount
  useEffect(() => {
    const init = async () => {
      await SecureStorage.initialize();
      const time = await SecureStorage.getPasswordTime();
      setPasswordTime(time);
    };
    init();
  }, []);

  // Panic wipe on visibility change (app minimize, tab switch, etc.)
  useEffect(() => {
    const handleVisibilityChange = () => {
      if (document.hidden && isUnlocked) {
        handlePanic();
      }
    };

    // Panic wipe on beforeunload (closing tab/window)
    const handleBeforeUnload = () => {
      if (isUnlocked) {
        SecureStorage.panicWipe();
      }
    };

    // Listen for visibility changes
    document.addEventListener('visibilitychange', handleVisibilityChange);
    window.addEventListener('beforeunload', handleBeforeUnload);

    return () => {
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.removeEventListener('beforeunload', handleBeforeUnload);
    };
  }, [isUnlocked]);

  const handleUnlock = () => {
    setIsUnlocked(true);
  };

  const handlePanic = () => {
    // Immediately wipe data from memory
    SecureStorage.panicWipe();
    // Return to decoy
    setIsUnlocked(false);
  };

  return (
    <div className="size-full">
      {isUnlocked ? (
        <FinanceTracker onPanic={handlePanic} />
      ) : (
        <ClockApp onUnlock={handleUnlock} passwordTime={passwordTime} />
      )}
    </div>
  );
}