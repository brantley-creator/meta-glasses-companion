import React, { useCallback } from 'react';
import {
  View,
  Text,
  StyleSheet,
  FlatList,
  Pressable,
  Alert,
  Platform,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useConversations, ConversationEntry } from '@/contexts/ConversationContext';
import Colors from '@/constants/colors';

function ConversationCard({ item, onDelete }: { item: ConversationEntry; onDelete: (id: string) => void }) {
  const date = new Date(item.startedAt);
  const dateStr = date.toLocaleDateString([], { month: 'short', day: 'numeric' });
  const timeStr = date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  const messageCount = item.messages.length;
  const preview = item.messages[0]?.text || 'No transcript';
  const duration = item.endedAt
    ? Math.round((item.endedAt - item.startedAt) / 1000)
    : 0;

  const formatDuration = (seconds: number) => {
    if (seconds < 60) return `${seconds}s`;
    const mins = Math.floor(seconds / 60);
    const secs = seconds % 60;
    return `${mins}m ${secs}s`;
  };

  const handleDelete = () => {
    if (Platform.OS !== 'web') {
      Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium);
    }

    if (Platform.OS === 'web') {
      onDelete(item.id);
    } else {
      Alert.alert(
        'Delete Conversation',
        'Are you sure you want to delete this conversation?',
        [
          { text: 'Cancel', style: 'cancel' },
          { text: 'Delete', style: 'destructive', onPress: () => onDelete(item.id) },
        ],
      );
    }
  };

  return (
    <View style={styles.card}>
      <View style={styles.cardHeader}>
        <View style={styles.cardDateRow}>
          <Text style={styles.cardDate}>{dateStr}</Text>
          <Text style={styles.cardTime}>{timeStr}</Text>
        </View>
        <Pressable onPress={handleDelete} hitSlop={12}>
          <Ionicons name="trash-outline" size={18} color={Colors.dark.textMuted} />
        </Pressable>
      </View>

      <Text style={styles.cardPreview} numberOfLines={2}>{preview}</Text>

      <View style={styles.cardFooter}>
        <View style={styles.cardStat}>
          <Ionicons name="chatbubble-outline" size={12} color={Colors.dark.textMuted} />
          <Text style={styles.cardStatText}>{messageCount} messages</Text>
        </View>
        {duration > 0 && (
          <View style={styles.cardStat}>
            <Ionicons name="time-outline" size={12} color={Colors.dark.textMuted} />
            <Text style={styles.cardStatText}>{formatDuration(duration)}</Text>
          </View>
        )}
      </View>
    </View>
  );
}

export default function HistoryScreen() {
  const insets = useSafeAreaInsets();
  const { conversations, deleteConversation, clearAll } = useConversations();

  const webTopInset = Platform.OS === 'web' ? 67 : 0;

  const handleClearAll = () => {
    if (Platform.OS === 'web') {
      clearAll();
    } else {
      Alert.alert(
        'Clear History',
        'Delete all conversation history?',
        [
          { text: 'Cancel', style: 'cancel' },
          { text: 'Clear All', style: 'destructive', onPress: clearAll },
        ],
      );
    }
  };

  const renderItem = useCallback(({ item }: { item: ConversationEntry }) => (
    <ConversationCard item={item} onDelete={deleteConversation} />
  ), [deleteConversation]);

  return (
    <View style={[styles.container, { paddingTop: webTopInset }]}>
      <View style={styles.header}>
        <Text style={styles.headerTitle}>History</Text>
        {conversations.length > 0 && (
          <Pressable onPress={handleClearAll} hitSlop={12}>
            <Ionicons name="trash-outline" size={20} color={Colors.dark.error} />
          </Pressable>
        )}
      </View>

      {conversations.length === 0 ? (
        <View style={styles.emptyState}>
          <View style={styles.emptyIcon}>
            <Ionicons name="chatbubbles-outline" size={40} color={Colors.dark.textMuted} />
          </View>
          <Text style={styles.emptyTitle}>No conversations yet</Text>
          <Text style={styles.emptySubtext}>
            Your past sessions will appear here
          </Text>
        </View>
      ) : (
        <FlatList
          data={conversations}
          renderItem={renderItem}
          keyExtractor={(item) => item.id}
          contentContainerStyle={[
            styles.listContent,
            { paddingBottom: Platform.OS === 'web' ? 34 : 0 },
          ]}
          showsVerticalScrollIndicator={false}
        />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: Colors.dark.background,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 20,
    paddingVertical: 16,
  },
  headerTitle: {
    fontSize: 28,
    fontFamily: 'Inter_600SemiBold',
    color: Colors.dark.text,
  },
  emptyState: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 40,
    gap: 12,
  },
  emptyIcon: {
    width: 72,
    height: 72,
    borderRadius: 36,
    backgroundColor: Colors.dark.surface,
    borderWidth: 1,
    borderColor: Colors.dark.border,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 8,
  },
  emptyTitle: {
    fontSize: 18,
    fontFamily: 'Inter_600SemiBold',
    color: Colors.dark.textSecondary,
  },
  emptySubtext: {
    fontSize: 14,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
    textAlign: 'center',
  },
  listContent: {
    paddingHorizontal: 16,
    paddingBottom: 20,
  },
  card: {
    backgroundColor: Colors.dark.surface,
    borderRadius: 14,
    padding: 16,
    marginBottom: 10,
    borderWidth: 1,
    borderColor: Colors.dark.border,
  },
  cardHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 8,
  },
  cardDateRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  cardDate: {
    fontSize: 14,
    fontFamily: 'Inter_600SemiBold',
    color: Colors.dark.text,
  },
  cardTime: {
    fontSize: 12,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
  },
  cardPreview: {
    fontSize: 14,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textSecondary,
    lineHeight: 20,
    marginBottom: 10,
  },
  cardFooter: {
    flexDirection: 'row',
    gap: 16,
  },
  cardStat: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
  },
  cardStatText: {
    fontSize: 11,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
  },
});
