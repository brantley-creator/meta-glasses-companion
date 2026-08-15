import { Platform } from 'react-native';
import { Config } from '../constants/Config';

type MessageHandler = (message: any) => void;
type StatusHandler = (status: 'connecting' | 'connected' | 'disconnected' | 'error') => void;

function generateUUID(): string {
  const hex = '0123456789abcdef';
  let uuid = '';
  for (let i = 0; i < 36; i++) {
    if (i === 8 || i === 13 || i === 18 || i === 23) {
      uuid += '-';
    } else if (i === 14) {
      uuid += '4';
    } else if (i === 19) {
      uuid += hex[(Math.random() * 4) | 8];
    } else {
      uuid += hex[(Math.random() * 16) | 0];
    }
  }
  return uuid;
}

const RECONNECT_DELAYS = [250, 500, 1000, 2000, 5000];

class WebSocketService {
  private socket: WebSocket | null = null;
  private messageHandler: MessageHandler | null = null;
  private statusHandler: StatusHandler | null = null;
  private reconnectAttempts = 0;
  private maxReconnectAttempts = RECONNECT_DELAYS.length;
  private shouldReconnect = false;
  private url: string = Config.WS_URL;
  private authToken: string = Config.AUTH_TOKEN;
  private disconnectTimer: ReturnType<typeof setTimeout> | null = null;
  private isDisconnecting = false;

  private sessionId: string = '';
  private sequence: number = 0;

  setUrl(url: string): void {
    this.url = url;
  }

  setAuthToken(token: string): void {
    this.authToken = token;
  }

  getSessionId(): string {
    return this.sessionId;
  }

  private newSession(): void {
    this.sessionId = generateUUID();
    this.sequence = 0;
    console.log(`[WebSocket] New session: ${this.sessionId}`);
  }

  connect(onMessage: MessageHandler, onStatus?: StatusHandler): void {
    this.messageHandler = onMessage;
    this.statusHandler = onStatus || null;
    this.reconnectAttempts = 0;
    this.shouldReconnect = true;
    this.newSession();
    this._connect();
  }

  private _connect(): void {
    const url = this.url.trim();
    const token = this.authToken.trim();
    if (!url || !token) {
      console.error('[WebSocket] URL and auth token are required — refusing to connect.');
      this.statusHandler?.('error');
      return;
    }

    console.log(`[WebSocket] Connecting to ${url}... (auth token present: true)`);
    this.statusHandler?.('connecting');

    try {
      const protocols: string[] = [];
      const headers: Record<string, string> = {
        Authorization: `Bearer ${token}`,
      };

      if (Platform.OS === 'web') {
        this.socket = new WebSocket(url);
      } else {
        // React Native WebSocket accepts an options object (headers) as a third argument.
        this.socket = new (WebSocket as unknown as {
          new (
            url: string,
            protocols?: string[],
            options?: { headers?: Record<string, string> },
          ): WebSocket;
        })(url, protocols, { headers });
      }

      this.socket.onopen = () => {
        console.log('[WebSocket] Connected successfully.');
        this.reconnectAttempts = 0;
        this.statusHandler?.('connected');
        this.sendSessionStart();
      };

      this.socket.onmessage = (event: MessageEvent) => {
        try {
          const message = JSON.parse(event.data as string);
          console.log(`[WebSocket] Received: ${message.type}`);
          this.messageHandler?.(message);
        } catch (error) {
          console.error('[WebSocket] Failed to parse message:', error);
        }
      };

      this.socket.onerror = (event: Event) => {
        console.error(`[WebSocket] Connection error. Type: ${event?.type || 'unknown'}. URL: ${this.url}`);
        this.statusHandler?.('error');
      };

      this.socket.onclose = (event: CloseEvent) => {
        console.log(`[WebSocket] Closed. Code: ${event.code}, Reason: "${event.reason || 'none'}", Clean: ${event.wasClean}`);

        if (this.disconnectTimer) {
          clearTimeout(this.disconnectTimer);
          this.disconnectTimer = null;
        }

        if (this.isDisconnecting) {
          this.isDisconnecting = false;
          this.messageHandler = null;
          this.socket = null;
          this.statusHandler?.('disconnected');
          console.log(`[WebSocket] Session ${this.sessionId} ended cleanly.`);
          return;
        }

        this.statusHandler?.('disconnected');

        if (this.shouldReconnect && this.reconnectAttempts < this.maxReconnectAttempts && this.messageHandler) {
          const delay = RECONNECT_DELAYS[this.reconnectAttempts] || 5000;
          this.reconnectAttempts++;
          this.sequence = 0;
          console.log(`[WebSocket] Reconnecting in ${delay}ms (attempt ${this.reconnectAttempts}), keeping session ${this.sessionId}, resetting sequence...`);
          setTimeout(() => this._connect(), delay);
        }
      };
    } catch (error) {
      console.error('[WebSocket] Failed to create connection:', error);
      this.statusHandler?.('error');
    }
  }

