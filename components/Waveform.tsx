import React from 'react';
import { View, StyleSheet } from 'react-native';
import { WaveformBar } from './WaveformBar';
import Colors from '@/constants/colors';

interface WaveformProps {
  isActive: boolean;
  barCount?: number;
  color?: string;
}

export function Waveform({ isActive, barCount = 24, color }: WaveformProps) {
  const bars = Array.from({ length: barCount }, (_, i) => i);

  return (
    <View style={styles.container}>
      {bars.map((i) => (
        <WaveformBar key={i} index={i} isActive={isActive} color={color} />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 2,
    height: 40,
    paddingHorizontal: 20,
  },
});
