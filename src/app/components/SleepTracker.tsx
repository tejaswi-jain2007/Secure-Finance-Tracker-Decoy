import { useState, useEffect } from 'react';
import { motion, AnimatePresence } from 'framer-motion';
import { 
  Moon, 
  Music, 
  ShieldCheck, 
  X, 
  Play, 
  Pause,
  CloudMoon,
  Info
} from 'lucide-react';
import { Button } from './ui/button';
import { Dialog, DialogContent, DialogHeader, DialogTitle, DialogDescription, DialogFooter } from './ui/dialog';
import { NimbusCharacter } from './NimbusCharacter';
import { SleepDashboard } from './SleepDashboard';

interface SleepRecord {
  date: string;
  duration: number;
  qualityScore: number;
  deepSleepMinutes: number;
  lightSleepMinutes: number;
  remSleepMinutes: number;
}

const BACKEND_URL = 'http://localhost:3000';
const USER_ID = 'user_default'; // In a real app, this would be the actual user ID

export function SleepTracker() {
  const [showPermissionDialog, setShowPermissionDialog] = useState(false);
  const [sleepData, setSleepData] = useState<SleepRecord[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [activeSound, setActiveSound] = useState<string | null>(null);

  // Initial load
  useEffect(() => {
    // Check if first time
    const hasSeenOnboarding = localStorage.getItem('nimbus_onboarding_seen');
    if (!hasSeenOnboarding) {
      setShowPermissionDialog(true);
    }

    fetchSleepHistory();
  }, []);

  const fetchSleepHistory = async () => {
    try {
      setIsLoading(true);
      const res = await fetch(`${BACKEND_URL}/api/sleep/history/${USER_ID}`);
      const data = await res.json();
      
      if (data && data.length > 0) {
        setSleepData(data);
      } else {
        // Fallback to demo data if none exists
        generateDemoData();
      }
    } catch (err) {
      console.error('Failed to fetch sleep history:', err);
      generateDemoData();
    } finally {
      setIsLoading(false);
    }
  };

  const generateDemoData = () => {
    const demo: SleepRecord[] = [
      {
        date: new Date().toISOString().split('T')[0],
        duration: 7.5,
        qualityScore: 85,
        deepSleepMinutes: 120,
        lightSleepMinutes: 240,
        remSleepMinutes: 90
      },
      {
        date: new Date(Date.now() - 86400000).toISOString().split('T')[0],
        duration: 6.2,
        qualityScore: 62,
        deepSleepMinutes: 80,
        lightSleepMinutes: 220,
        remSleepMinutes: 70
      },
      {
        date: new Date(Date.now() - 172800000).toISOString().split('T')[0],
        duration: 8.1,
        qualityScore: 92,
        deepSleepMinutes: 150,
        lightSleepMinutes: 240,
        remSleepMinutes: 100
      }
    ];
    setSleepData(demo);
  };

  const handleGrantPermission = () => {
    localStorage.setItem('nimbus_onboarding_seen', 'true');
    setShowPermissionDialog(false);
    // In a real app, logic to trigger Android Health Connect permissions would go here
  };

  const toggleSound = (sound: string) => {
    if (activeSound === sound) setActiveSound(null);
    else setActiveSound(sound);
  };

  const currentScore = sleepData[0]?.qualityScore || 0;

  return (
    <div className="w-full h-full flex flex-col pt-4">
      <div className="flex-1 overflow-y-auto px-6 hide-scrollbar">
        {/* Nimbus Hero Section */}
        <div className="flex flex-col items-center justify-center py-8 mb-4">
          <NimbusCharacter score={currentScore} isDancing={activeSound !== null} />
          
          <motion.div 
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            className="text-center mt-4"
          >
            <h2 className="text-2xl font-light text-white mb-1">
              {currentScore >= 80 ? 'Refreshingly Rested' : currentScore >= 50 ? 'Gently Drowsy' : 'Stormy Morning'}
            </h2>
            <p className="text-gray-400 text-sm">
              Nimbus says: {currentScore >= 80 ? 'You are glowing today!' : 'A little more rest would be nice.'}
            </p>
          </motion.div>
        </div>

        {/* Dashboard Section */}
        <SleepDashboard data={sleepData} onRefresh={fetchSleepHistory} />

        {/* Relaxing Sounds Section */}
        <div className="mt-8 mb-12">
          <div className="flex items-center gap-2 mb-4">
            <Music className="w-5 h-5 text-[#8ab4f8]" />
            <h3 className="text-lg font-medium text-white">Relaxing Sounds</h3>
          </div>
          <div className="grid grid-cols-2 gap-4">
            {[
              { id: 'rain', label: 'Summer Rain', icon: '🌧️' },
              { id: 'waves', label: 'Ocean Waves', icon: '🌊' },
            ].map((sound) => (
              <button
                key={sound.id}
                onClick={() => toggleSound(sound.id)}
                className={`flex items-center gap-3 p-4 rounded-2xl border transition-all ${
                  activeSound === sound.id 
                    ? 'bg-[#8ab4f8]/10 border-[#8ab4f8] text-[#8ab4f8]' 
                    : 'bg-[#121212] border-gray-800 text-gray-400 hover:border-gray-700'
                }`}
              >
                <div className="text-2xl">{sound.icon}</div>
                <div className="flex-1 text-left">
                  <div className="text-sm font-medium">{sound.label}</div>
                  <div className="text-[10px] opacity-60">{activeSound === sound.id ? 'Playing' : 'Tap to play'}</div>
                </div>
                {activeSound === sound.id ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Permission Dialog */}
      <Dialog open={showPermissionDialog} onOpenChange={setShowPermissionDialog}>
        <DialogContent className="sm:max-w-md bg-[#121212] text-white border-gray-800 rounded-3xl">
          <div className="flex flex-col items-center pt-6 text-center">
            <div className="w-16 h-16 bg-[#8ab4f8]/10 rounded-full flex items-center justify-center mb-6">
              <ShieldCheck className="w-8 h-8 text-[#8ab4f8]" />
            </div>
            <DialogHeader>
              <DialogTitle className="text-2xl font-light mb-2">Connect to Nimbus</DialogTitle>
              <DialogDescription className="text-gray-400 text-base leading-relaxed">
                Connect your Google Fit or Health Connect data to help Nimbus track your dreams and provide personalized sleep insights.
              </DialogDescription>
            </DialogHeader>
            <div className="w-full mt-8 flex flex-col gap-3">
              <Button 
                onClick={handleGrantPermission}
                className="w-full bg-[#8ab4f8] text-black hover:bg-[#6b9be2] h-12 text-base font-medium rounded-xl"
              >
                Grant Permission
              </Button>
              <Button 
                variant="ghost" 
                onClick={() => setShowPermissionDialog(false)}
                className="w-full text-gray-500 hover:text-white hover:bg-transparent"
              >
                Maybe Later
              </Button>
            </div>
            <p className="text-[10px] text-gray-600 mt-6 max-w-[240px]">
              Your health data stays private and is only used to personalize your Sleep Tracker experience.
            </p>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
}
