import { useState } from 'react';
import { Switch, Text, View } from 'react-native';
import { api, signIn } from '../api';
import { Button, Input, Screen, useAction, useTheme } from '../ui';
import { t } from '../i18n';

export function SignIn({ onDone }: { onDone: () => void }) {
  const c = useTheme();
  const [register, setRegister] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [name, setName] = useState('');
  const [adult, setAdult] = useState(false);
  const [needCode, setNeedCode] = useState(false);
  const [code, setCode] = useState('');
  const { message, busy, run } = useAction();
  return (
    <Screen title="Greenviya">
      {register && <Input label={t('Your name')} value={name} onChangeText={setName} maxLength={80} />}
      <Input label={t('Email')} autoCapitalize="none" keyboardType="email-address" value={email} onChangeText={setEmail} />
      <Input label={register ? t('Password (at least 10 characters)') : t('Password')} secureTextEntry value={password} onChangeText={setPassword} />
      {register && <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Switch accessibilityLabel={t('I am 18 or older')} value={adult} onValueChange={setAdult} /><Text style={{ color: c.ink }}>{t('I am 18 or older')}</Text>
      </View>}
      {!register && needCode && <Input label={t('Code from your app, or a recovery code')} autoCapitalize="characters" value={code} onChangeText={setCode} maxLength={20} />}
      {!!message && <Text style={{ color: c.ink }}>{message}</Text>}
      <Button title={register ? t('Create account') : t('Sign in')} disabled={busy} onPress={() => run(async () => {
        try {
          await signIn(register ? '/auth/register' : '/auth/login', register
            ? { email: email.trim(), password, displayName: name.trim(), adultConfirmed: adult }
            : { email: email.trim(), password, code: code.trim() || undefined });
        } catch (e) {
          if ((e as Error).message.includes('authenticator')) setNeedCode(true);
          throw e;
        }
        onDone();
      })} />
      <Button quiet title={register ? t('I already have an account') : t('Create a new account')} onPress={() => setRegister(!register)} />
      {!register && <Button quiet title={t('Forgot your password?')} disabled={busy || !email.trim()} onPress={() => run(async () => {
        await api('/auth/forgot', 'POST', { email: email.trim() });
        return 'If that address has an account, a reset link is on its way.';
      })} />}
    </Screen>
  );
}
