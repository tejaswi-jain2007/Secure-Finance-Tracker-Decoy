import { motion } from 'framer-motion';
import { useMemo } from 'react';

interface NimbusCharacterProps {
  score: number;
  isDancing?: boolean;
}

export function NimbusCharacter({ score, isDancing = false }: NimbusCharacterProps) {
  // Determine state based on score
  const state = useMemo(() => {
    if (score >= 80) return 'excellent';
    if (score >= 50) return 'fair';
    return 'poor';
  }, [score]);

  // Colors and styles based on state
  const config = {
    excellent: {
      body: '#ffffff',
      glow: 'rgba(255, 215, 0, 0.4)',
      eyeType: 'happy',
      accessory: 'star',
    },
    fair: {
      body: '#d1e3ff',
      glow: 'rgba(138, 180, 248, 0.2)',
      eyeType: 'sleepy',
      accessory: 'cap',
    },
    poor: {
      body: '#6b7a8f',
      glow: 'rgba(255, 0, 0, 0.1)',
      eyeType: 'tired',
      accessory: 'rain',
    },
  }[state];

  return (
    <div className="relative w-48 h-48 flex items-center justify-center">
      {/* Glow Effect */}
      <motion.div
        animate={{
          scale: [1, 1.1, 1],
          opacity: [0.3, 0.6, 0.3],
        }}
        transition={{
          duration: 3,
          repeat: Infinity,
          ease: "easeInOut"
        }}
        className="absolute inset-0 rounded-full blur-3xl"
        style={{ backgroundColor: config.glow }}
      />

      {/* Nimbus Body */}
      <motion.svg
        viewBox="0 0 200 200"
        className="w-full h-full relative z-10"
        animate={isDancing ? {
          y: [0, -10, 0],
          rotate: [0, -2, 2, 0],
        } : {
          y: [0, -5, 0],
        }}
        transition={{
          duration: isDancing ? 1.5 : 4,
          repeat: Infinity,
          ease: "easeInOut"
        }}
      >
        {/* Cloud Body Shape */}
        <motion.path
          d="M50,100 C50,70 80,50 100,50 C120,50 150,70 150,100 C150,130 120,150 100,150 C80,150 50,130 50,100"
          fill={config.body}
          filter="url(#f1)"
        />
        
        {/* Face */}
        <g transform="translate(75, 85)">
          {state === 'excellent' && (
            <>
              {/* Happy eyes */}
              <motion.path d="M10,10 Q25,0 40,10" stroke="black" strokeWidth="4" fill="none" strokeLinecap="round" />
              <motion.path d="M10,10 Q25,0 40,10" stroke="black" strokeWidth="4" fill="none" strokeLinecap="round" transform="translate(35, 0)" />
              {/* Smile */}
              <motion.path d="M20,35 Q37,50 55,35" stroke="black" strokeWidth="3" fill="none" strokeLinecap="round" />
            </>
          )}
          
          {state === 'fair' && (
            <>
              {/* Sleepy eyes */}
              <rect x="5" y="10" width="25" height="4" rx="2" fill="black" />
              <rect x="45" y="10" width="25" height="4" rx="2" fill="black" />
              {/* Small mouth */}
              <circle cx="37" cy="35" r="5" fill="#ff9999" opacity="0.6" />
            </>
          )}
          
          {state === 'poor' && (
            <>
              {/* Tired eyes */}
              <path d="M5,15 L30,5" stroke="black" strokeWidth="4" strokeLinecap="round" />
              <path d="M45,5 L70,15" stroke="black" strokeWidth="4" strokeLinecap="round" />
              {/* Flat mouth */}
              <line x1="25" y1="40" x2="50" y2="40" stroke="black" strokeWidth="3" strokeLinecap="round" />
            </>
          )}
        </g>

        {/* Accessory: Star for Excellent */}
        {state === 'excellent' && (
          <motion.path
            d="M170,60 L175,75 L190,75 L178,85 L182,100 L170,90 L158,100 L162,85 L150,75 L165,75 Z"
            fill="#FFD700"
            animate={{ rotate: 360, scale: [1, 1.2, 1] }}
            transition={{ duration: 5, repeat: Infinity }}
          />
        )}

        {/* Accessory: Nightcap for Fair */}
        {state === 'fair' && (
          <motion.path
            d="M80,55 L120,55 L140,40 L110,30 L80,55"
            fill="#8ab4f8"
            stroke="#ffffff"
            strokeWidth="2"
          />
        )}

        {/* Accessory: Rain for Poor */}
        {state === 'poor' && (
          <g transform="translate(80, 160)">
            <motion.circle cx="10" cy="0" r="2" fill="#8ab4f8" animate={{ y: [0, 20], opacity: [1, 0] }} transition={{ duration: 0.8, repeat: Infinity, delay: 0 }} />
            <motion.circle cx="30" cy="0" r="2" fill="#8ab4f8" animate={{ y: [0, 20], opacity: [1, 0] }} transition={{ duration: 0.8, repeat: Infinity, delay: 0.4 }} />
          </g>
        )}

        <defs>
          <filter id="f1" x="0" y="0">
            <feGaussianBlur in="SourceGraphic" stdDeviation="2" />
          </filter>
        </defs>
      </motion.svg>
    </div>
  );
}
