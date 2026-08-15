import { Platform } from 'react-native';
import { Audio } from 'expo-av';
import * as FileSystem from 'expo-file-system/legacy';
import { Config } from '../constants/Config';

type AudioChunkCallback = (base64Data: string) => void;
type PlaybackCompleteCallback = () => void;

class AudioService {
  private isRecording = false;
  private isCapturing = false;
  private recording: Audio.Recording | null = null;
  private onChunkCallback: AudioChunkCallback | null = null;
  private chunkTimer: ReturnType<typeof setInterval> | null = null;
  private isNativeAvailable = false;
  private isNativePcmAvailable = false;
  private MetaWearables: any = null;
  private audioChunkSubscription: any = null;
  private audioSourceSubscription: any = null;
  private currentAudioSource: 'phone' | 'glasses' = 'phone';
  private currentSampleRate: number = Config.AUDIO_SAMPLE_RATE;

  get audioSource(): 'phone' | 'glasses' { return this.currentAudioSource; }
  get sampleRate(): number { return this.currentSampleRate; }

  private turnChunks: Map<string, string[]> = new Map();
  private currentSound: Audio.Sound | null = null;
  private _isPlaying = false;
  private onPlaybackComplete: PlaybackCompleteCallback | null = null;

  async loadNativeModule(): Promise<boolean> {
    if (Platform.OS === 'web') {
      console.log('[Audio] Running on web - native audio not available');
      return false;
    }

    try {
      await Audio.setAudioModeAsync({
        allowsRecordingIOS: true,
        playsInSilentModeIOS: true,
        staysActiveInBackground: true,
        shouldDuckAndroid: true,
        playThroughEarpieceAndroid: false,
      });
      this.isNativeAvailable = true;
      console.log('[Audio] expo-av module loaded successfully');
    } catch (error) {
      console.log('[Audio] expo-av not available:', error);
    }

    if (Platform.OS === 'android') {
      try {
        this.MetaWearables = require('expo-meta-wearables');
        this.isNativePcmAvailable = true;
        console.log('[Audio] Native PCM audio via expo-meta-wearables available');
      } catch {
        console.log('[Audio] expo-meta-wearables not available, falling back to expo-av');
      }
    }

    return this.isNativeAvailable || this.isNativePcmAvailable;
  }

  async configure(): Promise<void> {
    if (!this.isNativeAvailable && !this.isNativePcmAvailable) {
      await this.loadNativeModule();
    }
    console.log(`[Audio] Configured. Native PCM: ${this.isNativePcmAvailable}, expo-av: ${this.isNativeAvailable}`);
  }

  async setBluetoothAudioRoute(enabled: boolean): Promise<void> {
    if (!this.isNativePcmAvailable || !this.MetaWearables) return;

    try {
      await this.MetaWearables.setAudioRoute(enabled);
      console.log(`[Audio] Bluetooth SCO audio route ${enabled ? 'enabled' : 'disabled'}`);
    } catch (error) {
      console.error('[Audio] Failed to set audio route:', error);
    }
  }

  async startMicrophone(onAudioChunk: AudioChunkCallback, glassesConnected: boolean = false): Promise<void> {
    if (this.isRecording) {
      console.warn('[Audio] Microphone is already active.');
      return;
    }

    this.onChunkCallback = onAudioChunk;

    if (this.isNativePcmAvailable && this.MetaWearables) {
      console.log(`[Audio] Attempting native PCM path (glasses ${glassesConnected ? 'CONNECTED' : 'NOT connected'})...`);
      await this.startNativePcmRecording(onAudioChunk, glassesConnected);
    } else if (this.isNativeAvailable) {
      console.log('[Audio] Using expo-av fallback path (native PCM not available)');
      await this.startExpoAvRecording(onAudioChunk);
    } else {
      console.log('[Audio] Cannot start microphone - no audio module available');
    }

    console.log(`[Audio] Microphone start complete. Recording: ${this.isRecording}, Source: ${this.currentAudioSource}, Path: ${this.isNativePcmAvailable && this.MetaWearables ? 'native-pcm' : 'expo-av'}`);
  }

