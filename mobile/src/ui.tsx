import * as ImagePicker from 'expo-image-picker';
import { createContext, useContext, useState, type ReactNode } from 'react';
import { Pressable, RefreshControl, ScrollView, StyleSheet, Text, TextInput, View, type TextInputProps } from 'react-native';

export const light = { bg: '#f7f4ec', ink: '#1d2a22', muted: '#5d6b61', green: '#1f4d36', onGreen: '#fbf9f3', card: '#fffdf8' };
export const dark = { bg: '#101713', ink: '#e9ede6', muted: '#a2b0a6', green: '#9fcf9a', onGreen: '#0d1f14', card: '#18211c' };
export const Theme = createContext(light);
export const useTheme = () => useContext(Theme);

export function Screen({ title, note, loading, onRefresh, back, children }: {
  title: string; note?: string; loading?: boolean; onRefresh?: () => void; back?: () => void; children: ReactNode;
}) {
  const c = useTheme();
  return (
    <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={s.page}
      refreshControl={onRefresh ? <RefreshControl refreshing={!!loading} onRefresh={onRefresh} /> : undefined}>
      {back && <Button title="‹ Back" quiet onPress={back} />}
      <Text accessibilityRole="header" style={[s.title, { color: c.green }]}>{title}</Text>
      {!!note && <Text accessibilityLiveRegion="polite" style={{ color: c.muted }}>{note}</Text>}
      {children}
    </ScrollView>
  );
}

export function Button({ title, onPress, disabled, quiet }: { title: string; onPress: () => void; disabled?: boolean; quiet?: boolean }) {
  const c = useTheme();
  return (
    <Pressable accessibilityRole="button" accessibilityState={{ disabled }} disabled={disabled} onPress={onPress}
      style={[s.button, { backgroundColor: quiet ? 'transparent' : c.green, opacity: disabled ? 0.6 : 1 }]}>
      <Text style={{ color: quiet ? c.green : c.onGreen, fontWeight: '600' }}>{title}</Text>
    </Pressable>
  );
}

export function Card({ title, lines, onPress, children }: { title: string; lines?: (string | false | null | undefined)[]; onPress?: () => void; children?: ReactNode }) {
  const c = useTheme();
  const body = (
    <View style={[s.card, { backgroundColor: c.card }]}>
      <Text style={{ color: c.ink, fontWeight: '600', fontSize: 16 }}>{title}</Text>
      {lines?.filter(Boolean).map((l, i) => <Text key={i} style={{ color: c.muted }}>{l}</Text>)}
      {children}
    </View>
  );
  return onPress ? <Pressable accessibilityRole="button" onPress={onPress}>{body}</Pressable> : body;
}

export function Input(props: TextInputProps & { label: string }) {
  const c = useTheme();
  return <TextInput accessibilityLabel={props.label} placeholder={props.label} placeholderTextColor={c.muted} {...props}
    style={[s.input, { backgroundColor: c.card, color: c.ink }, props.multiline && { minHeight: 90, textAlignVertical: 'top' }]} />;
}

export function Chips({ values, value, onChange }: { values: string[]; value: string; onChange: (v: string) => void }) {
  const c = useTheme();
  return (
    <View style={s.row}>{values.map((v) => (
      <Pressable key={v} accessibilityRole="button" accessibilityState={{ selected: v === value }} onPress={() => onChange(v)}
        style={[s.chip, { backgroundColor: v === value ? c.green : c.card }]}>
        <Text style={{ color: v === value ? c.onGreen : c.ink }}>{nice(v)}</Text>
      </Pressable>
    ))}</View>
  );
}

export const nice = (v: string) => v.charAt(0) + v.slice(1).toLowerCase().replace(/_/g, ' ');
export const today = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);

/** Runs an action once at a time and keeps what happened to show. */
export function useAction() {
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const run = async (action: () => Promise<string | void>) => {
    setBusy(true);
    setMessage('');
    try { setMessage((await action()) ?? ''); } catch (e) { setMessage((e as Error).message); } finally { setBusy(false); }
  };
  return { message, busy, run };
}

export async function takePhoto(): Promise<string | null> {
  const permission = await ImagePicker.requestCameraPermissionsAsync();
  if (!permission.granted) throw new Error('Camera permission was not given.');
  const result = await ImagePicker.launchCameraAsync({ quality: 0.6, exif: false });
  return result.canceled ? null : result.assets[0].uri;
}

const s = StyleSheet.create({
  page: { paddingHorizontal: 20, paddingBottom: 32, gap: 12 },
  title: { fontSize: 28, fontWeight: '700' },
  input: { borderRadius: 12, padding: 14, fontSize: 16 },
  button: { minHeight: 48, paddingHorizontal: 16, borderRadius: 999, alignItems: 'center', justifyContent: 'center' },
  card: { borderRadius: 18, padding: 16, gap: 4 },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { borderRadius: 999, paddingHorizontal: 14, minHeight: 40, justifyContent: 'center' },
});
