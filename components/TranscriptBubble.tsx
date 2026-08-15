import React from 'react';
import { View, Text, StyleSheet } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import Colors from '@/constants/colors';

interface TranscriptBubbleProps {
  role: 'user' | 'assistant';
  text: string;
  timestamp: number;
}

export function TranscriptBubble({ role, text, timestamp }: TranscriptBubbleProps) {
  const isUser = role === 'user';
  const time = new Date(timestamp);
  const timeStr = time.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });

  return (
    <View style={[styles.container, isUser ? styles.userContainer : styles.assistantContainer]}>
      <View style={[styles.iconCircle, isUser ? styles.userIcon : styles.assistantIcon]}>
        <Ionicons
          name={isUser ? 'person' : 'hardware-chip'}
          size={14}
          color={isUser ? Colors.dark.text : Colors.dark.accent}
        />
      </View>
      <View style={[styles.bubble, isUser ? styles.userBubble : styles.assistantBubble]}>
        <Text style={[styles.text, isUser ? styles.userText : styles.assistantText]}>
          {text}
        </Text>
        <Text style={styles.time}>{timeStr}</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flexDirection: 'row',
    marginBottom: 12,
    gap: 8,
    paddingHorizontal: 16,
  },
  userContainer: {
    flexDirection: 'row-reverse',
  },
  assistantContainer: {
    flexDirection: 'row',
  },
  iconCircle: {
    width: 28,
    height: 28,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
    marginTop: 4,
  },
  userIcon: {
    backgroundColor: Colors.dark.surfaceElevated,
  },
  assistantIcon: {
    backgroundColor: Colors.dark.accentGlow,
  },
  bubble: {
    maxWidth: '75%',
    borderRadius: 16,
    paddingHorizontal: 14,
    paddingVertical: 10,
  },
  userBubble: {
    backgroundColor: Colors.dark.surfaceElevated,
    borderTopRightRadius: 4,
  },
  assistantBubble: {
    backgroundColor: Colors.dark.accentGlow,
    borderWidth: 1,
    borderColor: 'rgba(0, 212, 255, 0.1)',
    borderTopLeftRadius: 4,
  },
  text: {
    fontSize: 15,
    lineHeight: 21,
    fontFamily: 'Inter_400Regular',
  },
  userText: {
    color: Colors.dark.text,
  },
  assistantText: {
    color: Colors.dark.text,
  },
  time: {
    fontSize: 10,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
    marginTop: 4,
    alignSelf: 'flex-end',
  },
});
