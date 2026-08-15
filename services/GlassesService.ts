import { Platform, NativeEventEmitter, NativeModules } from 'react-native';

type ConnectionCallback = (event: { status: string; device?: any }) => void;
type VideoFrameCallback = (frame: { data: string; width: number; height: number; timestamp: number }) => void;
type StreamStateCallback = (state: string) => void;

class GlassesService {
  private connectionSubscription: any = null;
  private videoFrameSubscription: any = null;
  private streamStateSubscription: any = null;
  private MetaWearables: any = null;
  private eventEmitter: NativeEventEmitter | null = null;
  private isNativeAvailable = false;
  private isStreaming = false;
  private currentStreamState = 'stopped';
  private _sdkRegistered = false;

  async loadNativeModule(): Promise<boolean> {
    if (Platform.OS === 'web') {
      console.log('[Glasses] Running on web - Meta SDK not available');
      return false;
    }

    try {
      this.MetaWearables = require('expo-meta-wearables');
      this.isNativeAvailable = true;
      console.log('[Glasses] Native module loaded successfully');
      return true;
    } catch (error) {
      console.log('[Glasses] expo-meta-wearables not available - requires development build');
      return false;
    }
  }

  async initialize(): Promise<void> {
    if (!this.isNativeAvailable) {
      await this.loadNativeModule();
    }

    if (!this.isNativeAvailable || !this.MetaWearables) return;

    try {
      await this.MetaWearables.initialize();
      console.log('[Glasses] Meta Wearables SDK initialized (config read from AndroidManifest).');
    } catch (error) {
      console.error('[Glasses] Failed to initialize Meta SDK:', error);
    }
  }

  async isConnected(): Promise<boolean> {
    if (!this.isNativeAvailable || !this.MetaWearables) return false;

    try {
      return await this.MetaWearables.isDeviceConnected();
    } catch {
      return false;
    }
  }

  async getDeviceInfo(): Promise<any> {
    if (!this.isNativeAvailable || !this.MetaWearables) return null;

    try {
      const info = await this.MetaWearables.getDeviceInfo();
      if (info) {
        this._sdkRegistered = info.sdkRegistered === true;
        if (!this._sdkRegistered) {
          console.log(`[Glasses] Connected via Bluetooth (${info.model}) — SDK not registered, camera unavailable`);
        }
      }
      return info;
    } catch {
      return null;
    }
  }

  async startRegistration(): Promise<void> {
    if (!this.isNativeAvailable || !this.MetaWearables) return;
    await this.MetaWearables.connectDevice();
  }

  async disconnectDevice(): Promise<void> {
    if (!this.isNativeAvailable || !this.MetaWearables) return;
    await this.MetaWearables.disconnectDevice();
  }

  onConnectionChange(callback: ConnectionCallback): void {
    if (!this.isNativeAvailable || !this.MetaWearables) return;

    this.connectionSubscription = this.MetaWearables.addListener('onConnectionChange', callback);
  }

  onStreamStateChange(callback: StreamStateCallback): void {
    if (!this.isNativeAvailable || !this.MetaWearables) return;

    this.streamStateSubscription = this.MetaWearables.addListener('onStreamStateChange', (event: { state: string }) => {
      this.currentStreamState = event.state;
      this.isStreaming = event.state === 'streaming';
      callback(event.state);
    });
  }

  async capturePhoto(): Promise<{ uri: string; width: number; height: number } | null> {
    if (!this.isNativeAvailable || !this.MetaWearables) return null;

    if (!this._sdkRegistered) {
      console.warn('[Glasses] Camera requires SDK registration (valid App ID). Connected via Bluetooth only — photo capture unavailable.');
      return null;
    }

    try {
      const hasPermission = await this.MetaWearables.requestCameraPermission();
      if (!hasPermission) {
        console.warn('[Glasses] Camera permission denied.');
        return null;
      }
      return await this.MetaWearables.capturePhoto({ quality: 80 });
    } catch (error) {
      console.error('[Glasses] Failed to capture photo:', error);
      return null;
    }
  }

  async startVideoStream(onFrame: VideoFrameCallback, options?: { quality?: string; frameRate?: number }): Promise<boolean> {
    if (!this.isNativeAvailable || !this.MetaWearables) return false;
    if (this.isStreaming) return true;

    if (!this._sdkRegistered) {
      console.warn('[Glasses] Camera requires SDK registration (valid App ID). Connected via Bluetooth only — video stream unavailable.');
      return false;
    }

    try {
      const hasPermission = await this.MetaWearables.requestCameraPermission();
      if (!hasPermission) {
        console.warn('[Glasses] Camera permission denied for video stream.');
        return false;
      }

      this.videoFrameSubscription = this.MetaWearables.addListener('onVideoFrame', (event: { data: string; width: number; height: number; timestamp: number }) => {
        onFrame(event);
      });

      await this.MetaWearables.startVideoStream({
        quality: options?.quality || 'LOW',
        frameRate: options?.frameRate || 24,
      });

      this.isStreaming = true;
      console.log('[Glasses] Video stream started via SDK.');
      return true;
    } catch (error) {
      console.error('[Glasses] Failed to start video stream:', error);
      this.isStreaming = false;
      return false;
    }
  }

  async stopVideoStream(): Promise<void> {
    try {
      if (this.videoFrameSubscription) {
        this.videoFrameSubscription.remove();
        this.videoFrameSubscription = null;
      }

      if (this.isNativeAvailable && this.MetaWearables) {
        await this.MetaWearables.stopVideoStream();
      }
    } catch (error) {
      console.error('[Glasses] Error stopping video stream:', error);
    }

    this.isStreaming = false;
    console.log('[Glasses] Video stream stopped.');
  }

  get streaming(): boolean {
    return this.isStreaming;
  }

  get streamState(): string {
    return this.currentStreamState;
  }

  destroy(): void {
    this.stopVideoStream();
    this.connectionSubscription?.remove();
    this.connectionSubscription = null;
    this.streamStateSubscription?.remove();
    this.streamStateSubscription = null;
  }

  get nativeAvailable(): boolean {
    return this.isNativeAvailable;
  }

  get sdkRegistered(): boolean {
    return this._sdkRegistered;
  }
}

export const glassesService = new GlassesService();
