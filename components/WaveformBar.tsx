import React, { useEffect } from 'react';
import { StyleSheet } from 'react-native';
import Animated, {
  useSharedValue,
  useAnimatedStyle,
  withRepeat,
  withTiming,
  withDelay,
  Easing,
} from 'react-native-reanimated';
import Colors from '@/constants/colors';

interface WaveformBarProps {
  index: number;
  isActive: boolean;
  color?: string;
}

export function WaveformBar({ index, isActive, color }: WaveformBarProps) {
  const height = useSharedValue(4);

  useEffect(() => {
    if (isActive) {
      const minH = 4 + Math.random() * 6;
      const maxH = 16 + Math.random() * 20;
      const duration = 300 + Math.random() * 400;

      height.value = withDelay(
        index * 60,
        withRepeat(
          withTiming(maxH, { duration, easing: Easing.inOut(Easing.quad) }),
          -1,
          true,
        ),
      );
    } else {
      height.value = withTiming(4, { duration: 400 });
    }
  }, [isActive]);

  const animatedStyle = useAnimatedStyle(() => ({
    height: height.value,
  }));

  return (
    <Animated.View
      style={[
        styles.bar,
        { backgroundColor: color || Colors.dark.accent },
        animatedStyle,
      ]}
    />
  );
}

const styles = StyleSheet.create({
  bar: {
    width: 3,
    borderRadius: 1.5,
    minHeight: 4,
  },
});
