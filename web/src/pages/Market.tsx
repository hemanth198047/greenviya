import { Picture } from './Shared';
import { BusinessEdit } from './Open';
import { NearbySellers, Qualification, SellerTools, Slots } from './Social';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api';
import { inr, toMinor } from '../money';
import { addToCart } from '../cart';
import { DeliveryFee, Fulfilment, SalesSummary } from './Trade';
import { Empty, Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { t } from '../i18n';

interface Business { currency?: string; id: string; kind: 'NURSERY' | 'SERVICE'; name: string; description: string; locality: string | null; contactPhone: string | null; status: string; reviewNote: string | null; rating: number | null; reviews: number }
interface Listing { id: string; businessId: string; businessName: string; locality: string | null; kind: string; title: string; description: string; priceMinor: number; currency: string; stock: number | null; active: boolean; rating: number | null }
interface Order { order: { id: string; businessName: string; selling: boolean; buyer: string | null; status: string; paymentStatus: string; totalMinor: number; currency: string; fulfilment: string; address: string | null; phone: string | null; preferredDate: string | null; note: string | null; createdAt: string; reviewed: boolean }; items: { title: string; unitPriceMinor: number; quantity: number }[] }
const KINDS = ['PLANT', 'SEED', 'SOIL', 'POT', 'TOOL', 'OTHER', 'SERVICE'];

export async function report(targetType: string, targetId: string) {
  const reason = prompt('Why are you reporting this?');
  if (!reason?.trim()) return;
  await api('/reports', 'POST', { targetType, targetId, reason }).then(() => alert('Thank you. The report has been recorded.')).catch((e: Error) => alert(e.message));
}

function OrderForm({ listing }: { listing: Listing }) {
  const nav = useNavigate();
  const service = listing.kind === 'SERVICE';
  const [fulfilment, setFulfilment] = useState(service ? 'SERVICE' : 'PICKUP');
  return (
    <Form submit={service ? 'Request booking' : 'Place order'} onSubmit={async (v) => {
      await api('/market/orders', 'POST', { items: [{ listingId: listing.id, quantity: service ? 1 : Number(v.quantity) }], fulfilment, address: text(v.address), phone: text(v.phone), preferredDate: v.preferredDate || null, note: text(v.note) });
      nav('/orders');
    }}>
      {!service && <div className="grid2">
        <Field label={t('Quantity')}><input name="quantity" type="number" min={1} max={listing.stock ?? 1} defaultValue={1} required /></Field>
        <Field label={t('How')}><select value={fulfilment} onChange={(e) => setFulfilment(e.target.value)}><Options values={['PICKUP', 'DELIVERY']} /></select></Field>
      </div>}
      {service && <Field label={t('Preferred date')}><input name="preferredDate" type="date" min={today()} required /></Field>}
      {fulfilment !== 'PICKUP' && <Field label={t('Address')}><textarea name="address" required maxLength={500} /></Field>}
      <Field label={fulfilment === 'PICKUP' ? 'Phone (optional)' : 'Phone'}><input name="phone" type="tel" required={fulfilment !== 'PICKUP'} maxLength={30} /></Field>
      <Field label={t('Note to the seller')}><input name="note" maxLength={500} /></Field>
      <small>{t('The seller sees your name, and the address and phone number you enter here.')}</small>
    </Form>
  );
}

function ListingCard({ l, orderable }: { l: Listing; orderable: boolean }) {
  const [open, setOpen] = useState(false);
  const [added, setAdded] = useState(false);
  return (
    <article className="card">
      <Picture kind="listing" id={l.id} canEdit={false} />
      <h3>{l.title}</h3>
      <small>{label(l.kind)} · <Link to={`/market/${l.businessId}`}>{l.businessName}</Link>{l.locality ? ` · ${l.locality}` : ''}{l.rating ? ` · ★ ${l.rating.toFixed(1)}` : ''}</small>
      <p>{l.description}</p>
      <p><strong>{inr(l.priceMinor, l.currency)}</strong>{l.stock != null && <span className="muted"> · {l.stock ? `${l.stock} in stock` : 'out of stock'}</span>}</p>
      <div className="actions">
        {orderable && l.stock !== 0 && <button aria-expanded={open} onClick={() => setOpen(!open)}>{l.kind === 'SERVICE' ? 'Book' : 'Order'}</button>}
        <button className="link" onClick={() => report('LISTING', l.id)}>{t('Report')}</button>
      </div>
      {orderable && l.kind !== 'SERVICE' && l.stock !== 0 && <button className="ghost" onClick={() => { addToCart({ currency: l.currency, listingId: l.id, businessId: l.businessId, businessName: l.businessName, title: l.title, priceMinor: l.priceMinor, quantity: 1 }); setAdded(true); }}>{added ? 'In basket ✓' : 'Add to basket'}</button>}
      {open && <OrderForm listing={l} />}
    </article>
  );
}

export function MarketPage() {
  const [q, setQ] = useState('');
  const [kind, setKind] = useState('');
  const list = useLoad(() => api<Listing[]>(`/market/listings?q=${encodeURIComponent(q)}&kind=${kind}`), [q, kind]);
  return (
    <>
      <h1>{t('Marketplace')}</h1>
      <NearbySellers />
      <div className="actions"><Link className="button" to="/cart">{t('Basket')}</Link><Link className="button" to="/orders">{t('My orders')}</Link><Link className="button" to="/quotes">{t('Quotations')}</Link><Link className="button" to="/selling">{t('Sell or offer services')}</Link></div>
      <div className="grid2">
        <Field label={t('Search')}><input value={q} onChange={(e) => setQ(e.target.value)} /></Field>
        <Field label={t('Type')}><select value={kind} onChange={(e) => setKind(e.target.value)}><option value="">{t('Everything')}</option><Options values={KINDS} /></select></Field>
      </div>
      <State data={list.data} error={list.error}>{() => list.data!.length
        ? <div className="cards">{list.data!.map((l) => <ListingCard key={l.id} l={l} orderable />)}</div>
        : <Empty title={t('Nothing listed yet')} />}</State>
    </>
  );
}

export function BusinessPage() {
  const { id = '' } = useParams();
  const business = useLoad(() => api<Business>(`/market/businesses/${id}`), [id]);
  const listings = useLoad(() => api<Listing[]>(`/market/businesses/${id}/listings`), [id]);
  const reviews = useLoad(() => api<{ id: string; author: string | null; rating: number; body: string | null; sellerReply: string | null }[]>(`/market/businesses/${id}/reviews`), [id]);
  return (
    <State data={business.data} error={business.error}>{() => {
      const b = business.data!;
      return (
        <>
          <h1>{b.name}</h1>
          <small>{b.kind === 'NURSERY' ? 'Nursery' : 'Service provider'}{b.locality ? ` · ${b.locality}` : ''}{b.rating ? ` · ★ ${b.rating.toFixed(1)} from ${b.reviews}` : ''}</small>
          <Picture kind="business" id={id} canEdit={false} />
          <p className="pre">{b.description}</p>
          {b.contactPhone && <p>{t('Phone:')}{' '}{b.contactPhone}</p>}
          <Qualification businessId={id} />
          {b.status === 'APPROVED' && <Slots businessId={id} />}
          <State data={listings.data} error={listings.error}>{() => <div className="cards">{listings.data!.filter((l) => l.active).map((l) => <ListingCard key={l.id} l={l} orderable={b.status === 'APPROVED'} />)}</div>}</State>
          {b.status === 'APPROVED' && <details><summary>{t('Ask for a quotation')}</summary>
            <Form submit="Send request" onSubmit={async (v) => { await api(`/market/businesses/${id}/quotes`, 'POST', { details: v.details }); alert('Sent. See Quotations for the reply.'); }}>
              <Field label={t('What do you need?')}><textarea name="details" required maxLength={2000} /></Field>
            </Form>
          </details>}
          <section>
            <h2>{t('Reviews')}</h2>
            <State data={reviews.data} error={reviews.error}>{() => reviews.data!.length ? <>{reviews.data!.map((r) => (
              <article key={r.id} className="card"><small>{'★'.repeat(r.rating)} · {r.author ?? 'Former member'}</small><p>{r.body}</p>{r.sellerReply && <p className="muted">{t('Seller’s reply:')} {r.sellerReply}</p>}<button className="link" onClick={() => report('REVIEW', r.id)}>{t('Report')}</button></article>
            ))}</> : <p className="muted">{t('No reviews yet.')}</p>}</State>
          </section>
        </>
      );
    }}</State>
  );
}

function OrderCard({ o, payments, reload }: { o: Order; payments: boolean; reload: () => void }) {
  const r = o.order;
  const open = r.status === 'PLACED' || r.status === 'ACCEPTED';
  const act = (action: string) => api(`/market/orders/${r.id}/actions`, 'POST', { action }).then(reload).catch((e: Error) => alert(e.message));
  const pay = () => api<{ url: string }>(`/market/orders/${r.id}/payment-link`, 'POST').then((x) => location.assign(x.url)).catch((e: Error) => alert(e.message));
  return (
    <article className="card">
      <Link to={`/orders/${r.id}/summary`}>{t('Order summary')}</Link>
      <h3>{r.selling ? r.buyer ?? 'Former member' : r.businessName} · {inr(r.totalMinor, r.currency)}</h3>
      <small>{date(r.createdAt)} · {label(r.status)}{' '}{t('· payment:')}{' '}{label(r.paymentStatus)}</small>
      <ul>{o.items.map((i, n) => <li key={n}>{i.quantity} × {i.title}{' '}{t('at')}{' '}{inr(i.unitPriceMinor, r.currency)}</li>)}</ul>
      <p>{label(r.fulfilment)}{r.preferredDate ? ` on ${date(r.preferredDate)}` : ''}{r.address ? ` · ${r.address}` : ''}{r.phone ? ` · ${r.phone}` : ''}</p>
      {r.note && <p>{t('Note:')}{' '}{r.note}</p>}
      <Fulfilment orderId={r.id} selling={r.selling} status={r.status} fulfilment={r.fulfilment} />
      <div className="actions">
        {r.selling && r.status === 'PLACED' && <button onClick={() => act('ACCEPT')}>{t('Accept')}</button>}
        {r.selling && r.status === 'ACCEPTED' && <button onClick={() => act('COMPLETE')}>{t('Mark completed')}</button>}
        {r.selling && r.status !== 'CANCELLED' && r.paymentStatus === 'UNPAID' && <button className="ghost" onClick={() => { if (confirm('Record that you received the money directly?')) act('MARK_PAID'); }}>{t('Payment received')}</button>}
        {!r.selling && r.status === 'ACCEPTED' && r.paymentStatus === 'UNPAID' && (payments && r.currency === 'INR' ? <button onClick={pay}>{t('Pay online')}</button> : <span className="muted">{t('Pay the seller directly.')}</span>)}
        {open && (r.selling || (r.status === 'PLACED' && r.paymentStatus === 'UNPAID')) && <button className="link" onClick={() => { if (confirm('Cancel this order?')) act('CANCEL'); }}>{t('Cancel')}</button>}
      </div>
      {!r.selling && r.status === 'COMPLETED' && !r.reviewed && <Form submit="Post review" onSubmit={async (v) => { await api(`/market/orders/${r.id}/review`, 'POST', { rating: Number(v.rating), body: text(v.body) }); reload(); }}>
        <Field label={t('Rating (1 to 5)')}><input name="rating" type="number" min={1} max={5} required /></Field>
        <Field label={t('Your review')}><input name="body" maxLength={1000} /></Field>
      </Form>}
    </article>
  );
}

export function OrdersPage() {
  const [selling, setSelling] = useState(false);
  const list = useLoad(() => api<Order[]>(`/market/orders?selling=${selling}`), [selling]);
  const config = useLoad(() => api<{ paymentsEnabled: boolean }>('/config/public'), []);
  return (
    <>
      <h1>{t('Orders and bookings')}</h1>
      <div className="actions">
        <button className={selling ? 'ghost' : ''} aria-pressed={!selling} onClick={() => setSelling(false)}>{t('I ordered')}</button>
        <button className={selling ? '' : 'ghost'} aria-pressed={selling} onClick={() => setSelling(true)}>{t('I received')}</button>
      </div>
      <State data={list.data} error={list.error}>{() => list.data!.length
        ? <>{list.data!.map((o) => <OrderCard key={o.order.id} o={o} payments={!!config.data?.paymentsEnabled} reload={list.reload} />)}</>
        : <Empty title={t('No orders yet')} />}</State>
    </>
  );
}

function ListingForm({ business, listing, onSaved }: { business: Business; listing?: Listing; onSaved: () => void }) {
  const service = business.kind === 'SERVICE';
  const base = `/market/businesses/${business.id}/listings`;
  return (
    <Form submit={listing ? 'Save' : 'Add listing'} reset={!listing} onSubmit={async (v) => {
      await api(listing ? `${base}/${listing.id}` : base, listing ? 'PUT' : 'POST', { kind: service ? 'SERVICE' : v.kind, title: v.title, description: v.description, priceMinor: toMinor(v.price), stock: service ? null : num(v.stock), active: v.active === 'on' });
      onSaved();
    }}>
      <div className="grid2">
        <Field label={t('Title')}><input name="title" required maxLength={120} defaultValue={listing?.title} /></Field>
        {!service && <Field label={t('Type')}><select name="kind" defaultValue={listing?.kind}><Options values={KINDS.filter((k) => k !== 'SERVICE')} /></select></Field>}
        <Field label={`${t('Price')} (${listing?.currency ?? business.currency})`}><input name="price" type="number" min={1} step="0.01" required defaultValue={listing ? listing.priceMinor / 100 : undefined} /></Field>
        {!service && <Field label={t('Stock')}><input name="stock" type="number" min={0} required defaultValue={listing?.stock ?? undefined} /></Field>}
      </div>
      <Field label={t('Description')}><textarea name="description" required maxLength={2000} defaultValue={listing?.description} /></Field>
      <label className="check"><input type="checkbox" name="active" defaultChecked={listing?.active ?? true} />{' '}{t('Available')}</label>
    </Form>
  );
}

function Inventory({ business }: { business: Business }) {
  const list = useLoad(() => api<Listing[]>(`/market/businesses/${business.id}/listings`), [business.id]);
  return (
    <>
      <State data={list.data} error={list.error}>{() => <>{list.data!.map((l) => (
        <details key={l.id}><summary>{l.title} · {inr(l.priceMinor, l.currency)}{l.stock != null ? ` · ${l.stock} in stock` : ''}{l.active ? '' : ' · hidden by you'}</summary>
          <ListingForm business={business} listing={l} onSaved={list.reload} />
        </details>
      ))}</>}</State>
      <h4>{t('Add a listing')}</h4>
      <ListingForm business={business} onSaved={list.reload} />
    </>
  );
}

export function SellingPage() {
  const list = useLoad(() => api<Business[]>('/market/businesses/mine'), []);
  return (
    <>
      <h1>{t('Sell or offer services')}</h1>
      <SalesSummary />
      <State data={list.data} error={list.error}>{() => <>{list.data!.map((b) => (
        <article key={b.id} className="card">
          <h3><Link to={`/market/${b.id}`}>{b.name}</Link></h3>
          <small>{label(b.status)}{b.reviewNote ? ` · ${b.reviewNote}` : ''}</small>
          {b.status === 'PENDING' && <p className="muted">{t('Listings become public once an administrator approves this business.')}</p>}
          {b.kind === 'NURSERY' && <DeliveryFee businessId={b.id} currency={b.currency} />}
          <Field label={t('Currency (fixed after the first listing)')}><select value={b.currency} onChange={(e) => api(`/market/businesses/${b.id}/currency`, 'PUT', { currency: e.target.value }).then(list.reload).catch((x: Error) => alert(x.message))}>
            {['INR', 'USD', 'EUR', 'GBP', 'AED', 'SGD', 'AUD', 'CAD', 'LKR', 'NPR', 'BDT'].map((c) => <option key={c}>{c}</option>)}</select></Field>
          <BusinessEdit business={b} done={list.reload} />
          <Picture kind="business" id={b.id} canEdit />
          <ListingPictures businessId={b.id} />
          <Inventory business={b} />
          <SellerTools businessId={b.id} />
        </article>
      ))}</>}</State>
      <section>
        <h2>{t('Register a business')}</h2>
        <Form submit="Submit for approval" onSubmit={async (v) => { await api('/market/businesses', 'POST', { ...v, locality: text(v.locality), contactPhone: text(v.contactPhone) }); list.reload(); }}>
          <Field label={t('Type')}><select name="kind"><option value="NURSERY">{t('Nursery (plants and supplies)')}</option><option value="SERVICE">{t('Professional services')}</option></select></Field>
          <Field label={t('Name')}><input name="name" required maxLength={120} /></Field>
          <Field label={t('About')}><textarea name="description" required maxLength={2000} /></Field>
          <Field label={t('Locality')}><input name="locality" maxLength={120} /></Field>
          <Field label={t('Public phone number (optional)')}><input name="contactPhone" type="tel" maxLength={30} /></Field>
        </Form>
      </section>
    </>
  );
}

function ListingPictures({ businessId }: { businessId: string }) {
  const list = useLoad(() => api<{ id: string; title: string }[]>(`/market/businesses/${businessId}/listings`), [businessId]);
  return (
    <details><summary>{t('Listing photos')}</summary>
      {list.data?.map((l) => <div key={l.id}><strong>{l.title}</strong><Picture kind="listing" id={l.id} canEdit /></div>)}
    </details>
  );
}
