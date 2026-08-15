import React, { createContext, useContext, useState, useEffect, useMemo, useCallback, ReactNode } from 'react';
import AsyncStorage from '@react-native-async-storage/async-storage';

export interface ConversationEntry {
  id: string;
  startedAt: number;
  endedAt?: number;
  messages: Array<{
    role: 'user' | 'assistant';
    text: string;
    timestamp: number;
  }>;
}

interface ConversationContextValue {
  conversations: ConversationEntry[];
  addConversation: (messages: ConversationEntry['messages']) => Promise<void>;
  deleteConversation: (id: string) => Promise<void>;
  clearAll: () => Promise<void>;
  isLoading: boolean;
}

const STORAGE_KEY = '@glasses_companion_conversations';
const LEGACY_STORAGE_KEY = '@jarvis_conversations';

const ConversationContext = createContext<ConversationContextValue | null>(null);

export function ConversationProvider({ children }: { children: ReactNode }) {
  const [conversations, setConversations] = useState<ConversationEntry[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    loadConversations();
  }, []);

  const loadConversations = async () => {
    try {
      const stored = await AsyncStorage.getItem(STORAGE_KEY);
      if (stored) {
        setConversations(JSON.parse(stored));
        return;
      }
      const legacy = await AsyncStorage.getItem(LEGACY_STORAGE_KEY);
      if (legacy) {
        const parsed = JSON.parse(legacy);
        setConversations(parsed);
        await AsyncStorage.setItem(STORAGE_KEY, legacy);
      }
    } catch (error) {
      console.error('[Conversations] Failed to load:', error);
    } finally {
      setIsLoading(false);
    }
  };

  const saveConversations = async (data: ConversationEntry[]) => {
    try {
      await AsyncStorage.setItem(STORAGE_KEY, JSON.stringify(data));
    } catch (error) {
      console.error('[Conversations] Failed to save:', error);
    }
  };

  const addConversation = useCallback(async (messages: ConversationEntry['messages']) => {
    if (messages.length === 0) return;

    const entry: ConversationEntry = {
      id: Date.now().toString() + Math.random().toString(36).substr(2, 9),
      startedAt: messages[0]?.timestamp || Date.now(),
      endedAt: Date.now(),
      messages,
    };

    const updated = [entry, ...conversations];
    setConversations(updated);
    await saveConversations(updated);
  }, [conversations]);

  const deleteConversation = useCallback(async (id: string) => {
    const updated = conversations.filter(c => c.id !== id);
    setConversations(updated);
    await saveConversations(updated);
  }, [conversations]);

  const clearAll = useCallback(async () => {
    setConversations([]);
    await saveConversations([]);
  }, []);

  const value = useMemo(() => ({
    conversations,
    addConversation,
    deleteConversation,
    clearAll,
    isLoading,
  }), [conversations, addConversation, deleteConversation, clearAll, isLoading]);

  return (
    <ConversationContext.Provider value={value}>
      {children}
    </ConversationContext.Provider>
  );
}

export function useConversations() {
  const context = useContext(ConversationContext);
  if (!context) {
    throw new Error('useConversations must be used within a ConversationProvider');
  }
  return context;
}
