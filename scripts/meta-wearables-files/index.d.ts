export interface Subscription {
    remove(): void;
}
export interface MetaWearablesConfig {
    appId: string;
    analyticsEnabled?: boolean;
}
export interface PhotoOptions {
    quality?: number;
}
export interface VideoOptions {
    maxDuration?: number;
    quality?: 'low' | 'medium' | 'high';
}
export interface MediaResult {
    uri: string;
    width: number;
    height: number;
    type: 'photo' | 'video';
    duration?: number;
}
export interface DeviceInfo {
    model: string;
    firmwareVersion: string;
    batteryLevel: number;
    isConnected: boolean;
}
export type ConnectionStatus = 'disconnected' | 'connecting' | 'connected' | 'error';
export interface ConnectionEvent {
    status: ConnectionStatus;
    device?: DeviceInfo;
    error?: string;
}
export interface AudioStreamConfig {
    sampleRate?: number;
    channels?: number;
    intervalMs?: number;
    useBluetooth?: boolean;
}
export interface AudioStreamResult {
    source?: string;
    sampleRate?: number;
}
export interface VideoStreamOptions {
    width?: number;
    height?: number;
    fps?: number;
}
export declare function initialize(config: MetaWearablesConfig): Promise<void>;
export declare function isDeviceConnected(): Promise<boolean>;
export declare function getDeviceInfo(): Promise<DeviceInfo | null>;
export declare function connectDevice(): Promise<void>;
export declare function disconnectDevice(): Promise<void>;
export declare function capturePhoto(options?: PhotoOptions): Promise<MediaResult>;
export declare function startVideoRecording(options?: VideoOptions): Promise<void>;
export declare function stopVideoRecording(): Promise<MediaResult>;
export declare function isRecording(): Promise<boolean>;
export declare function requestMicrophonePermission(): Promise<boolean>;
export declare function requestCameraPermission(): Promise<boolean>;
export declare function addConnectionListener(listener: (event: ConnectionEvent) => void): Subscription;
export declare function addRecordingListener(listener: (event: {
    isRecording: boolean;
}) => void): Subscription;
export declare function startAudioStream(config: AudioStreamConfig): Promise<AudioStreamResult>;
export declare function stopAudioStream(): Promise<void>;
export declare function playAudioChunk(base64Data: string): Promise<void>;
export declare function stopAudioPlayback(): Promise<void>;
export declare function setAudioRoute(useBluetooth: boolean): Promise<void>;
export declare function startVideoStream(options?: VideoStreamOptions): Promise<void>;
export declare function stopVideoStream(): Promise<void>;
export declare function addListener(eventName: string, listener: (event: any) => void): Subscription;
export { MockDeviceKitInfo } from './components/MockDeviceKit';
declare const _default: {
    initialize: typeof initialize;
    isDeviceConnected: typeof isDeviceConnected;
    getDeviceInfo: typeof getDeviceInfo;
    connectDevice: typeof connectDevice;
    disconnectDevice: typeof disconnectDevice;
    capturePhoto: typeof capturePhoto;
    startVideoRecording: typeof startVideoRecording;
    stopVideoRecording: typeof stopVideoRecording;
    isRecording: typeof isRecording;
    requestMicrophonePermission: typeof requestMicrophonePermission;
    requestCameraPermission: typeof requestCameraPermission;
    addConnectionListener: typeof addConnectionListener;
    addRecordingListener: typeof addRecordingListener;
    startAudioStream: typeof startAudioStream;
    stopAudioStream: typeof stopAudioStream;
    playAudioChunk: typeof playAudioChunk;
    stopAudioPlayback: typeof stopAudioPlayback;
    setAudioRoute: typeof setAudioRoute;
    startVideoStream: typeof startVideoStream;
    stopVideoStream: typeof stopVideoStream;
    addListener: typeof addListener;
};
export default _default;
