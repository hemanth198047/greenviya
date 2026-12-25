import { useEffect, useState } from 'react';
import { Alert, Image, Switch, Text, View } from 'react-native';
import { api, picture } from '../api';
import { t } from '../i18n';
import { useCached } from '../offline';
import { Button, Card, Chips, Input, Screen, takePhoto, useAction, useTheme } from '../ui';

type Back = { back: () => void };

export function Profile({ back }: Back) {
  const c = useTheme();
  const profile = useCached<{ visible: boolean; bio: string | null }>('/me/public-profile');
  const email = useCached<{ verified: boolean; available: boolean }>('/me/email');
  const [visible, setVisible] = useState(false);
  const [bio, setBio] = useState('');
  const { message, busy, run } = useAction();
  useEffect(() => { if (profile.data) { setVisible(profile.data.visible); setBio(profile.data.bio ?? ''); } }, [profile.data]);
  return (
    <Screen title={t('My profile')} back={back} note={message || profile.note} loading={profile.loading} onRefresh={profile.reload}>
      {email.data && <Card title={email.data.verified ? t('Email verified') : t('Email not verified')}>
        {!email.data.verified && email.data.available && <Button quiet title={t('Send verification email')} disabled={busy} onPress={() => run(async () => {
          await api('/me/email/verification', 'POST');
          return t('Check your email.');
        })} />}
      </Card>}
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Switch accessibilityLabel={t('Show my profile')} value={visible} onValueChange={setVisible} /><Text style={{ color: c.ink }}>{t('Show my profile')}</Text>
      </View>
      <Input label={t('About you')} value={bio} onChangeText={setBio} multiline maxLength={500} />
      <Button title={t('Save')} disabled={busy || !profile.data} onPress={() => run(async () => {
        await api('/me/public-profile', 'PUT', { visible, bio });
        return t('Saved');
      })} />
    </Screen>
  );
}

interface Kid { id: string; nickname: string; ageBand: string; activities: number; days: number }

export function Kids({ back }: Back) {
  const list = useCached<Kid[]>('/kids');
  const [name, setName] = useState('');
  const [band, setBand] = useState('6_TO_9');
  const { message, busy, run } = useAction();
  const ACTIVITIES = [['HUNT', 'Nature hunt done'], ['SEED', 'Sowed a seed']] as const;
  return (
    <Screen title={t('Green Kids')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      <Card title={t('You stay signed in. Sit with your child while they use this.')} />
      {list.data?.map((k) => <Card key={k.id} title={k.nickname} lines={[`${t('Activities')}: ${k.activities}`, `${t('Days')}: ${k.days}`]}>
        {ACTIVITIES.map(([code, label]) => <Button key={code} quiet title={t(label)} disabled={busy} onPress={() => run(async () => {
          await api(`/kids/${k.id}/activities`, 'POST', { activity: code });
          await list.reload();
        })} />)}
        <Button quiet title={t('Remove')} onPress={() => Alert.alert(t('Remove'), k.nickname, [{ text: t('Cancel') },
          { text: t('Remove'), style: 'destructive', onPress: () => { void run(async () => { await api(`/kids/${k.id}`, 'DELETE'); await list.reload(); }); } }])} />
      </Card>)}
      <Input label={t('Nickname')} value={name} onChangeText={setName} maxLength={30} />
      <Chips values={['UNDER_6', '6_TO_9', '10_TO_12']} value={band} onChange={setBand} />
      <Button title={t('Add a child')} disabled={busy || !name.trim()} onPress={() => run(async () => {
        await api('/kids', 'POST', { nickname: name.trim(), ageBand: band });
        setName('');
        await list.reload();
      })} />
    </Screen>
  );
}

interface Candidate { commonName: string; scientificName: string; confidencePercent: number; why: string }

export function Identify({ back }: Back) {
  const [preview, setPreview] = useState('');
  const [result, setResult] = useState<{ candidates: Candidate[]; note: string }>();
  const { message, busy, run } = useAction();
  return (
    <Screen title={t('Identify a plant')} back={back} note={message}>
      <Card title={t('The photo is sent to the AI service, if one is set up and you allowed it. Never eat a plant because of this answer.')} />
      <Button title={t('Take a photo')} disabled={busy} onPress={() => run(async () => {
        const uri = await takePhoto();
        if (!uri) return;
        setPreview(uri);
        setResult(undefined);
        const form = new FormData();
        form.append('file', { uri, name: 'photo.jpg', type: 'image/jpeg' } as unknown as Blob);
        setResult(await api('/identify', 'POST', form));
      })} />
      {!!preview && <Image source={{ uri: preview }} accessibilityLabel={t('Last photo taken')} style={{ width: '100%', height: 220, borderRadius: 16 }} />}
      {result?.candidates.map((x) => <Card key={x.scientificName} title={x.commonName} lines={[x.scientificName, `${x.confidencePercent}%`, x.why]} />)}
      {!!result?.note && <Card title={result.note} />}
    </Screen>
  );
}

export function Gallery({ plantId, canEdit }: { plantId: string; canEdit: boolean }) {
  const list = useCached<{ id: string; takenOn: string }[]>(`/plants/${plantId}/photos`);
  const { run } = useAction();
  return (
    <>
      {list.data?.map((p) => <Card key={p.id} title={p.takenOn}>
        <Image source={picture(`/photos/${p.id}/content`)} accessibilityLabel={`${t('Photo')} ${p.takenOn}`} style={{ width: '100%', height: 220, borderRadius: 16 }} />
        {canEdit && <Button quiet title={t('Remove')} onPress={() => Alert.alert(t('Remove'), p.takenOn, [{ text: t('Cancel') },
          { text: t('Remove'), style: 'destructive', onPress: () => { void run(async () => { await api(`/photos/${p.id}`, 'DELETE'); await list.reload(); }); } }])} />}
      </Card>)}
    </>
  );
}
