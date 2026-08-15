import React from 'react';
import {
  View,
  Text,
  StyleSheet,
  FlatList,
  Platform,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import { StatusIndicator } from '@/components/StatusIndicator';
import { VoiceButton } from '@/components/VoiceButton';
import { Waveform } from '@/components/Waveform';
import { TranscriptBubble } from '@/components/TranscriptBubble';
import { useGlassesSession, TranscriptEntry } from '@/hooks/useGlassesSession';
import { useConversations } from '@/contexts/ConversationContext';
import Colors from '@/constants/colors';

export default function VoiceScreen() {
  const insets = useSafeAreaInsets();
  const {
    sessionState,
    wsStatus,
    transcript,
    currentText,
    isGlassesConnected,
    isNativeReady,
    isWeb,
    isCapturingPhoto,
    isVideoStreaming,
    conversationPhase,
    startSession,
    stopSession,
    clearTranscript,
  } = useGlassesSession();
  const { addConversation } = useConversations();

  const isActive = sessionState === 'active';
  const isConnecting = sessionState === 'connecting';

  const handleToggleSession = async () => {
    if (isActive) {
      if (transcript.length > 0) {
        await addConversation(
          transcript.map(t => ({ role: t.role, text: t.text, timestamp: t.timestamp }))
        );
      }
      await stopSession();
    } else {
      await startSession();
    }
  };

  const renderTranscriptItem = ({ item }: { item: TranscriptEntry }) => (
    <TranscriptBubble role={item.role} text={item.text} timestamp={item.timestamp} />
  );

  const getButtonLabel = () => {
    if (isConnecting) return 'Connecting...';
    if (!isActive) return 'Tap to start';
    if (conversationPhase === 'working') return 'Agent is working...';
    if (conversationPhase === 'thinking') return 'Agent is thinking...';
    if (conversationPhase === 'responding') return 'Agent is speaking — tap to end';
    return 'Tap to end conversation';
  };

  const getEmptyStateContent = () => {
    if (!isActive) {
      return (
        <>
          <View style={styles.emptyIconContainer}>
            <Ionicons name="glasses-outline" size={48} color={Colors.dark.textMuted} />
          </View>
          <Text style={styles.emptyTitle}>Ready to talk</Text>
          <Text style={styles.emptySubtext}>
            Tap the button below to start a conversation with your agent
          </Text>
        </>
      );
    }

    if (conversationPhase === 'working') {
      return (
        <>
          <Ionicons name="hourglass" size={48} color={Colors.dark.warning} />
          <Text style={[styles.listeningText, { color: Colors.dark.warning }]}>Working on a task...</Text>
          <Text style={styles.listeningSubtext}>The agent is working — mic is paused</Text>
        </>
      );
    }

    if (conversationPhase === 'thinking') {
      return (
        <>
          <Ionicons name="ellipsis-horizontal-circle" size={48} color={Colors.dark.warning} />
          <Text style={styles.listeningText}>Processing...</Text>
          <Text style={styles.listeningSubtext}>The agent is thinking</Text>
        </>
      );
    }

    if (conversationPhase === 'responding') {
      return (
        <>
          <Waveform isActive={true} />
          <Text style={[styles.listeningText, { color: Colors.dark.accent }]}>Agent is speaking</Text>
          <Text style={styles.listeningSubtext}>Speak to interrupt</Text>
        </>
      );
    }

    return (
      <>
        <Waveform isActive={true} />
        <Text style={styles.listeningText}>Listening...</Text>
        <Text style={styles.listeningSubtext}>
          Speak through your glasses or phone mic
        </Text>
      </>
    );
  };

  const webTopInset = Platform.OS === 'web' ? 67 : 0;

  return (
    <View style={[styles.container, { paddingTop: webTopInset }]}>
      <View style={styles.statusRow}>
        <StatusIndicator
          label="Glasses"
          status={isGlassesConnected ? 'connected' : 'disconnected'}
        />
        <StatusIndicator
          label="Agent"
          status={
            wsStatus === 'connected' ? 'connected' :
            wsStatus === 'connecting' ? 'connecting' :
            wsStatus === 'error' ? 'error' : 'disconnected'
          }
        />
      </View>

      {(isCapturingPhoto || isVideoStreaming) && (
        <View style={styles.captureIndicator}>
          <Ionicons
            name={isVideoStreaming ? 'videocam' : 'camera'}
            size={16}
            color={isVideoStreaming ? '#FF4444' : Colors.dark.accent}
          />
          <Text style={styles.captureIndicatorText}>
            {isVideoStreaming ? 'Video streaming to agent' : 'Capturing photo...'}
          </Text>
          {isVideoStreaming && <View style={styles.recordingDot} />}
        </View>
      )}

      {transcript.length > 0 ? (
        <FlatList
          data={transcript}
          renderItem={renderTranscriptItem}
          keyExtractor={(item) => item.id}
          style={styles.transcriptList}
          contentContainerStyle={styles.transcriptContent}
          showsVerticalScrollIndicator={false}
        />
      ) : (
        <View style={styles.emptyState}>
          {getEmptyStateContent()}
        </View>
      )}

      {isActive && currentText ? (
        <View style={styles.liveTextBar}>
          <View style={styles.liveIndicator} />
          <Text style={styles.liveText} numberOfLines={2}>{currentText}</Text>
        </View>
      ) : null}

      <View style={[styles.controlArea, { paddingBottom: Platform.OS === 'web' ? 34 : 0 }]}>
        {isActive && conversationPhase !== 'working' && (
          <View style={styles.activeControls}>
            <Waveform isActive={conversationPhase === 'listening'} barCount={16} />
          </View>
        )}

        <VoiceButton
          isActive={isActive}
          isConnecting={isConnecting}
          conversationPhase={conversationPhase}
          onPress={handleToggleSession}
        />

        <Text style={styles.buttonLabel}>
          {getButtonLabel()}
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: Colors.dark.background,
  },
  statusRow: {
    flexDirection: 'row',
    gap: 10,
    paddingHorizontal: 16,
    paddingVertical: 12,
  },
  transcriptList: {
    flex: 1,
  },
  transcriptContent: {
    paddingTop: 8,
    paddingBottom: 16,
  },
  emptyState: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 40,
    gap: 12,
  },
  emptyIconContainer: {
    width: 80,
    height: 80,
    borderRadius: 40,
    backgroundColor: Colors.dark.surface,
    borderWidth: 1,
    borderColor: Colors.dark.border,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 8,
  },
  emptyTitle: {
    fontSize: 22,
    fontFamily: 'Inter_600SemiBold',
    color: Colors.dark.text,
  },
  emptySubtext: {
    fontSize: 14,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
    textAlign: 'center',
    lineHeight: 20,
  },
  listeningText: {
    fontSize: 18,
    fontFamily: 'Inter_600SemiBold',
    color: Colors.dark.accent,
    marginTop: 8,
  },
  listeningSubtext: {
    fontSize: 13,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textSecondary,
  },
  liveTextBar: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    marginHorizontal: 16,
    paddingHorizontal: 14,
    paddingVertical: 10,
    backgroundColor: Colors.dark.surface,
    borderRadius: 10,
    borderWidth: 1,
    borderColor: Colors.dark.border,
    marginBottom: 8,
  },
  liveIndicator: {
    width: 6,
    height: 6,
    borderRadius: 3,
    backgroundColor: Colors.dark.success,
  },
  liveText: {
    flex: 1,
    fontSize: 14,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.text,
    lineHeight: 18,
  },
  controlArea: {
    alignItems: 'center',
    paddingHorizontal: 16,
    paddingTop: 4,
    paddingBottom: 12,
  },
  activeControls: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 16,
    marginBottom: 4,
  },
  buttonLabel: {
    fontSize: 13,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
    marginTop: 4,
  },
  captureIndicator: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    marginHorizontal: 16,
    paddingHorizontal: 14,
    paddingVertical: 10,
    backgroundColor: 'rgba(0, 200, 255, 0.06)',
    borderRadius: 10,
    borderWidth: 1,
    borderColor: 'rgba(0, 200, 255, 0.15)',
    marginBottom: 4,
  },
  captureIndicatorText: {
    flex: 1,
    fontSize: 12,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.accent,
    lineHeight: 16,
  },
  recordingDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
    backgroundColor: '#FF4444',
  },
});