  setAudioSource(source: 'phone' | 'glasses'): void {
    this._audioSource = source;
  }

  private _audioSource: 'phone' | 'glasses' = 'phone';

  private sendSessionStart(): void {
    if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      const msg = {
        type: 'session_start',
        sessionId: this.sessionId,
        metadata: {
          deviceId: Config.DEVICE_ID,
          audioSource: this._audioSource,
          traits: {
            appVersion: Config.APP_VERSION,
          },
        },
      };
      this.socket.send(JSON.stringify(msg));
      console.log(`[WebSocket] Sent session_start for session ${this.sessionId}`);
    }
  }

  sendAudioChunk(base64Data: string, sampleRate?: number): void {
    if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      const msg = {
        type: 'audio_chunk',
        sessionId: this.sessionId,
        sequence: this.sequence,
        encoding: Config.AUDIO_ENCODING,
        mimeType: Config.AUDIO_MIME_TYPE,
        sampleRate: sampleRate || Config.AUDIO_SAMPLE_RATE,
        payload: base64Data,
      };
      this.socket.send(JSON.stringify(msg));
      if (this.sequence % 10 === 0) {
        console.log(`[WebSocket] Sent audio_chunk seq=${this.sequence}`);
      }
      this.sequence++;
    }
  }

  sendImage(base64Data: string, context?: string): void {
    if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      this.socket.send(JSON.stringify({
        type: 'image_capture',
        sessionId: this.sessionId,
        data: base64Data,
        context: context || '',
      }));
    }
  }

  sendVideoFrame(base64Data: string, frameIndex: number): void {
    if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      this.socket.send(JSON.stringify({
        type: 'video_frame',
        sessionId: this.sessionId,
        data: base64Data,
        frameIndex,
      }));
    }
  }

  sendInterrupt(): void {
    if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      this.socket.send(JSON.stringify({
        type: 'interrupt',
        sessionId: this.sessionId,
        reason: 'user_interrupted',
      }));
      console.log('[WebSocket] Sent interrupt');
    }
  }

  sendSessionEnd(): void {
    if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      this.socket.send(JSON.stringify({
        type: 'session_end',
        sessionId: this.sessionId,
        reason: 'client_closed',
      }));
      console.log('[WebSocket] Sent session_end');
    }
  }

  sendEvent(type: string, payload?: any): void {
    if (this.socket && this.socket.readyState === WebSocket.OPEN) {
      this.socket.send(JSON.stringify({ type, sessionId: this.sessionId, ...payload }));
    }
  }

  disconnect(): void {
    this.shouldReconnect = false;
    this.reconnectAttempts = this.maxReconnectAttempts;

    if (this.disconnectTimer) {
      clearTimeout(this.disconnectTimer);
      this.disconnectTimer = null;
    }

    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) {
      this.isDisconnecting = false;
      this.messageHandler = null;
      this.socket = null;
      this.statusHandler?.('disconnected');
      console.log(`[WebSocket] Disconnected (no active connection). Session ${this.sessionId} ended.`);
      return;
    }

    this.isDisconnecting = true;
    this.sendSessionEnd();
    console.log(`[WebSocket] Sent session_end — waiting for server to close connection...`);

    this.disconnectTimer = setTimeout(() => {
      this.disconnectTimer = null;
      if (this.socket && this.socket.readyState !== WebSocket.CLOSED) {
        console.log('[WebSocket] Server did not close within 5s — forcing close.');
        this.messageHandler = null;
        this.isDisconnecting = true;
        this.socket.close(1000, 'Client timeout');
      }
    }, 5000);
  }

  get isConnected(): boolean {
    return this.socket?.readyState === WebSocket.OPEN;
  }
}

export const webSocketService = new WebSocketService();
