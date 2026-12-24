import { StatusBar } from 'expo-status-bar';
import { useEffect, useState } from 'react';
import { ActivityIndicator, AppState, Pressable, StyleSheet, Text, View, useColorScheme } from 'react-native';
import { hasSession, logout, restore } from './api';
import { loadLanguage, setLanguage, t as tr } from './i18n';
import { claim, clearOffline, sync } from './offline';
import { disablePush } from './push';
import { Gardens } from './screens/Gardens';
import { More } from './screens/More';
import { SignIn } from './screens/SignIn';
import { Today } from './screens/Today';
import { Theme, dark, light } from './ui';

const TABS = ['Today', 'My Garden', 'More'] as const;

export default function App() {
  const c = useColorScheme() === 'dark' ? dark : light;
  const [state, setState] = useState<'checking' | 'out' | 'in'>('checking');
  const [lang, setLang] = useState('en');
  useEffect(() => { void loadLanguage().then(setLang); }, []);
  const [tab, setTab] = useState<(typeof TABS)[number]>('Today');
  useEffect(() => {
    // Without a connection a stored session still opens the saved data.
    restore().then((ok) => setState(ok ? 'in' : 'out')).catch(async () => setState((await hasSession()) ? 'in' : 'out'));
  }, []);
  useEffect(() => {
    if (state !== 'in') return;
    const run = () => { void claim().then((ok) => (ok ? sync() : 0)); };
    run();
    const sub = AppState.addEventListener('change', (s) => { if (s === 'active') run(); });
    return () => sub.remove();
  }, [state]);
  return (
    <Theme.Provider value={c}>
      <View key={lang} style={[s.screen, { backgroundColor: c.bg }]}>
        <StatusBar style="auto" />
        {state === 'checking' && <ActivityIndicator color={c.green} />}
        {state === 'out' && <SignIn onDone={() => setState('in')} />}
        {state === 'in' && <>
          <View style={s.body}>
            {tab === 'Today' && <Today />}
            {tab === 'My Garden' && <Gardens />}
            {tab === 'More' && <More onLanguage={(code) => { void setLanguage(code).then(() => setLang(code)); }}
              onDeleted={async () => { await clearOffline(); await logout(); setTab('Today'); setState('out'); }}
              onSignOut={async () => { await disablePush(); await clearOffline(); await logout(); setTab('Today'); setState('out'); }} />}
          </View>
          <View accessibilityRole="tablist" style={[s.tabs, { backgroundColor: c.card }]}>
            {TABS.map((t) => (
              <Pressable key={t} accessibilityRole="tab" accessibilityState={{ selected: t === tab }} onPress={() => setTab(t)} style={s.tab}>
                <Text style={{ color: t === tab ? c.green : c.muted, fontWeight: t === tab ? '700' : '400' }}>{tr(t)}</Text>
              </Pressable>
            ))}
          </View>
        </>}
      </View>
    </Theme.Provider>
  );
}

const s = StyleSheet.create({
  screen: { flex: 1, paddingTop: 56 },
  body: { flex: 1 },
  tabs: { flexDirection: 'row', paddingBottom: 20 },
  tab: { flex: 1, minHeight: 56, alignItems: 'center', justifyContent: 'center' },
});
