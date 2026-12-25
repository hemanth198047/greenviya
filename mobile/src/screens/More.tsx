import { useEffect, useState } from 'react';
import { Alert, Linking, View } from 'react-native';
import { api } from '../api';
import { LANGUAGES, language } from '../i18n';
import { discard, overwrite, pending, sync, useCached, type Pending } from '../offline';
import { enablePush } from '../push';
import { Button, Card, Input, Screen, nice, useAction } from '../ui';
import { Around, Assistants, Goals, Learn, Messages, Security, Sensors, Suggestions, Volunteering } from './Extra';
import { Inspections, Journal, Observe } from './Field';
import { Groups, Organisations, Projects } from './Community';
import { Market, Orders, Quotes } from './Market';
import { Identify, Kids, Profile } from './Personal';
import { t } from '../i18n';

interface Species { id: string; commonName: string; scientificName: string; regionalNames: string; description: string; sunlight: string; toxicityNote: string | null }

function Plants({ back }: { back: () => void }) {
  const list = useCached<Species[]>('/species');
  const [q, setQ] = useState('');
  const word = q.trim().toLowerCase();
  return (
    <Screen title={t('Plants')} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      <Input label={t('Search')} value={q} onChangeText={setQ} />
      {list.data?.filter((s) => `${s.commonName} ${s.scientificName} ${s.regionalNames}`.toLowerCase().includes(word)).map((s) => (
        <Card key={s.id} title={s.commonName} lines={[s.scientificName, s.description, `${nice(s.sunlight)} sun`, s.toxicityNote && `Safety: ${s.toxicityNote}`]} />
      ))}
    </Screen>
  );
}

function Alerts({ back }: { back: () => void }) {
  const list = useCached<{ id: string; title: string; body: string }[]>('/notifications');
  return (
    <Screen title={t('Alerts')} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((n) => <Card key={n.id} title={n.title} lines={[n.body]} />)}
    </Screen>
  );
}

function Waiting({ back }: { back: () => void }) {
  const [items, setItems] = useState<Pending[]>([]);
  const { message, busy, run } = useAction();
  const load = () => { void pending().then(setItems); };
  useEffect(load, []);
  return (
    <Screen title={t('Waiting to send')} back={back} note={message || (items.length ? '' : 'Everything has been sent.')}>
      <Button title={t('Send now')} disabled={busy || !items.length} onPress={() => run(async () => {
        const left = await sync();
        load();
        return left ? `${left} still waiting.` : 'All sent.';
      })} />
      {items.map((i) => (
        <Card key={i.ref} title={i.label} lines={[i.problem ? `Refused: ${i.problem}` : 'Not sent yet']}>
          {!!i.problem && i.body.baseVersion !== undefined && <Button quiet title={t('Keep my version')} onPress={() => run(async () => { await overwrite(i.ref); load(); return ''; })} />}
          <Button quiet title={t('Discard')} onPress={() => Alert.alert('Discard this record?', i.label, [{ text: 'Keep' }, { text: 'Discard', style: 'destructive', onPress: () => { void discard(i.ref).then(load); } }])} />
        </Card>
      ))}
    </Screen>
  );
}

const WEB = process.env.EXPO_PUBLIC_WEB_URL ?? 'http://10.0.2.2:5173';

const PAGES = { identify: ['Identify a plant', Identify], community: ['Community', Groups], market: ['Marketplace', Market], orders: ['My orders', Orders], quotes: ['Quotations', Quotes], projects: ['Projects', Projects], orgs: ['Organisations', Organisations], kids: ['Green Kids', Kids], profile: ['My profile', Profile], journal: ['Journal', Journal], observe: ['Observe nature', Observe], plants: ['Plant encyclopedia', Plants], trees: ['Tree inspections', Inspections], alerts: ['Alerts', Alerts], waiting: ['Waiting to send', Waiting],
  around: ['Around you', Around], suggest: ['Plants suggested for you', Suggestions], assistants: ['Specialist assistants', Assistants],
  messages: ['Messages', Messages], learn: ['Learn', Learn], volunteering: ['My volunteering', Volunteering],
  goals: ['Garden goals', Goals], sensors: ['Sensors', Sensors], security: ['Two-step sign-in', Security] } as const;

function DeleteAccount({ back, onDeleted }: { back: () => void; onDeleted: () => void }) {
  const [password, setPassword] = useState('');
  const { message, busy, run } = useAction();
  return (
    <Screen title={t('Delete my account')} back={back} note={message || t('This permanently deletes your account, the gardens you own and everything in them. It cannot be undone.')}>
      <Input label={t('Your password')} secureTextEntry value={password} onChangeText={setPassword} />
      <Button title={t('Delete my account')} disabled={busy || !password} onPress={() => run(async () => {
        await api('/me/delete', 'POST', { password });
        onDeleted();
      })} />
    </Screen>
  );
}

export function More({ onSignOut, onDeleted, onLanguage }: { onSignOut: () => void; onDeleted: () => void; onLanguage: (code: string) => void }) {
  const [deleting, setDeleting] = useState(false);
  const [page, setPage] = useState<keyof typeof PAGES>();
  const { message, run } = useAction();
  if (deleting) return <DeleteAccount back={() => setDeleting(false)} onDeleted={onDeleted} />;
  if (page) {
    const Page = PAGES[page][1];
    return <Page back={() => setPage(undefined)} />;
  }
  return (
    <Screen title={t('More')} note={message}>
      {Object.entries(PAGES).map(([key, [title]]) => <Card key={key} title={t(title)} onPress={() => setPage(key as keyof typeof PAGES)} />)}
      <Button quiet title={t('Turn on reminders')} onPress={() => run(enablePush)} />
      <Button quiet title={t('Sign out')} onPress={() => {
        void pending().then((q) => {
          if (!q.length) return onSignOut();
          Alert.alert('Sign out?', `${q.length} unsent record(s) will be deleted.`, [{ text: 'Stay' }, { text: 'Sign out', style: 'destructive', onPress: onSignOut }]);
        });
      }} />
      <View style={{ flexDirection: 'row', gap: 8, justifyContent: 'center' }}>
        {LANGUAGES.map(([code, name]) => <Button key={code} quiet={code !== language()} title={name} onPress={() => onLanguage(code)} />)}
      </View>
      <Button quiet title={t('Privacy policy')} onPress={() => { void Linking.openURL(`${WEB}/privacy`); }} />
      <Button quiet title={t('Delete my account')} onPress={() => setDeleting(true)} />
    </Screen>
  );
}
