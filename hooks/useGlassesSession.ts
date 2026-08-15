import { useState, useCallback, useRef, useEffect } from 'react';
import { Alert, Platform } from 'react-native';
import { audioService } from '../services/AudioService';
import { webSocketService } from '../services/WebSocketService';
import { glassesService } from '../services/GlassesService';
import { useSettings } from '../contexts/SettingsContext';

export type SessionState = 'idle' | 'connecting' | 'active' | 'error';
export type WsStatus = 'disconnected' | 'connecting' | 'connected' | 'error';
export type ConversationPhase = 'idle' | 'listening' | 'thinking' | 'responding' | 'working';

export interface TranscriptEntry {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  timestamp: number;
}

export function useGlassesSession() {
  const { settings } = useSettings();
  const [sessionState, setSessionState] = useState<SessionState>('idle');
  const [wsStatus, setWsStatus] = useState<WsStatus>('disconnected');
  const [isGlassesConnected, setIsGlassesConnected] = useState(false);
  const [transcript, setTranscript] = useState<TranscriptEntry[]>([]);
  const [currentText, setCurrentText] = useState('');
  const [isNativeReady, setIsNativeReady] = useState(false);
  const [conversationPhase, setConversationPhase] = useState<ConversationPhase>('idle');
  const turnIdRef = useRef(0);
  const [isCapturingPhoto, setIsCapturingPhoto] = useState(false);
  const [isVideoStreaming, setIsVideoStreaming] = useState(false);
  const videoFrameIndexRef = useRef(0);
  const isPlayingRef = useRef(false);
  const sessionActiveRef = useRef(false);
  const sendingAudioRef = useRef(false);
  const resumeAudioTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const taskInFlightRef = useRef(false);

  useEffect(() => {
    const init = async () => {
      await glassesService.initialize();
      await audioService.configure();

      setIsNativeReady(audioService.nativeAvailable);

      glassesService.onConnectionChange((event) => {
        setIsGlassesConnected(event.status === 'connected');
      });

      const connected = await glassesService.isConnected();
      setIsGlassesConnected(connected);

      audioService.setPlaybackCompleteCallback(() => {
        isPlayingRef.current = false;
        if (!sessionActiveRef.current) return;
        if (sendingAudioRef.current) return;

        if (taskInFlightRef.current) {
          setConversationPhase('working');
          console.log('[Session] Playback complete during task — staying in working phase, mic muted');
          return;
        }

        setConversationPhase(prev => prev === 'responding' ? 'listening' : prev);
        console.log('[Session] Playback complete — resuming audio send in 250ms');

        if (resumeAudioTimerRef.current) {
          clearTimeout(resumeAudioTimerRef.current);
        }
        resumeAudioTimerRef.current = setTimeout(() => {
          resumeAudioTimerRef.current = null;
          if (sessionActiveRef.current && !sendingAudioRef.current && !taskInFlightRef.current) {
            sendingAudioRef.current = true;
            console.log('[Session] Audio send resumed');
          }
        }, 250);
      });
    };

    init();

    return () => {
      if (resumeAudioTimerRef.current) {
        clearTimeout(resumeAudioTimerRef.current);
        resumeAudioTimerRef.current = null;
      }
      audioService.setPlaybackCompleteCallback(null);
      audioService.destroy();
      glassesService.destroy();
      webSocketService.disconnect();
    };
  }, []);

  const addTranscriptEntry = useCallback((role: 'user' | 'assistant', text: string) => {
    const entry: TranscriptEntry = {
      id: Date.now().toString() + Math.random().toString(36).substr(2, 9),
      role,
      text,
      timestamp: Date.now(),
    };
    setTranscript(prev => [...prev, entry]);
  }, []);

  const handleCommand = useCallback(async (action: string, params?: any) => {
    console.log('[Session] Received command:', action);

    switch (action) {
      case 'capture_photo':
        setIsCapturingPhoto(true);
        try {
          const photo = await glassesService.capturePhoto();
          if (photo?.uri) {
            const response = await fetch(photo.uri);
            const blob = await response.blob();
            const reader = new FileReader();
            reader.onloadend = () => {
              const base64 = (reader.result as string).split(',')[1];
              if (base64) {
                webSocketService.sendImage(base64, params?.context || '');
                addTranscriptEntry('assistant', '[Photo captured and sent to the agent]');
              }
            };
            reader.readAsDataURL(blob);
          } else {
            addTranscriptEntry('assistant', '[Photo capture failed - camera not available]');
          }
        } catch (error) {
          console.error('[Session] Photo capture failed:', error);
        }
        setIsCapturingPhoto(false);
        break;

      case 'start_video':
        if (!isVideoStreaming) {
          videoFrameIndexRef.current = 0;
          const started = await glassesService.startVideoStream((frame) => {
            webSocketService.sendVideoFrame(frame.data, videoFrameIndexRef.current++);
          });
          if (started) {
            setIsVideoStreaming(true);
            addTranscriptEntry('assistant', '[Video stream started]');
          } else {
            addTranscriptEntry('assistant', '[Video stream failed - camera not available]');
          }
        }
        break;

      case 'stop_video':
        glassesService.stopVideoStream();
        setIsVideoStreaming(false);
        addTranscriptEntry('assistant', '[Video stream stopped]');
        break;

      case 'task_start':
        taskInFlightRef.current = true;
        sendingAudioRef.current = false;
        if (resumeAudioTimerRef.current) {
          clearTimeout(resumeAudioTimerRef.current);
          resumeAudioTimerRef.current = null;
        }
        setConversationPhase('working');
        if (params?.message) {
          setCurrentText(params.message);
        }
        console.log('[Session] Task started — mic muted, entering working phase');
        break;

      case 'task_end':
        taskInFlightRef.current = false;
        if (sessionActiveRef.current) {
          sendingAudioRef.current = true;
          setConversationPhase('listening');
        }
        setCurrentText('');
        console.log('[Session] Task ended — mic resumed, entering listening phase');
        break;

      case 'session_ready':
        console.log('[Session] Session ready acknowledged');
        break;

      default:
        console.log('[Session] Unknown command:', action);
    }
  }, [isVideoStreaming, addTranscriptEntry]);

  const handleServerMessage = useCallback((message: any) => {
    const sessionId = webSocketService.getSessionId();
    console.log(`[Session] Message type=${message.type} session=${sessionId}`);

    switch (message.type) {
      case 'audio_chunk': {
        const payload = message.payload || message.data;
        if (payload) {
          const turnKey = `turn-${turnIdRef.current}`;
          const seq = message.sequence ?? 0;
          audioService.bufferResponseChunk(payload, turnKey, seq);
        }
        break;
      }

      case 'transcript_update':
        if (message.transcript) {
          setCurrentText(message.transcript);
        }
        break;

      case 'turn_start':
        turnIdRef.current++;
        sendingAudioRef.current = false;
        if (resumeAudioTimerRef.current) {
          clearTimeout(resumeAudioTimerRef.current);
          resumeAudioTimerRef.current = null;
        }
        if (currentText) {
          addTranscriptEntry('user', currentText);
          setCurrentText('');
        }
        if (isPlayingRef.current) {
          console.log('[Session] Barge-in: interrupting current playback for new turn');
          audioService.interruptPlayback();
          isPlayingRef.current = false;
        }
        setConversationPhase('thinking');
        console.log(`[Session] Turn ${turnIdRef.current} started — thinking, audio send muted`);
        break;

      case 'turn_end': {
        if (message.transcript) {
          addTranscriptEntry('assistant', message.transcript);
        }
        setCurrentText('');
        sendingAudioRef.current = false;
        if (resumeAudioTimerRef.current) {
          clearTimeout(resumeAudioTimerRef.current);
          resumeAudioTimerRef.current = null;
        }
        const endTurnKey = `turn-${turnIdRef.current}`;
        console.log(`[Session] Turn ${turnIdRef.current} ended — playing response, audio send muted`);
        isPlayingRef.current = true;
        setConversationPhase('responding');
        audioService.playBufferedTurn(endTurnKey);
        break;
      }

      case 'interrupt':
        if (taskInFlightRef.current) {
          console.log('[Session] Ignoring interrupt — task in flight');
          break;
        }
        console.log('[Session] Server requested interrupt — resuming audio send');
        audioService.interruptPlayback();
        isPlayingRef.current = false;
        sendingAudioRef.current = true;
        if (resumeAudioTimerRef.current) {
          clearTimeout(resumeAudioTimerRef.current);
          resumeAudioTimerRef.current = null;
        }
        setConversationPhase('listening');
        break;

      case 'error':
        console.error('[Session] Backend error:', message.message);
        break;

      case 'command':
        handleCommand(message.action, message.params || message.payload);
        break;

      default:
        console.log('[Session] Unknown message type:', message.type);
    }
  }, [currentText, addTranscriptEntry, handleCommand]);

  const startSession = useCallback(async () => {
    try {
      setSessionState('connecting');
      setTranscript([]);
      setCurrentText('');
      setConversationPhase('idle');

      if (!settings.wsUrl.trim() || !settings.authToken.trim()) {
        Alert.alert(
          'Backend not configured',
          'Set the WebSocket URL and auth token in Settings before starting a session. Your agent must reject connections without a token.'
        );
        setSessionState('idle');
        return;
      }

      webSocketService.setUrl(settings.wsUrl.trim());
      webSocketService.setAuthToken(settings.authToken.trim());
      console.log(`[Session] WebSocket URL: ${settings.wsUrl}, auth token present: true`);

      webSocketService.connect(handleServerMessage, (status) => {
        setWsStatus(status);
        if (status === 'connected') {
          sessionActiveRef.current = true;
          sendingAudioRef.current = true;
          setSessionState('active');
          setConversationPhase('listening');
        } else if (status === 'error') {
          sessionActiveRef.current = false;
          sendingAudioRef.current = false;
          setSessionState('error');
          setConversationPhase('idle');
        } else if (status === 'disconnected') {
          sessionActiveRef.current = false;
          sendingAudioRef.current = false;
          setSessionState(prev => prev === 'active' ? 'idle' : prev);
          setConversationPhase('idle');
        }
      });

      if (audioService.nativeAvailable) {
        const glassesConnected = await glassesService.isConnected();
        console.log(`[Session] Starting microphone. Glasses connected: ${glassesConnected}. Will use ${glassesConnected ? 'glasses mic (Bluetooth)' : 'phone mic'}.`);
        webSocketService.setAudioSource(glassesConnected ? 'glasses' : 'phone');
        await audioService.startMicrophone((base64Audio) => {
          if (sendingAudioRef.current) {
            webSocketService.sendAudioChunk(base64Audio, audioService.sampleRate);
          }
        }, glassesConnected);
      }
    } catch (error) {
      console.error('[Session] Failed to start:', error);
      setSessionState('error');
      setConversationPhase('idle');
    }
  }, [handleServerMessage, settings.wsUrl, settings.authToken]);

  const stopSession = useCallback(async () => {
    sessionActiveRef.current = false;
    sendingAudioRef.current = false;
    taskInFlightRef.current = false;
    if (resumeAudioTimerRef.current) {
      clearTimeout(resumeAudioTimerRef.current);
      resumeAudioTimerRef.current = null;
    }
    try {
      if (glassesService.streaming) {
        glassesService.stopVideoStream();
        setIsVideoStreaming(false);
      }
      await audioService.stopMicrophone();
      await audioService.interruptPlayback();
      isPlayingRef.current = false;
      webSocketService.disconnect();
      setSessionState('idle');
      setWsStatus('disconnected');
      setConversationPhase('idle');
    } catch (error) {
      console.error('[Session] Failed to stop:', error);
      setSessionState('idle');
      setConversationPhase('idle');
    }
  }, []);

  const clearTranscript = useCallback(() => {
    setTranscript([]);
    setCurrentText('');
  }, []);

  return {
    sessionState,
    wsStatus,
    transcript,
    currentText,
    isGlassesConnected,
    isNativeReady,
    isWeb: Platform.OS === 'web',
    isCapturingPhoto,
    isVideoStreaming,
    conversationPhase,
    startSession,
    stopSession,
    clearTranscript,
  };
}
