/**
 * Analog Clock Component
 * Matches the Android app's modern dark squarish analog clock
 */

import { useEffect, useState } from 'react';

interface AnalogClockProps {
  onClick?: () => void;
}

export function AnalogClock({ onClick }: AnalogClockProps) {
  const [time, setTime] = useState(new Date());

  useEffect(() => {
    // 60FPS update for smooth second hand simulation
    const interval = setInterval(() => {
      setTime(new Date());
    }, 16);
    return () => clearInterval(interval);
  }, []);

  const hours = time.getHours() % 12;
  const minutes = time.getMinutes();
  const seconds = time.getSeconds();
  const millis = time.getMilliseconds();

  // Smooth continuous sweeping hands matching Android Math
  const hourAngle = ((hours + minutes / 60) * 30) - 90;
  const minuteAngle = ((minutes + seconds / 60) * 6) - 90;
  const secondAngle = ((seconds + millis / 1000) * 6) - 90;

  const PrimaryColor = '#8AB4F8';

  // Helper to generate tapered polygon
  const drawTaperedHand = (angleDeg: number, length: number, baseWidth: number, tipWidth: number) => {
    const angle = (angleDeg * Math.PI) / 180;
    const perpAngle = angle + Math.PI / 2;
    const cx = 200;
    const cy = 200;

    const baseTail = length * 0.15;

    const p1x = cx - Math.cos(angle) * baseTail + Math.cos(perpAngle) * (baseWidth / 2);
    const p1y = cy - Math.sin(angle) * baseTail + Math.sin(perpAngle) * (baseWidth / 2);
    
    const p2x = cx + Math.cos(angle) * length + Math.cos(perpAngle) * (tipWidth / 2);
    const p2y = cy + Math.sin(angle) * length + Math.sin(perpAngle) * (tipWidth / 2);
    
    const p3x = cx + Math.cos(angle) * length - Math.cos(perpAngle) * (tipWidth / 2);
    const p3y = cy + Math.sin(angle) * length - Math.sin(perpAngle) * (tipWidth / 2);
    
    const p4x = cx - Math.cos(angle) * baseTail - Math.cos(perpAngle) * (baseWidth / 2);
    const p4y = cy - Math.sin(angle) * baseTail - Math.sin(perpAngle) * (baseWidth / 2);

    return `${p1x},${p1y} ${p2x},${p2y} ${p3x},${p3y} ${p4x},${p4y}`;
  };

  return (
    <div
      className="relative w-full aspect-square max-w-[280px] mx-auto cursor-pointer flex items-center justify-center p-1 rounded-[32px] overflow-hidden"
      onClick={onClick}
      style={{
        background: 'radial-gradient(circle at center, #282828 0%, #101010 100%)',
        border: '2px solid transparent',
        backgroundImage: 'linear-gradient(#282828, #101010), linear-gradient(to bottom, #404040, #151515)',
        backgroundOrigin: 'border-box',
        backgroundClip: 'content-box, border-box'
      }}
    >
      <div 
        className="w-full h-full rounded-[28px] border border-black relative"
      >
        {/* SVG Clock */}
        <svg
          viewBox="0 0 400 400"
          className="absolute inset-0 w-full h-full"
          style={{ dropShadow: '0 4px 12px rgba(0,0,0,0.5)' }}
        >
          {/* Defs for soft shadow */}
          <defs>
            <filter id="shadow" x="-20%" y="-20%" width="140%" height="140%">
              <feDropShadow dx="4" dy="4" stdDeviation="4" floodColor="black" floodOpacity="0.5" />
            </filter>
          </defs>

          {/* Squarish hour markers */}
          {[...Array(12)].map((_, i) => {
            const angle = ((i * 30) - 90) * (Math.PI / 180);
            const isQuarter = i % 3 === 0;
            
            const cosA = Math.cos(angle);
            const sinA = Math.sin(angle);
            const maxAbs = Math.max(Math.abs(cosA), Math.abs(sinA));
            
            const rectRadius = 200;
            const maxDist = rectRadius / maxAbs;
            const markerDist = maxDist * 0.8 + rectRadius * 0.2;
            
            const startRadius = isQuarter ? markerDist * 0.85 : markerDist * 0.92;
            
            const x1 = 200 + cosA * startRadius;
            const y1 = 200 + sinA * startRadius;
            const x2 = 200 + cosA * markerDist;
            const y2 = 200 + sinA * markerDist;

            return (
              <line
                key={i}
                x1={x1}
                y1={y1}
                x2={x2}
                y2={y2}
                stroke={isQuarter ? PrimaryColor : 'rgba(128,128,128,0.5)'}
                strokeWidth={isQuarter ? '5' : '2'}
                strokeLinecap="round"
              />
            );
          })}

          <g filter="url(#shadow)">
            {/* Hour hand */}
            <polygon
              points={drawTaperedHand(hourAngle, 110, 14, 4)}
              fill="white"
            />

            {/* Minute hand */}
            <polygon
              points={drawTaperedHand(minuteAngle, 150, 10, 3)}
              fill="#D0D0D0"
            />
          </g>

          {/* Sweeping Second hand */}
          <line
            x1={200 - Math.cos((secondAngle * Math.PI) / 180) * 40}
            y1={200 - Math.sin((secondAngle * Math.PI) / 180) * 40}
            x2={200 + Math.cos((secondAngle * Math.PI) / 180) * 170}
            y2={200 + Math.sin((secondAngle * Math.PI) / 180) * 170}
            stroke={PrimaryColor}
            strokeWidth="3"
            strokeLinecap="round"
          />

          {/* Counterbalance ring */}
          <circle
            cx={200 - Math.cos((secondAngle * Math.PI) / 180) * 36}
            cy={200 - Math.sin((secondAngle * Math.PI) / 180) * 36}
            r="8"
            fill="transparent"
            stroke={PrimaryColor}
            strokeWidth="3"
          />

          {/* Center cap */}
          <circle cx="200" cy="200" r="10" fill="white" />
          <circle cx="200" cy="200" r="4" fill={PrimaryColor} />
        </svg>
      </div>
    </div>
  );
}
