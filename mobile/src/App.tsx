import { StatusBar } from 'expo-status-bar';
import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, RefreshControl, StyleSheet, Text, TextInput, View, useColorScheme } from 'react-native';
import { api, login, logout, restore } from './api';
import { disablePush, enablePush } from './push';

interface Due { scheduleId: string; plantName: string; gardenName: string; careType: string; dueOn: string; advice: string | null }

const light = { bg: '#f7f4ec', ink: '#1d2a22', muted: '#5d6b61', green: '#1f4d36', onGreen: '#fbf9f3', card: '#fffdf8' };
const dark = { bg: '#101713', ink: '#e9ede6', muted: '#a2b0a6', green: '#9fcf9a', onGreen: '#0d1f14', card: '#18211c' };

export default function App() {
  const c = useColorScheme() === 'dark' ? dark : light;
  const [state, setState] = useState<'checking' | 'out' | 'in'>('checking');
  useEffect(() => { restore().then((ok) => setState(ok ? 'in' : 'out')).catch(() => setState('out')); }, []);
  return (
    <View style={[s.screen, { backgroundColor: c.bg }]}>
      <StatusBar style="auto" />
      {state === 'checking' && <ActivityIndicator color={c.green} />}
      {state === 'out' && <SignIn c={c} onDone={() => setState('in')} />}
      {state === 'in' && <Today c={c} onSignOut={async () => { await disablePush(); await logout(); setState('out'); }} />}
    </View>
  );
}

function Button({ c, title, onPress, disabled }: { c: typeof light; title: string; onPress: () => void; disabled?: boolean }) {
  return (
    <Pressable accessibilityRole="button" disabled={disabled} onPress={onPress} style={[s.button, { backgroundColor: c.green, opacity: disabled ? 0.6 : 1 }]}>
      <Text style={{ color: c.onGreen, fontWeight: '600' }}>{title}</Text>
    </Pressable>
  );
}

function SignIn({ c, onDone }: { c: typeof light; onDone: () => void }) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const input = [s.input, { backgroundColor: c.card, color: c.ink }];
  return (
    <View style={s.gap}>
      <Text style={[s.title, { color: c.green }]}>Greenviya</Text>
      <Text style={{ color: c.muted }}>Sign in with your account. New accounts are created on the web.</Text>
      <TextInput accessibilityLabel="Email" placeholder="Email" placeholderTextColor={c.muted} autoCapitalize="none" keyboardType="email-address" value={email} onChangeText={setEmail} style={input} />
      <TextInput accessibilityLabel="Password" placeholder="Password" placeholderTextColor={c.muted} secureTextEntry value={password} onChangeText={setPassword} style={input} />
      {!!error && <Text style={s.error}>{error}</Text>}
      <Button c={c} title={busy ? 'Signing in…' : 'Sign in'} disabled={busy} onPress={async () => {
        setBusy(true);
        setError('');
        try { await login(email.trim(), password); onDone(); } catch (e) { setError((e as Error).message); } finally { setBusy(false); }
      }} />
    </View>
  );
}

function Today({ c, onSignOut }: { c: typeof light; onSignOut: () => void }) {
  const [items, setItems] = useState<Due[]>([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [pushNote, setPushNote] = useState('');
  const load = useCallback(() => {
    setLoading(true);
    api<Due[]>('/care/due').then((d) => { setItems(d); setError(''); }).catch((e: Error) => setError(e.message)).finally(() => setLoading(false));
  }, []);
  useEffect(load, [load]);
  return (
    <FlatList
      data={items}
      keyExtractor={(d) => d.scheduleId}
      refreshControl={<RefreshControl refreshing={loading} onRefresh={load} />}
      ListHeaderComponent={<View style={s.gap}><Text style={[s.title, { color: c.green }]}>Today</Text>{!!error && <Text style={s.error}>{error}</Text>}</View>}
      ListEmptyComponent={loading || error ? undefined : <Text style={{ color: c.muted }}>Nothing due. Your plants are up to date.</Text>}
      ListFooterComponent={<View>
        <Pressable accessibilityRole="button" onPress={() => { enablePush().then(setPushNote).catch((e: Error) => setPushNote(e.message)); }} style={s.button}><Text style={{ color: c.green }}>Turn on reminders</Text></Pressable>
        {!!pushNote && <Text style={{ color: c.muted }}>{pushNote}</Text>}
        <Pressable accessibilityRole="button" onPress={onSignOut} style={s.button}><Text style={{ color: c.green }}>Sign out</Text></Pressable>
      </View>}
      renderItem={({ item }) => (
        <View style={[s.card, { backgroundColor: c.card }]}>
          <Text style={{ color: c.ink, fontWeight: '600', fontSize: 16 }}>{item.careType.toLowerCase()} · {item.plantName}</Text>
          <Text style={{ color: c.muted }}>{item.gardenName} · due {item.dueOn}</Text>
          {!!item.advice && <Text style={{ color: c.ink }}>{item.advice}</Text>}
          <Button c={c} title="Done" onPress={() => {
            api(`/care/schedules/${item.scheduleId}/complete`, 'POST', { soil: item.careType === 'WATER' ? 'OK' : null, clientRef: `m-${item.scheduleId}-${item.dueOn}` })
              .then(load).catch((e: Error) => setError(e.message));
          }} />
        </View>
      )}
    />
  );
}

const s = StyleSheet.create({
  screen: { flex: 1, paddingTop: 64, paddingHorizontal: 20, paddingBottom: 24 },
  gap: { gap: 12, marginBottom: 12 },
  title: { fontSize: 30, fontWeight: '700' },
  input: { borderRadius: 12, padding: 14, fontSize: 16 },
  button: { minHeight: 48, borderRadius: 999, alignItems: 'center', justifyContent: 'center', marginTop: 8 },
  card: { borderRadius: 18, padding: 16, marginBottom: 12, gap: 4 },
  error: { color: '#c0392b' },
});
