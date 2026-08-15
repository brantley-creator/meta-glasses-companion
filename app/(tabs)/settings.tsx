import React, { useState } from 'react';
import {
  View,
  Text,
  StyleSheet,
  ScrollView,
  TextInput,
  Pressable,
  Switch,
  Platform,
  Alert,
  Linking,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import * as Haptics from 'expo-haptics';
import { useSettings } from '@/contexts/SettingsContext';
import { glassesService } from '@/services/GlassesService';
import Colors from '@/constants/colors';

function SettingsSection({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <View style={styles.section}>
      <Text style={styles.sectionTitle}>{title}</Text>
      <View style={styles.sectionContent}>{children}</View>
    </View>
  );
}

function SettingsRow({
  icon,
  label,
  value,
  onPress,
  rightElement,
}: {
  icon: string;
  label: string;
  value?: string;
  onPress?: () => void;
  rightElement?: React.ReactNode;
}) {
  return (
    <Pressable
      style={({ pressed }) => [
        styles.row,
        pressed && onPress && styles.rowPressed,
      ]}
      onPress={onPress}
      disabled={!onPress}
    >
      <View style={styles.rowLeft}>
        <View style={styles.rowIconContainer}>
          <Ionicons name={icon as any} size={18} color={Colors.dark.accent} />
        </View>
        <View style={styles.rowTextContainer}>
          <Text style={styles.rowLabel}>{label}</Text>
          {value ? <Text style={styles.rowValue} numberOfLines={1}>{value}</Text> : null}
        </View>
      </View>
      {rightElement || (
        onPress ? <Ionicons name="chevron-forward" size={16} color={Colors.dark.textMuted} /> : null
      )}
    </Pressable>
  );
}

export default function SettingsScreen() {
  const insets = useSafeAreaInsets();
  const { settings, updateSettings } = useSettings();
  const [editingUrl, setEditingUrl] = useState(false);
  const [urlValue, setUrlValue] = useState(settings.wsUrl);
  const [editingToken, setEditingToken] = useState(false);
  const [tokenValue, setTokenValue] = useState(settings.authToken);
  const [showToken, setShowToken] = useState(false);

  const webTopInset = Platform.OS === 'web' ? 67 : 0;

  const handleSaveUrl = () => {
    if (Platform.OS !== 'web') {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    }
    updateSettings({ wsUrl: urlValue.trim() });
    setEditingUrl(false);
  };

  const handleSaveToken = () => {
    if (Platform.OS !== 'web') {
      Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success);
    }
    updateSettings({ authToken: tokenValue.trim() });
    setEditingToken(false);
    setShowToken(false);
  };

  const handleToggleReconnect = (value: boolean) => {
    updateSettings({ autoReconnect: value });
  };

  const handleRegisterMetaAi = async () => {
    try {
      await glassesService.startRegistration();
    } catch (error) {
      console.error('[Settings] Meta AI registration failed:', error);
      Alert.alert(
        'Registration unavailable',
        'Could not open Meta AI registration. Voice still works over Bluetooth Hands-Free. Camera needs a Wearables Developer Center App ID and this registration step.'
      );
    }
  };

  return (
    <ScrollView
      style={[styles.container, { paddingTop: webTopInset }]}
      contentContainerStyle={[
        styles.scrollContent,
        { paddingBottom: (Platform.OS === 'web' ? 34 : insets.bottom) + 20 },
      ]}
      showsVerticalScrollIndicator={false}
    >
      <Text style={styles.headerTitle}>Settings</Text>

      <SettingsSection title="Backend Connection">
        {editingUrl ? (
          <View style={styles.urlEditContainer}>
            <TextInput
              style={styles.urlInput}
              value={urlValue}
              onChangeText={setUrlValue}
              placeholder="wss://your-backend.com/ws/audio"
              placeholderTextColor={Colors.dark.textMuted}
              autoCapitalize="none"
              autoCorrect={false}
              keyboardType="url"
              selectTextOnFocus
            />
            <View style={styles.urlEditActions}>
              <Pressable style={styles.urlCancelBtn} onPress={() => {
                setEditingUrl(false);
                setUrlValue(settings.wsUrl);
              }}>
                <Ionicons name="close" size={20} color={Colors.dark.textMuted} />
              </Pressable>
              <Pressable style={styles.urlSaveBtn} onPress={handleSaveUrl}>
                <Ionicons name="checkmark" size={20} color={Colors.dark.background} />
              </Pressable>
            </View>
          </View>
        ) : (
          <SettingsRow
            icon="link"
            label="Agent WebSocket URL"
            value={settings.wsUrl || 'Not set — tap to add'}
            onPress={() => setEditingUrl(true)}
          />
        )}

        {editingToken ? (
          <View style={styles.urlEditContainer}>
            <View style={styles.tokenInputRow}>
              <TextInput
                style={[styles.urlInput, { flex: 1 }]}
                value={tokenValue}
                onChangeText={setTokenValue}
                placeholder="Paste auth token here"
                placeholderTextColor={Colors.dark.textMuted}
                autoCapitalize="none"
                autoCorrect={false}
                secureTextEntry={!showToken}
                selectTextOnFocus
              />
              <Pressable
                style={styles.urlCancelBtn}
                onPress={() => setShowToken(!showToken)}
              >
                <Ionicons
                  name={showToken ? 'eye-off' : 'eye'}
                  size={18}
                  color={Colors.dark.textMuted}
                />
              </Pressable>
            </View>
            <View style={styles.urlEditActions}>
              <Pressable style={styles.urlCancelBtn} onPress={() => {
                setEditingToken(false);
                setTokenValue(settings.authToken);
                setShowToken(false);
              }}>
                <Ionicons name="close" size={20} color={Colors.dark.textMuted} />
              </Pressable>
              <Pressable style={styles.urlSaveBtn} onPress={handleSaveToken}>
                <Ionicons name="checkmark" size={20} color={Colors.dark.background} />
              </Pressable>
            </View>
          </View>
        ) : (
          <SettingsRow
            icon="key"
            label="Auth Token"
            value={settings.authToken ? 'Configured' : 'Not set — tap to add'}
            onPress={() => setEditingToken(true)}
          />
        )}

        <SettingsRow
          icon="refresh"
          label="Auto Reconnect"
          rightElement={
            <Switch
              value={settings.autoReconnect}
              onValueChange={handleToggleReconnect}
              trackColor={{ false: Colors.dark.border, true: Colors.dark.accentDim }}
              thumbColor={settings.autoReconnect ? Colors.dark.accent : Colors.dark.textMuted}
            />
          }
        />
      </SettingsSection>

      <SettingsSection title="Audio">
        <SettingsRow
          icon="musical-notes"
          label="Sample Rate"
          value={`${settings.audioSampleRate} Hz`}
        />
        <SettingsRow
          icon="volume-high"
          label="Encoding"
          value="PCM 16-bit Mono"
        />
        <SettingsRow
          icon="ear"
          label="Echo Cancellation"
          value="Voice Processing Mode"
        />
      </SettingsSection>

      <SettingsSection title="Device">
        <SettingsRow
          icon="glasses-outline"
          label="Meta Smart Glasses"
          value="Pair via Bluetooth Settings"
          onPress={() => {
            if (Platform.OS === 'ios') {
              Linking.openURL('App-Prefs:Bluetooth');
            } else if (Platform.OS === 'android') {
              Linking.sendIntent('android.settings.BLUETOOTH_SETTINGS');
            }
          }}
        />
        <SettingsRow
          icon="link-outline"
          label="Register with Meta AI"
          value="Required for glasses camera"
          onPress={handleRegisterMetaAi}
        />
        <SettingsRow
          icon="bluetooth"
          label="Audio Profile"
          value="HFP (Hands-Free)"
        />
      </SettingsSection>

      <SettingsSection title="About">
        <SettingsRow
          icon="information-circle"
          label="Version"
          value="1.0.0"
        />
        <SettingsRow
          icon="code-slash"
          label="Build Type"
          value={Platform.OS === 'web' ? 'Web Preview' : 'Development'}
        />
      </SettingsSection>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: Colors.dark.background,
  },
  scrollContent: {
    paddingHorizontal: 16,
  },
  headerTitle: {
    fontSize: 28,
    fontFamily: 'Inter_600SemiBold',
    color: Colors.dark.text,
    paddingHorizontal: 4,
    paddingTop: 16,
    paddingBottom: 20,
  },
  section: {
    marginBottom: 24,
  },
  sectionTitle: {
    fontSize: 12,
    fontFamily: 'Inter_600SemiBold',
    color: Colors.dark.textMuted,
    textTransform: 'uppercase',
    letterSpacing: 0.8,
    paddingHorizontal: 4,
    marginBottom: 8,
  },
  sectionContent: {
    backgroundColor: Colors.dark.surface,
    borderRadius: 14,
    borderWidth: 1,
    borderColor: Colors.dark.border,
    overflow: 'hidden',
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingVertical: 14,
    paddingHorizontal: 14,
    borderBottomWidth: 0.5,
    borderBottomColor: Colors.dark.border,
  },
  rowPressed: {
    backgroundColor: Colors.dark.surfaceElevated,
  },
  rowLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    flex: 1,
    gap: 12,
  },
  rowIconContainer: {
    width: 32,
    height: 32,
    borderRadius: 8,
    backgroundColor: Colors.dark.accentGlow,
    alignItems: 'center',
    justifyContent: 'center',
  },
  rowTextContainer: {
    flex: 1,
    gap: 2,
  },
  rowLabel: {
    fontSize: 15,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.text,
  },
  rowValue: {
    fontSize: 12,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.textMuted,
  },
  urlEditContainer: {
    padding: 14,
    gap: 10,
  },
  tokenInputRow: {
    flexDirection: 'row' as const,
    alignItems: 'center' as const,
    gap: 8,
  },
  urlInput: {
    backgroundColor: Colors.dark.surfaceElevated,
    borderRadius: 10,
    paddingHorizontal: 14,
    paddingVertical: 12,
    fontSize: 14,
    fontFamily: 'Inter_400Regular',
    color: Colors.dark.text,
    borderWidth: 1,
    borderColor: Colors.dark.borderActive,
  },
  urlEditActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: 10,
  },
  urlCancelBtn: {
    width: 36,
    height: 36,
    borderRadius: 18,
    backgroundColor: Colors.dark.surfaceElevated,
    alignItems: 'center',
    justifyContent: 'center',
  },
  urlSaveBtn: {
    width: 36,
    height: 36,
    borderRadius: 18,
    backgroundColor: Colors.dark.accent,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
