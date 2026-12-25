import { useState } from 'react';
import { Alert, Image, Linking } from 'react-native';
import { api, picture } from '../api';
import { t } from '../i18n';
import { useCached } from '../offline';
import { Button, Card, Chips, Input, Screen, nice, useAction } from '../ui';

type Back = { back: () => void };
interface Listing { id: string; businessName: string; kind: string; title: string; description: string; priceMinor: number; stock: number | null; currency: string }
const money = (minor: number, currency: string) => `${currency} ${(minor / 100).toFixed(2)}`;

export function Market({ back }: Back) {
  const [q, setQ] = useState('');
  const list = useCached<Listing[]>(`/market/listings?q=${encodeURIComponent(q.trim())}`);
  const [open, setOpen] = useState<Listing>();
  if (open) return <Order listing={open} back={() => { setOpen(undefined); void list.reload(); }} />;
  return (
    <Screen title={t('Marketplace')} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      <Input label={t('Search')} value={q} onChangeText={setQ} />
      {list.data?.map((l) => <Card key={l.id} title={l.title} lines={[l.businessName, money(l.priceMinor, l.currency), nice(l.kind)]} onPress={() => setOpen(l)} />)}
    </Screen>
  );
}

function Order({ listing: l, back }: Back & { listing: Listing }) {
  const service = l.kind === 'SERVICE';
  const [how, setHow] = useState(service ? 'SERVICE' : 'PICKUP');
  const [quantity, setQuantity] = useState('1');
  const [address, setAddress] = useState('');
  const [phone, setPhone] = useState('');
  const [date, setDate] = useState('');
  const [ask, setAsk] = useState('');
  const [hasPhoto, setHasPhoto] = useState(true);
  const { message, busy, run } = useAction();
  const businessId = (l as Listing & { businessId: string }).businessId;
  const ready = (how === 'PICKUP' || (address.trim() && phone.trim())) && (!service || date);
  return (
    <Screen title={l.title} back={back} note={message}>
      {hasPhoto && <Image source={picture(`/attachments/listing/${l.id}`)} accessibilityLabel={l.title} onError={() => setHasPhoto(false)} style={{ width: '100%', height: 220, borderRadius: 16 }} />}
      <Card title={money(l.priceMinor, l.currency)} lines={[l.businessName, l.description, l.stock === 0 && t('Out of stock')]} />
      {!service && <>
        <Input label={t('Quantity')} keyboardType="number-pad" value={quantity} onChangeText={setQuantity} />
        <Chips values={['PICKUP', 'DELIVERY']} value={how} onChange={setHow} />
      </>}
      {service && <Input label={t('Preferred date (YYYY-MM-DD)')} value={date} onChangeText={setDate} />}
      {how !== 'PICKUP' && <Input label={t('Address')} value={address} onChangeText={setAddress} multiline />}
      <Input label={t('Phone')} keyboardType="phone-pad" value={phone} onChangeText={setPhone} />
      <Card title={t('The seller sees your name, address and phone number.')} />
      <Button title={service ? t('Request booking') : t('Place order')} disabled={busy || !ready || l.stock === 0} onPress={() => Alert.alert(t('Place order'), `${l.title} · ${quantity} × ${money(l.priceMinor, l.currency)}`, [{ text: t('Cancel') }, { text: t('Confirm'), onPress: () => { void run(async () => {
        await api('/market/orders', 'POST', { items: [{ listingId: l.id, quantity: service ? 1 : Number(quantity) || 1 }], fulfilment: how, address: address.trim() || null, phone: phone.trim() || null, preferredDate: date || null });
        return t('Sent to the seller. See My orders.');
      }); } }])} />
      <Input label={t('Ask for a quotation')} value={ask} onChangeText={setAsk} multiline maxLength={2000} />
      <Button quiet title={t('Send')} disabled={busy || !ask.trim()} onPress={() => run(async () => {
        await api(`/market/businesses/${businessId}/quotes`, 'POST', { details: ask.trim() });
        setAsk('');
        return t('Sent. See Quotations for the reply.');
      })} />
    </Screen>
  );
}

interface OrderRow { order: { id: string; businessName: string; status: string; paymentStatus: string; totalMinor: number; currency: string; createdAt: string }; items: { title: string; quantity: number }[] }

export function Orders({ back }: Back) {
  const list = useCached<OrderRow[]>('/market/orders?selling=false');
  const { message, busy, run } = useAction();
  return (
    <Screen title={t('My orders')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map(({ order: o, items }) => <Card key={o.id} title={o.businessName}
        lines={[items.map((i) => `${i.quantity} × ${i.title}`).join(', '), money(o.totalMinor, o.currency), `${nice(o.status)} · ${nice(o.paymentStatus)}`, o.createdAt.slice(0, 10)]}>
        {o.status === 'PLACED' && o.paymentStatus === 'UNPAID' && <Button quiet title={t('Cancel order')} disabled={busy} onPress={() => run(async () => {
          await api(`/market/orders/${o.id}/actions`, 'POST', { action: 'CANCEL' });
          await list.reload();
        })} />}
        {o.status === 'ACCEPTED' && o.paymentStatus === 'UNPAID' && o.currency === 'INR' && <Button quiet title={t('Pay online')} disabled={busy} onPress={() => run(async () => {
          const r = await api<{ url: string }>(`/market/orders/${o.id}/payment-link`, 'POST');
          await Linking.openURL(r.url);
        })} />}
      </Card>)}
    </Screen>
  );
}

interface Quote { id: string; businessName: string; details: string; status: string; priceMinor: number | null; quoteNote: string | null; currency: string }

export function Quotes({ back }: Back) {
  const list = useCached<Quote[]>('/market/quotes?selling=false');
  const [open, setOpen] = useState<Quote>();
  const { message, busy, run } = useAction();
  if (open) return <QuoteThread quote={open} back={() => setOpen(undefined)} />;
  const answer = (q: Quote, what: 'accept' | 'decline') => run(async () => { await api(`/market/quotes/${q.id}/${what}`, 'POST'); await list.reload(); });
  return (
    <Screen title={t('Quotations')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((q) => <Card key={q.id} title={q.businessName} lines={[q.details, nice(q.status), q.priceMinor != null && money(q.priceMinor, q.currency), q.quoteNote]} onPress={() => setOpen(q)}>
        {q.status === 'QUOTED' && <Button title={t('Accept')} disabled={busy} onPress={() => { void answer(q, 'accept'); }} />}
        {(q.status === 'REQUESTED' || q.status === 'QUOTED') && <Button quiet title={t('Decline')} disabled={busy} onPress={() => { void answer(q, 'decline'); }} />}
      </Card>)}
    </Screen>
  );
}

function QuoteThread({ quote, back }: Back & { quote: Quote }) {
  const list = useCached<{ id: string; mine: boolean; body: string }[]>(`/market/quotes/${quote.id}/messages`);
  const [body, setBody] = useState('');
  const { message, busy, run } = useAction();
  return (
    <Screen title={quote.businessName} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((m) => <Card key={m.id} title={m.mine ? t('You') : quote.businessName} lines={[m.body]} />)}
      <Input label={t('Message')} value={body} onChangeText={setBody} multiline maxLength={1000} />
      <Button title={t('Send')} disabled={busy || !body.trim()} onPress={() => run(async () => {
        await api(`/market/quotes/${quote.id}/messages`, 'POST', { body: body.trim() });
        setBody('');
        await list.reload();
      })} />
    </Screen>
  );
}