  private async startNativePcmRecording(onAudioChunk: AudioChunkCallback, glassesConnected: boolean): Promise<void> {
    try {
      const { status } = await Audio.requestPermissionsAsync();
      if (status !== 'granted') {
        console.error('[Audio] RECORD_AUDIO permission denied by user');
        throw new Error('RECORD_AUDIO permission denied');
      }
      console.log('[Audio] RECORD_AUDIO permission granted');

      const useBluetooth = glassesConnected;
      const sampleRate = useBluetooth ? Config.AUDIO_SAMPLE_RATE_BT : Config.AUDIO_SAMPLE_RATE;

      console.log(`[Audio] Audio mode: ${useBluetooth ? 'GLASSES MIC (Bluetooth SCO, 8kHz)' : 'PHONE MIC (Default, 16kHz)'}`);

      this.audioSourceSubscription = this.MetaWearables.addListener('onAudioSourceChange', (event: { source: string; sampleRate?: number }) => {
        this.currentAudioSource = event.source === 'glasses' ? 'glasses' : 'phone';
        if (event.sampleRate) this.currentSampleRate = event.sampleRate;
        console.log(`[Audio] *** Audio source changed: ${this.currentAudioSource} (${event.sampleRate || 'unknown'}Hz) ***`);
      });

      this.audioChunkSubscription = this.MetaWearables.addListener('onAudioChunk', (event: { data: string }) => {
        if (this.onChunkCallback) {
          this.onChunkCallback(event.data);
        }
      });

      console.log('[Audio] Calling native startAudioStream...');
      const result = await this.MetaWearables.startAudioStream({
        sampleRate,
        channels: Config.AUDIO_CHANNELS,
        intervalMs: Config.AUDIO_INTERVAL_MS,
        useBluetooth,
      });

      if (result?.source) {
        this.currentAudioSource = result.source === 'glasses' ? 'glasses' : 'phone';
      }

      this.isRecording = true;
      console.log(`[Audio] *** Native PCM recording ACTIVE *** Source: ${this.currentAudioSource}, SampleRate: ${result?.sampleRate || sampleRate}Hz, Bluetooth: ${useBluetooth}`);
    } catch (error: any) {
      console.error(`[Audio] Native PCM recording FAILED: ${error?.message || error}. Falling back to expo-av.`);
      this.audioChunkSubscription?.remove();
      this.audioChunkSubscription = null;
      this.audioSourceSubscription?.remove();
      this.audioSourceSubscription = null;

      if (this.isNativeAvailable) {
        await this.startExpoAvRecording(onAudioChunk);
      } else {
        throw error;
      }
    }
  }

  private async startExpoAvRecording(onAudioChunk: AudioChunkCallback): Promise<void> {
    try {
      const { status } = await Audio.requestPermissionsAsync();
      if (status !== 'granted') {
        console.error('[Audio] Microphone permission denied');
        return;
      }

      await Audio.setAudioModeAsync({
        allowsRecordingIOS: true,
        playsInSilentModeIOS: true,
        staysActiveInBackground: true,
        shouldDuckAndroid: true,
        playThroughEarpieceAndroid: false,
      });

      const { recording } = await Audio.Recording.createAsync(this.getRecordingOptions());
      this.recording = recording;
      this.isRecording = true;

      this.chunkTimer = setInterval(async () => {
        await this.captureAndSendChunk();
      }, Config.AUDIO_INTERVAL_MS_FALLBACK);

      console.log(`[Audio] expo-av recording started. SampleRate: ${Config.AUDIO_SAMPLE_RATE}, Interval: ${Config.AUDIO_INTERVAL_MS_FALLBACK}ms`);
    } catch (error) {
      console.error('[Audio] Failed to start microphone:', error);
      throw error;
    }
  }

  private getRecordingOptions(): Audio.RecordingOptions {
    return {
      isMeteringEnabled: false,
      android: {
        extension: '.3gp',
        outputFormat: Audio.AndroidOutputFormat.THREE_GPP,
        audioEncoder: Audio.AndroidAudioEncoder.AMR_NB,
        sampleRate: Config.AUDIO_SAMPLE_RATE,
        numberOfChannels: Config.AUDIO_CHANNELS,
        bitRate: Config.AUDIO_SAMPLE_RATE * 16,
      },
      ios: {
        extension: '.wav',
        outputFormat: Audio.IOSOutputFormat.LINEARPCM,
        audioQuality: Audio.IOSAudioQuality.HIGH,
        sampleRate: Config.AUDIO_SAMPLE_RATE,
        numberOfChannels: Config.AUDIO_CHANNELS,
        bitRate: Config.AUDIO_SAMPLE_RATE * 16,
        linearPCMBitDepth: 16,
        linearPCMIsBigEndian: false,
        linearPCMIsFloat: false,
      },
      web: {},
    };
  }

  private async captureAndSendChunk(): Promise<void> {
    if (!this.isRecording || !this.recording || !this.onChunkCallback) return;
    if (this.isCapturing) return;

    this.isCapturing = true;
    try {
      await this.recording.stopAndUnloadAsync();
      const uri = this.recording.getURI();

      if (uri) {
        const base64 = await FileSystem.readAsStringAsync(uri, {
          encoding: FileSystem.EncodingType.Base64,
        });
        this.onChunkCallback(base64);

        try {
          await FileSystem.deleteAsync(uri, { idempotent: true });
        } catch {}
      }

      const { recording } = await Audio.Recording.createAsync(this.getRecordingOptions());
      this.recording = recording;
    } catch (error) {
      console.error('[Audio] Failed to capture chunk:', error);
    } finally {
      this.isCapturing = false;
    }
  }

