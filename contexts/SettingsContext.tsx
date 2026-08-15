import React, { createContext, useContext, useState, useEffect, useMemo, ReactNode } from 'react';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { Config } from '@/constants/Config';

interface Settings {
  wsUrl: string;
  authToken: string;
  audioSampleRate: number;
  autoReconnect: boolean;
}

interface SettingsContextValue {
  settings: Settings;
  updateSettings: (partial: Partial<Settings>) => Promise<void>;
  isLoading: boolean;
}

const STORAGE_KEY = '@glasses_companion_settings';
const LEGACY_STORAGE_KEY = '@jarvis_settings';

const DEFAULT_SETTINGS: Settings = {
  wsUrl: Config.WS_URL,
  authToken: Config.AUTH_TOKEN,
  audioSampleRate: 16000,
  autoReconnect: true,
};

function migrateLegacy(parsed: Record<string, unknown>): Settings {
  return {
    ...DEFAULT_SETTINGS,
    wsUrl:
      (parsed.wsUrl as string) ||
      (parsed.jarvisWsUrl as string) ||
      DEFAULT_SETTINGS.wsUrl,
    authToken:
      (parsed.authToken as string) ||
      (parsed.jarvisAuthToken as string) ||
      DEFAULT_SETTINGS.authToken,
    audioSampleRate:
      typeof parsed.audioSampleRate === 'number'
        ? parsed.audioSampleRate
        : DEFAULT_SETTINGS.audioSampleRate,
    autoReconnect:
      typeof parsed.autoReconnect === 'boolean'
        ? parsed.autoReconnect
        : DEFAULT_SETTINGS.autoReconnect,
  };
}

const SettingsContext = createContext<SettingsContextValue | null>(null);

export function SettingsProvider({ children }: { children: ReactNode }) {
  const [settings, setSettings] = useState<Settings>(DEFAULT_SETTINGS);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    loadSettings();
  }, []);

  const loadSettings = async () => {
    try {
      const stored = await AsyncStorage.getItem(STORAGE_KEY);
      if (stored) {
        const parsed = JSON.parse(stored);
        setSettings(migrateLegacy(parsed));
        return;
      }

      const legacy = await AsyncStorage.getItem(LEGACY_STORAGE_KEY);
      if (legacy) {
        const migrated = migrateLegacy(JSON.parse(legacy));
        setSettings(migrated);
        await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(migrated));
      }
    } catch (error) {
      console.error('[Settings] Failed to load:', error);
    } finally {
      setIsLoading(false);
    }
  };

  const updateSettings = async (partial: Partial<Settings>) => {
    const updated = { ...settings, ...partial };
    setSettings(updated);
    try {
      await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(updated));
    } catch (error) {
      console.error('[Settings] Failed to save:', error);
    }
  };

  const value = useMemo(() => ({
    settings,
    updateSettings,
    isLoading,
  }), [settings, isLoading]);

  return (
    <SettingsContext.Provider value={value}>
      {children}
    </SettingsContext.Provider>
  );
}

export function useSettings() {
  const context = useContext(SettingsContext);
  if (!context) {
    throw new Error('useSettings must be used within a SettingsProvider');
  }
  return context;
}
