import { useState } from 'react';
import { Switch, Text, View } from 'react-native';
import { api, signIn } from '../api';
import { Button, Input, Screen, useAction, useTheme } from '../ui';

export function SignIn({ onDone }: { onDone: () => void }) {
  const c = useTheme();
  const [register, setRegister] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [name, setName] = useState('');
  const [adult, setAdult] = useState(false);
  const { message, busy, run } = useAction();
  return (
    <Screen title="Greenviya">
      {register && <Input label="Your name" value={name} onChangeText={setName} maxLength={80} />}
      <Input label="Email" autoCapitalize="none" keyboardType="email-address" value={email} onChangeText={setEmail} />
      <Input label={register ? 'Password (at least 10 characters)' : 'Password'} secureTextEntry value={password} onChangeText={setPassword} />
      {register && <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Switch accessibilityLabel="I am 18 or older" value={adult} onValueChange={setAdult} /><Text style={{ color: c.ink }}>I am 18 or older</Text>
      </View>}
      {!!message && <Text style={{ color: c.ink }}>{message}</Text>}
      <Button title={register ? 'Create account' : 'Sign in'} disabled={busy} onPress={() => run(async () => {
        await signIn(register ? '/auth/register' : '/auth/login', register
          ? { email: email.trim(), password, displayName: name.trim(), adultConfirmed: adult }
          : { email: email.trim(), password });
        onDone();
      })} />
      <Button quiet title={register ? 'I already have an account' : 'Create a new account'} onPress={() => setRegister(!register)} />
      {!register && <Button quiet title="Forgot your password?" disabled={busy || !email.trim()} onPress={() => run(async () => {
        await api('/auth/forgot', 'POST', { email: email.trim() });
        return 'If that address has an account, a reset link is on its way.';
      })} />}
    </Screen>
  );
}