  async stopMicrophone(): Promise<void> {
    if (!this.isRecording) return;

    try {
      if (this.audioChunkSubscription) {
        this.audioChunkSubscription.remove();
        this.audioChunkSubscription = null;
      }

      if (this.audioSourceSubscription) {
        this.audioSourceSubscription.remove();
        this.audioSourceSubscription = null;
      }

      if (this.isNativePcmAvailable && this.MetaWearables) {
        try {
          await this.MetaWearables.stopAudioStream();
        } catch {}
      }

      if (this.chunkTimer) {
        clearInterval(this.chunkTimer);
        this.chunkTimer = null;
      }

      if (this.recording) {
        try {
          await this.recording.stopAndUnloadAsync();
        } catch {}
        const uri = this.recording.getURI();
        if (uri) {
          try {
            await FileSystem.deleteAsync(uri, { idempotent: true });
          } catch {}
        }
        this.recording = null;
      }

      this.onChunkCallback = null;
      this.isRecording = false;
      console.log('[Audio] Microphone stopped.');
    } catch (error) {
      console.error('[Audio] Failed to stop microphone:', error);
    }
  }

  bufferResponseChunk(base64Audio: string, turnId: string, sequence: number): void {
    if (!this.turnChunks.has(turnId)) {
      this.turnChunks.set(turnId, []);
    }
    const chunks = this.turnChunks.get(turnId)!;
    chunks[sequence] = base64Audio;
  }

  async playBufferedTurn(turnId: string): Promise<void> {
    const chunks = this.turnChunks.get(turnId);
    if (!chunks || chunks.length === 0) {
      console.log(`[Audio] No buffered chunks for turn ${turnId}`);
      return;
    }

    try {
      const concatenated = chunks.filter(Boolean).join('');
      console.log(`[Audio] Playing buffered turn ${turnId} (${chunks.filter(Boolean).length} chunks)`);
      await this.playBase64Audio(concatenated);
    } catch (error) {
      console.error('[Audio] Failed to play buffered turn:', error);
    }

    this.turnChunks.delete(turnId);
  }

  async playResponseChunk(base64Audio: string, turnId: string): Promise<void> {
    if (this.isNativePcmAvailable && this.MetaWearables) {
      try {
        await this.MetaWearables.playAudioChunk(base64Audio);
        return;
      } catch (error) {
        console.error('[Audio] Native playback failed, falling back to expo-av:', error);
      }
    }

    if (!this.isNativeAvailable) return;

    try {
      await this.playBase64Audio(base64Audio);
    } catch (error) {
      console.error('[Audio] Failed to play audio chunk:', error);
    }
  }

  setPlaybackCompleteCallback(callback: PlaybackCompleteCallback | null): void {
    this.onPlaybackComplete = callback;
  }

  private async playBase64Audio(base64Audio: string): Promise<void> {
    try {
      if (Platform.OS === 'ios' && !this.isRecording) {
        await Audio.setAudioModeAsync({
          allowsRecordingIOS: false,
          playsInSilentModeIOS: true,
          staysActiveInBackground: true,
          shouldDuckAndroid: true,
          playThroughEarpieceAndroid: false,
        });
      }

      const fileUri = FileSystem.cacheDirectory + `playback_${Date.now()}.wav`;
      await FileSystem.writeAsStringAsync(fileUri, base64Audio, {
        encoding: FileSystem.EncodingType.Base64,
      });

      if (this.currentSound) {
        try {
          await this.currentSound.unloadAsync();
        } catch {}
      }

      const { sound } = await Audio.Sound.createAsync({ uri: fileUri });
      this.currentSound = sound;
      this._isPlaying = true;

      sound.setOnPlaybackStatusUpdate((status) => {
        if (status.isLoaded && status.didJustFinish) {
          sound.unloadAsync().catch(() => {});
          FileSystem.deleteAsync(fileUri, { idempotent: true }).catch(() => {});
          if (this.currentSound === sound) {
            this.currentSound = null;
            this._isPlaying = false;
            this.onPlaybackComplete?.();
          }
        }
      });

      await sound.playAsync();
    } catch (error) {
      console.error('[Audio] Playback error:', error);
      this._isPlaying = false;
      this.onPlaybackComplete?.();
    }
  }

  async interruptPlayback(): Promise<void> {
    try {
      if (this.isNativePcmAvailable && this.MetaWearables) {
        try {
          await this.MetaWearables.stopAudioPlayback();
        } catch {}
      }

      if (this.currentSound) {
        await this.currentSound.stopAsync();
        await this.currentSound.unloadAsync();
        this.currentSound = null;
      }
      this._isPlaying = false;
      this.turnChunks.clear();
      console.log('[Audio] Playback interrupted.');
    } catch (error) {
      console.error('[Audio] Failed to interrupt:', error);
      this._isPlaying = false;
    }
  }

  async destroy(): Promise<void> {
    await this.stopMicrophone();
    await this.interruptPlayback();
    await this.setBluetoothAudioRoute(false);
    this.turnChunks.clear();
    console.log('[Audio] Resources destroyed.');
  }

  get recordingActive(): boolean {
    return this.isRecording;
  }

  get nativeAvailable(): boolean {
    return this.isNativeAvailable || this.isNativePcmAvailable;
  }

  get nativePcmAvailable(): boolean {
    return this.isNativePcmAvailable;
  }

  get isPlaying(): boolean {
    return this._isPlaying;
  }
}

export const audioService = new AudioService();
