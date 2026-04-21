import { useState, useEffect } from 'react';
import {
  Clock,
  Bell,
  Timer,
  Play,
  Pause,
  RotateCcw,
  ChevronUp,
  ChevronDown,
  Edit3,
  Plus,
  Trash2,
  Settings as SettingsIcon,
  Moon,
} from 'lucide-react';
import { Button } from '../components/ui/button';
import { Input } from '../components/ui/input';
import { Label } from '../components/ui/label';
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription, DialogFooter } from '../components/ui/dialog';
import { Switch } from '../components/ui/switch';
import { SecureStorage } from '../utils/storage';
import { AnalogClock } from './AnalogClock';
import { SleepTracker } from './SleepTracker';

interface ClockAppProps {
  onUnlock: () => void;
  passwordTime: string;
}

interface Alarm {
  id: number;
  time: string;
  enabled: boolean;
  label: string;
}

export function ClockApp({ onUnlock, passwordTime }: ClockAppProps) {
  const [currentTime, setCurrentTime] = useState(new Date());
  const [tapCount, setTapCount] = useState(0);
  const [lastTapTime, setLastTapTime] = useState(0);
  const [activeTab, setActiveTab] = useState('clock');

  // Manual time setting
  const [isManualMode, setIsManualMode] = useState(false);
  const [manualHours, setManualHours] = useState(new Date().getHours());
  const [manualMinutes, setManualMinutes] = useState(new Date().getMinutes());

  // Secret password setting
  const [longPressTimer, setLongPressTimer] = useState<NodeJS.Timeout | null>(null);
  const [showPasswordDialog, setShowPasswordDialog] = useState(false);
  const [newPasswordTime, setNewPasswordTime] = useState('03:33');

  // Timer state
  const [timerMinutes, setTimerMinutes] = useState('5');
  const [timerSeconds, setTimerSeconds] = useState('0');
  const [timerRemaining, setTimerRemaining] = useState(0);
  const [timerRunning, setTimerRunning] = useState(false);

  // Stopwatch state
  const [stopwatchTime, setStopwatchTime] = useState(0);
  const [stopwatchRunning, setStopwatchRunning] = useState(false);
  const [lapTimes, setLapTimes] = useState<number[]>([]);

  // Alarm state
  const [alarms, setAlarms] = useState<Alarm[]>([
    { id: 1, time: '07:00', enabled: true, label: 'Daily Wakeup' },
    { id: 2, time: '09:30', enabled: false, label: 'Weekend' },
  ]);
  const [showAddAlarmDialog, setShowAddAlarmDialog] = useState(false);
  const [newAlarmTime, setNewAlarmTime] = useState('07:00');
  const [newAlarmLabel, setNewAlarmLabel] = useState('');

  // Update clock every second (only when not in manual mode)
  useEffect(() => {
    if (!isManualMode) {
      const interval = setInterval(() => {
        setCurrentTime(new Date());
      }, 1000);
      return () => clearInterval(interval);
    }
  }, [isManualMode]);

  // Timer countdown
  useEffect(() => {
    if (timerRunning && timerRemaining > 0) {
      const interval = setInterval(() => {
        setTimerRemaining(prev => {
          if (prev <= 1) {
            setTimerRunning(false);
            return 0;
          }
          return prev - 1;
        });
      }, 1000);
      return () => clearInterval(interval);
    }
  }, [timerRunning, timerRemaining]);

  // Stopwatch
  useEffect(() => {
    if (stopwatchRunning) {
      const interval = setInterval(() => {
        setStopwatchTime(prev => prev + 10);
      }, 10);
      return () => clearInterval(interval);
    }
  }, [stopwatchRunning]);

  // Handle clock face tap for password entry
  const handleClockTap = () => {
    const now = Date.now();
    const timeSinceLastTap = now - lastTapTime;

    if (timeSinceLastTap > 1000) {
      setTapCount(1);
      setLastTapTime(now);
      return;
    }

    const newTapCount = tapCount + 1;
    setTapCount(newTapCount);
    setLastTapTime(now);

    if (newTapCount === 3) {
      const currentTimeStr = isManualMode
        ? `${manualHours.toString().padStart(2, '0')}:${manualMinutes.toString().padStart(2, '0')}`
        : formatTime(currentTime);

      if (currentTimeStr === passwordTime) {
        onUnlock();
      }
      setTapCount(0);
    }
  };

  // Secret password setting - long press on digital time
  const handleTimeMouseDown = () => {
    const timer = setTimeout(() => {
      setShowPasswordDialog(true);
    }, 3000);
    setLongPressTimer(timer);
  };

  const handleTimeMouseUp = () => {
    if (longPressTimer) {
      clearTimeout(longPressTimer);
      setLongPressTimer(null);
    }
  };

  const handleSavePassword = async () => {
    try {
      await SecureStorage.updatePasswordTime(newPasswordTime);
      setShowPasswordDialog(false);
    } catch (error) {
      console.error('Failed to update password:', error);
    }
  };

  const formatTime = (date: Date) => {
    const hours = date.getHours().toString().padStart(2, '0');
    const minutes = date.getMinutes().toString().padStart(2, '0');
    return `${hours}:${minutes}`;
  };

  const formatSeconds = (date: Date) => {
    return date.getSeconds().toString().padStart(2, '0');
  };

  const toggleManualMode = () => {
    if (!isManualMode) {
      setManualHours(currentTime.getHours());
      setManualMinutes(currentTime.getMinutes());
    }
    setIsManualMode(!isManualMode);
  };

  const adjustHours = (delta: number) => {
    setManualHours((prev) => {
      let newHours = prev + delta;
      if (newHours < 0) newHours = 23;
      if (newHours > 23) newHours = 0;
      return newHours;
    });
  };

  const adjustMinutes = (delta: number) => {
    setManualMinutes((prev) => {
      let newMinutes = prev + delta;
      if (newMinutes < 0) newMinutes = 59;
      if (newMinutes > 59) newMinutes = 0;
      return newMinutes;
    });
  };

  const startTimer = () => {
    const mins = parseInt(timerMinutes) || 0;
    const secs = parseInt(timerSeconds) || 0;
    const totalSeconds = mins * 60 + secs;
    if (totalSeconds > 0) {
      setTimerRemaining(totalSeconds);
      setTimerRunning(true);
    }
  };

  const formatTimerDisplay = (seconds: number) => {
    const mins = Math.floor(seconds / 60);
    const secs = seconds % 60;
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  };

  const formatStopwatch = (milliseconds: number) => {
    const mins = Math.floor(milliseconds / 60000);
    const secs = Math.floor((milliseconds % 60000) / 1000);
    const ms = Math.floor((milliseconds % 1000) / 10);
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}.${ms.toString().padStart(2, '0')}`;
  };

  const addLap = () => {
    setLapTimes([stopwatchTime, ...lapTimes]);
  };

  const resetStopwatch = () => {
    setStopwatchRunning(false);
    setStopwatchTime(0);
    setLapTimes([]);
  };

  const addAlarm = () => {
    const newAlarm: Alarm = {
      id: Date.now(),
      time: newAlarmTime,
      enabled: true,
      label: newAlarmLabel || 'Alarm',
    };
    setAlarms([...alarms, newAlarm]);
    setNewAlarmTime('07:00');
    setNewAlarmLabel('');
    setShowAddAlarmDialog(false);
  };

  const toggleAlarm = (id: number) => {
    setAlarms(alarms.map(alarm =>
      alarm.id === id ? { ...alarm, enabled: !alarm.enabled } : alarm
    ));
  };

  const deleteAlarm = (id: number) => {
    setAlarms(alarms.filter(alarm => alarm.id !== id));
  };

  return (
    <div className="h-full flex flex-col bg-black text-white">
      {/* Main Content Area - fills space above bottom nav */}
      <div className="flex-1 flex items-center justify-center p-6 pb-0 overflow-hidden">
        {/* Clock Tab */}
        {activeTab === 'clock' && (
          <div className="w-full max-w-md flex flex-col items-center justify-center">
            {isManualMode ? (
              <div className="space-y-6 w-full">
                <div className="text-center">
                  
                  <div className="flex items-center justify-center gap-3">
                    <div className="flex flex-col items-center">
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => adjustHours(1)}
                        className="text-gray-400 hover:text-white hover:bg-gray-800 mb-2 h-auto py-2"
                      >
                        <span className="text-2xl">▲</span>
                      </Button>
                      <div
                        className="text-[90px] leading-none font-light tracking-tight cursor-pointer select-none bg-black px-6 py-4 rounded-2xl text-[#8ab4f8]"
                        onClick={handleClockTap}
                      >
                        {manualHours.toString().padStart(2, '0')}
                      </div>
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => adjustHours(-1)}
                        className="text-gray-400 hover:text-white hover:bg-gray-800 mt-2 h-auto py-2"
                      >
                        <span className="text-2xl">▼</span>
                      </Button>
                    </div>

                    <div 
                      className="text-[72px] font-light tracking-tight text-[#8ab4f8] pb-4 cursor-pointer"
                      onClick={handleClockTap}
                    >
                      :
                    </div>

                    <div className="flex flex-col items-center">
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => adjustMinutes(1)}
                        className="text-gray-400 hover:text-white hover:bg-gray-800 mb-2 h-auto py-2"
                      >
                        <span className="text-2xl">▲</span>
                      </Button>
                      <div
                        className="text-[90px] leading-none font-light tracking-tight cursor-pointer select-none bg-black px-6 py-4 rounded-2xl text-[#8ab4f8]"
                        onClick={handleClockTap}
                      >
                        {manualMinutes.toString().padStart(2, '0')}
                      </div>
                      <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => adjustMinutes(-1)}
                        className="text-gray-400 hover:text-white hover:bg-gray-800 mt-2 h-auto py-2"
                      >
                        <span className="text-2xl">▼</span>
                      </Button>
                    </div>
                  </div>
                  <div className="text-sm text-gray-400 mt-4 font-medium">
                    Tap 3 times to unlock
                  </div>
                </div>
                <Button
                  onClick={toggleManualMode}
                  variant="outline"
                  className="w-full border-gray-800 bg-transparent hover:bg-gray-800 text-white"
                >
                  Back to Current Time
                </Button>
              </div>
            ) : (
              <div className="w-full flex flex-col items-center">
                {/* Analog Clock */}
                <div className="w-full mb-6">
                  <AnalogClock onClick={handleClockTap} />
                </div>

                {/* Digital Time */}
                <div className="text-center">
                  <div
                    className="text-6xl font-light tracking-tight mb-1 cursor-pointer select-none"
                    onMouseDown={handleTimeMouseDown}
                    onMouseUp={handleTimeMouseUp}
                    onTouchStart={handleTimeMouseDown}
                    onTouchEnd={handleTimeMouseUp}
                  >
                    {formatTime(currentTime)}
                  </div>
                  <div className="text-gray-400 text-sm mb-4">
                    {currentTime.toLocaleDateString('en-US', {
                      weekday: 'long',
                      month: 'long',
                      day: 'numeric'
                    })}
                  </div>
                  <Button
                    onClick={toggleManualMode}
                    variant="outline"
                    size="sm"
                    className="border-gray-800 bg-transparent hover:bg-gray-800 text-white"
                  >
                    <Edit3 className="w-4 h-4 mr-2" />
                    Set Time
                  </Button>
                </div>
              </div>
            )}
          </div>
        )}

        {/* Alarm Tab */}
        {activeTab === 'alarm' && (
          <div className="w-full max-w-2xl h-full flex flex-col">
            <div className="flex-1 space-y-3 overflow-y-auto pb-4">
              {alarms.length === 0 && (
                <div className="text-center text-gray-500 mt-12">
                  <Bell className="w-16 h-16 mx-auto mb-4 opacity-30" />
                  <p className="text-lg">No alarms set</p>
                </div>
              )}
              {alarms.map((alarm) => (
                <div
                  key={alarm.id}
                  className="flex items-center justify-between bg-[#121212] border border-gray-800/50 p-4 rounded-2xl"
                >
                  <div className="flex-1">
                    <div className={`text-3xl font-light mb-1 ${alarm.enabled ? 'text-white' : 'text-gray-600'}`}>
                      {alarm.time}
                    </div>
                    <div className={`text-sm ${alarm.enabled ? 'text-gray-400' : 'text-gray-600'}`}>
                      {alarm.label}
                    </div>
                  </div>
                  <div className="flex items-center gap-3">
                    <Switch
                      checked={alarm.enabled}
                      onCheckedChange={() => toggleAlarm(alarm.id)}
                      className="data-[state=checked]:bg-[#8ab4f8] text-black"
                    />
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => deleteAlarm(alarm.id)}
                      className="text-gray-600 hover:text-red-500 hover:bg-transparent"
                    >
                      <Trash2 className="w-4 h-4" />
                    </Button>
                  </div>
                </div>
              ))}
            </div>

            <Button
              onClick={() => setShowAddAlarmDialog(true)}
              className="w-full bg-[#8ab4f8] text-black hover:bg-[#6b9be2] text-black text-white h-12 mt-4"
            >
              <Plus className="w-5 h-5 mr-2" />
              Add Alarm
            </Button>
          </div>
        )}

        {/* Sleep Tab */}
        {activeTab === 'sleep' && (
          <div className="w-full h-full">
            <SleepTracker />
          </div>
        )}

        {/* Timer Tab */}
        {activeTab === 'timer' && (
          <div className="w-full max-w-md flex flex-col items-center justify-center">
            {timerRemaining === 0 ? (
              <div className="space-y-6 w-full">
                <div className="grid grid-cols-2 gap-4">
                  <div>
                    <label className="text-sm text-gray-400 block mb-2 font-medium">Minutes</label>
                    <Input
                      type="number"
                      value={timerMinutes}
                      onChange={(e) => setTimerMinutes(e.target.value)}
                      className="bg-[#121212] border-gray-800 text-white text-2xl text-center h-16"
                      min="0"
                    />
                  </div>
                  <div>
                    <label className="text-sm text-gray-400 block mb-2 font-medium">Seconds</label>
                    <Input
                      type="number"
                      value={timerSeconds}
                      onChange={(e) => setTimerSeconds(e.target.value)}
                      className="bg-[#121212] border-gray-800 text-white text-2xl text-center h-16"
                      min="0"
                      max="59"
                    />
                  </div>
                </div>
                <Button
                  onClick={startTimer}
                  className="w-full bg-[#8ab4f8] text-black hover:bg-[#6b9be2] text-black text-white h-12 text-lg"
                >
                  Start Timer
                </Button>
              </div>
            ) : (
              <div className="space-y-8">
                <div className="text-center">
                  <div className="text-8xl font-light">
                    {formatTimerDisplay(timerRemaining)}
                  </div>
                </div>
                <div className="flex gap-4 justify-center">
                  <Button
                    onClick={() => setTimerRunning(!timerRunning)}
                    className="bg-[#8ab4f8] text-black hover:bg-[#6b9be2] text-black w-16 h-16 rounded-full"
                  >
                    {timerRunning ? <Pause className="w-6 h-6" /> : <Play className="w-6 h-6" />}
                  </Button>
                  <Button
                    onClick={() => {
                      setTimerRunning(false);
                      setTimerRemaining(0);
                    }}
                    variant="outline"
                    className="border-gray-800 bg-transparent hover:bg-gray-800 w-16 h-16 rounded-full"
                  >
                    <RotateCcw className="w-6 h-6" />
                  </Button>
                </div>
              </div>
            )}
          </div>
        )}

        {/* Stopwatch Tab */}
        {activeTab === 'stopwatch' && (
          <div className="w-full max-w-md h-full flex flex-col items-center justify-center">
            <div className="text-7xl font-light mb-8">
              {formatStopwatch(stopwatchTime)}
            </div>
            <div className="flex gap-4 mb-6">
              <Button
                onClick={() => setStopwatchRunning(!stopwatchRunning)}
                className="bg-[#8ab4f8] text-black hover:bg-[#6b9be2] text-black w-16 h-16 rounded-full"
              >
                {stopwatchRunning ? <Pause className="w-6 h-6" /> : <Play className="w-6 h-6" />}
              </Button>
              {stopwatchRunning && (
                <Button
                  onClick={addLap}
                  variant="outline"
                  className="border-gray-800 bg-transparent hover:bg-gray-800 w-16 h-16 rounded-full"
                >
                  Lap
                </Button>
              )}
              <Button
                onClick={resetStopwatch}
                variant="outline"
                className="border-gray-800 bg-transparent hover:bg-gray-800 w-16 h-16 rounded-full"
              >
                <RotateCcw className="w-6 h-6" />
              </Button>
            </div>

            {/* Lap times - limited height */}
            {lapTimes.length > 0 && (
              <div className="w-full space-y-2 max-h-48 overflow-y-auto">
                <div className="text-gray-400 text-sm font-medium mb-2">Laps</div>
                {lapTimes.slice(0, 5).map((lap, index) => (
                  <div
                    key={index}
                    className="flex justify-between bg-[#121212] border border-gray-800/50 p-2 rounded-lg text-sm"
                  >
                    <span className="text-gray-400">Lap {lapTimes.length - index}</span>
                    <span className="font-mono">{formatStopwatch(lap)}</span>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </div>

      {/* Bottom Navigation */}
      <div className="bg-black py-2 border-t border-gray-900">
        <div className="grid grid-cols-5 px-2">
          {['clock', 'alarm', 'sleep', 'timer', 'stopwatch'].map((tab) => {
            const icons: Record<string, any> = { 
              clock: Clock, 
              alarm: Bell, 
              sleep: Moon,
              timer: Timer, 
              stopwatch: Play 
            };
            const Icon = icons[tab];
            const isActive = activeTab === tab;
            return (
              <button
                key={tab}
                onClick={() => setActiveTab(tab)}
                className={`flex flex-col items-center gap-1 py-2 ${
                  isActive ? 'text-[#8ab4f8]' : 'text-gray-500 hover:text-gray-400'
                }`}
              >
                <div className={`px-4 py-1 rounded-full ${isActive ? 'bg-[#8ab4f8]/20' : ''}`}>
                  <Icon className={`w-5 h-5 ${isActive ? 'text-[#8ab4f8]' : 'text-gray-500'}`} />
                </div>
                <span className="text-[10px] font-medium tracking-wider uppercase">{tab}</span>
              </button>
            );
          })}
        </div>
      </div>

       {/* Add Alarm Dialog */}
      <Dialog open={showAddAlarmDialog} onOpenChange={setShowAddAlarmDialog}>
        <DialogContent className="sm:max-w-md bg-[#121212] text-white border-gray-800">
          <DialogHeader>
            <DialogTitle>Add Alarm</DialogTitle>
            <DialogDescription className="text-gray-400">
              Set a new alarm with custom time and label
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4 py-4">
            <div>
              <Label htmlFor="alarm-time" className="text-gray-400">Time</Label>
              <Input
                id="alarm-time"
                type="time"
                value={newAlarmTime}
                onChange={(e) => setNewAlarmTime(e.target.value)}
                className="bg-black border-gray-800 text-white mt-2"
              />
            </div>
            <div>
              <Label htmlFor="alarm-label" className="text-gray-400">Label</Label>
              <Input
                id="alarm-label"
                value={newAlarmLabel}
                onChange={(e) => setNewAlarmLabel(e.target.value)}
                placeholder="Wake up"
                className="bg-black border-gray-800 text-white mt-2"
              />
            </div>
          </div>
          <DialogFooter>
            <Button
              variant="outline"
              onClick={() => setShowAddAlarmDialog(false)}
              className="border-gray-800 bg-transparent hover:bg-gray-800 text-white"
            >
              Cancel
            </Button>
            <Button
              onClick={addAlarm}
              className="bg-[#8ab4f8] text-black hover:bg-[#6b9be2] text-black text-white"
            >
              Add
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Secret Password Setting Dialog */}
      <Dialog open={showPasswordDialog} onOpenChange={setShowPasswordDialog}>
        <DialogContent className="sm:max-w-md bg-[#121212] text-white border-gray-800">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <SettingsIcon className="w-5 h-5 text-[#8ab4f8]" />
              Secret Settings
            </DialogTitle>
            <DialogDescription className="text-gray-400">
              Configure your secure access password
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-4 py-4">
            <div>
              <Label htmlFor="password-time" className="text-gray-400">Password Time</Label>
              <p className="text-sm text-gray-500 mb-3 mt-1">
                Set clock to this time and tap 3 times to unlock
              </p>
              <Input
                id="password-time"
                type="time"
                value={newPasswordTime}
                onChange={(e) => setNewPasswordTime(e.target.value)}
                className="bg-black border-gray-800 text-white"
              />
            </div>
            <div className="bg-[#8ab4f8] text-black/10 border border-[#8ab4f8]/20 rounded-lg p-4">
              <p className="text-sm text-[#8ab4f8]">
                <strong>Keep this secret!</strong> This time unlocks your hidden secure ledger.
              </p>
            </div>
          </div>
          <DialogFooter>
            <Button
              variant="outline"
              onClick={() => setShowPasswordDialog(false)}
              className="border-gray-800 bg-transparent hover:bg-gray-800 text-white"
            >
              Cancel
            </Button>
            <Button
              onClick={handleSavePassword}
              className="bg-[#8ab4f8] text-black hover:bg-[#6b9be2] text-black text-white"
            >
              Save
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
