import Constants from 'expo-constants';
import * as Device from 'expo-device';
import * as Notifications from 'expo-notifications';
import * as SecureStore from 'expo-secure-store';
import { api } from './api';

const KEY = 'gv_push';

/** Asks for permission and registers this phone. Returns a message saying what happened. */
export async function enablePush(): Promise<string> {
  if (!Device.isDevice) return 'Notifications need a physical phone.';
  const projectId = Constants.expoConfig?.extra?.eas?.projectId ?? Constants.easConfig?.projectId;
  if (!projectId) return 'Notifications are not set up in this build.';
  await Notifications.setNotificationChannelAsync('default', { name: 'Reminders', importance: Notifications.AndroidImportance.DEFAULT });
  const permission = await Notifications.requestPermissionsAsync();
  if (!permission.granted) return 'Permission was not given.';
  const token = (await Notifications.getExpoPushTokenAsync({ projectId })).data;
  await api('/me/push-tokens', 'POST', { token });
  await SecureStore.setItemAsync(KEY, token);
  return 'This phone is registered. Delivery depends on the server having push turned on.';
}

export async function disablePush() {
  const token = await SecureStore.getItemAsync(KEY);
  if (token) await api('/me/push-tokens', 'DELETE', { token }).catch(() => {});
  await SecureStore.deleteItemAsync(KEY);
}
