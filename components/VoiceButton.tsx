import React from 'react';
import { Pressable, View, StyleSheet, Platform } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import Animated, {
  useSharedValue,
  useAnimatedStyle,
  withTiming,
  withSpring,
} from 'react-native-reanimated';
import { PulseRing } from './PulseRing';
import Colors from '@/constants/colors';
import type { ConversationPhase } from '@/hooks/useGlassesSession';

interface VoiceButtonProps {
  isActive: boolean;
  isConnecting: boolean;
  conversationPhase: ConversationPhase;
  onPress: () => void;
  disabled?: boolean;
}

export function VoiceButton({ isActive, isConnecting, conversationPhase, onPress, disabled }: VoiceButtonProps) {
  const buttonScale = useSharedValue(1);
  const glowOpacity = useSharedValue(0);

  const handlePressIn = () => {
    buttonScale.value = withSpring(0.92, { damping: 15 });
    glowOpacity.value = withTiming(1, { duration: 150 });
  };

  const handlePressOut = () => {
    buttonScale.value = withSpring(1, { damping: 15 });
    glowOpacity.value = withTiming(isActive ? 0.6 : 0, { duration: 300 });
  };

  const handlePress = () => {
    if (Platform.OS !== 'web') {
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Heavy);
    }
    onPress();
  };

  const buttonAnimatedStyle = useAnimatedStyle(() => ({
    transform: [{ scale: buttonScale.value }],
  }));

  const glowAnimatedStyle = useAnimatedStyle(() => ({
    opacity: glowOpacity.value,
  }));

  const getIcon = (): keyof typeof Ionicons.glyphMap => {
    if (isConnecting) return 'ellipsis-horizontal';
    if (!isActive) return 'mic';
    if (conversationPhase === 'working') return 'hourglass';
    if (conversationPhase === 'responding') return 'volume-high';
    if (conversationPhase === 'thinking') return 'ellipsis-horizontal';
    return 'stop';
  };

  const getIconColor = () => {
    if (!isActive) return Colors.dark.accent;
    if (conversationPhase === 'working') return Colors.dark.warning;
    if (conversationPhase === 'responding') return Colors.dark.accent;
    if (conversationPhase === 'thinking') return Colors.dark.warning;
    return Colors.dark.error;
  };

  const getBorderColor = () => {
    if (isConnecting) return Colors.dark.warning;
    if (!isActive) return Colors.dark.accent;
    if (conversationPhase === 'working') return Colors.dark.warning;
    if (conversationPhase === 'responding') return Colors.dark.accent;
    if (conversationPhase === 'thinking') return Colors.dark.warning;
    return Colors.dark.error;
  };

  const showPulse = isActive && conversationPhase === 'listening';
  const showResponsePulse = isActive && conversationPhase === 'responding';

  const buttonSize = 100;

  return (
    <View style={styles.container}>
      <PulseRing isActive={showPulse} size={buttonSize} delay={0} />
      <PulseRing isActive={showPulse} size={buttonSize} delay={600} />
      <PulseRing isActive={showPulse || showResponsePulse} size={buttonSize} delay={1200} />

      <Animated.View style={[styles.glowBg, glowAnimatedStyle]} />

      <Animated.View style={buttonAnimatedStyle}>
        <Pressable
          onPress={handlePress}
          onPressIn={handlePressIn}
          onPressOut={handlePressOut}
          disabled={disabled || isConnecting}
          style={[
            styles.button,
            { borderColor: getBorderColor() },
            isActive && conversationPhase === 'listening' && styles.buttonActive,
            isActive && conversationPhase === 'responding' && styles.buttonResponding,
            isActive && conversationPhase === 'working' && styles.buttonWorking,
            isActive && conversationPhase === 'thinking' && styles.buttonThinking,
            isConnecting && styles.buttonConnecting,
            disabled && styles.buttonDisabled,
          ]}
        >
          <Ionicons
            name={getIcon()}
            size={36}
            color={getIconColor()}
          />
        </Pressable>
      </Animated.View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    width: 200,
    height: 200,
    alignItems: 'center',
    justifyContent: 'center',
  },
  glowBg: {
    position: 'absolute',
    width: 160,
    height: 160,
    borderRadius: 80,
    backgroundColor: Colors.dark.accentGlow,
  },
  button: {
    width: 100,
    height: 100,
    borderRadius: 50,
    backgroundColor: Colors.dark.surface,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 2,
    borderColor: Colors.dark.accent,
  },
  buttonActive: {
    borderColor: Colors.dark.error,
    backgroundColor: 'rgba(255, 68, 102, 0.1)',
  },
  buttonResponding: {
    backgroundColor: 'rgba(0, 200, 255, 0.08)',
  },
  buttonWorking: {
    backgroundColor: 'rgba(255, 170, 0, 0.12)',
  },
  buttonThinking: {
    backgroundColor: 'rgba(255, 170, 0, 0.08)',
  },
  buttonConnecting: {
    borderColor: Colors.dark.warning,
    backgroundColor: Colors.dark.surface,
  },
  buttonDisabled: {
    opacity: 0.4,
  },
});
