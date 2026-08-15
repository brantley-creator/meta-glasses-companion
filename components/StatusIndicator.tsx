import React, { useEffect } from 'react';
import { View, Text, StyleSheet } from 'react-native';
import Animated, {
  useSharedValue,
  useAnimatedStyle,
  withRepeat,
  withTiming,
} from 'react-native-reanimated';
import Colors from '@/constants/colors';

interface StatusIndicatorProps {
  label: string;
  status: 'connected' | 'disconnected' | 'connecting' | 'error';
}

export function StatusIndicator({ label, status }: StatusIndicatorProps) {
  const pulseOpacity = useSharedValue(1);

  useEffect(() => {
    if (status === 'connecting') {
      pulseOpacity.value = withRepeat(
        withTiming(0.3, { duration: 600 }),
        -1,
        true,
      );
    } else {
      pulseOpacity.value = withTiming(1, { duration: 200 });
    }
  }, [status]);

  const dotAnimatedStyle = useAnimatedStyle(() => ({
    opacity: pulseOpacity.value,
  }));

  const dotColor = {
    connected: Colors.dark.success,
    disconnected: Colors.dark.textMuted,
    connecting: Colors.dark.warning,
    error: Colors.dark.error,
  }[status];

  const statusText = {
    connected: 'Connected',
    disconnected: 'Offline',
    connecting: 'Connecting',
    error: 'Error',
  }[status];

  return (
    <View style={styles.container}>
      <Animated.View
        style={[styles.dot, { backgroundColor: dotColor }, dotAnimatedStyle]}
      />
      <View style={styles.textContainer}>
        <Text style={styles.label}>{label}</Text>
        <Text style={[styles.status, { color: dotColor }]}>{statusText}</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingVertical: 8,
    paddingHorizontal: 14,
    backgroundColor: Colors.dark.surface,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: Colors.dark.border,
  },
  dot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  textContainer: {
    gap: 1,
  },
  label: {
    fontSize: 11,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
    textTransform: 'uppercase',
    letterSpacing: 0.5,
  },
  status: {
    fontSize: 13,
    fontFamily: 'Inter_600SemiBold',
  },
});
