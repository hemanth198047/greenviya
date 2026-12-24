import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api';
import { cart, removeFromCart, setQuantity, type CartLine } from '../cart';
import { inr, toMinor } from '../money';
import { Empty, Field, Form, Options, State, date, label, text, today, useLoad } from '../ui';

function SellerBasket({ lines, onChange }: { lines: CartLine[]; onChange: () => void }) {
  const nav = useNavigate();
  const [fulfilment, setFulfilment] = useState('PICKUP');
  const fee = useLoad(() => api<{ deliveryFeeMinor: number }>(`/market/businesses/${lines[0].businessId}/delivery-fee`), [lines[0].businessId]);
  const goods = lines.reduce((sum, l) => sum + l.priceMinor * l.quantity, 0);
  const extra = fulfilment === 'DELIVERY' ? fee.data?.deliveryFeeMinor ?? 0 : 0;
  return (
    <article className="card">
      <h3>{lines[0].businessName}</h3>
      <ul className="list">{lines.map((l) => (
        <li key={l.listingId}><div><strong>{l.title}</strong><small>{inr(l.priceMinor)} each</small></div>
          <div className="actions">
            <input aria-label={`Quantity of ${l.title}`} type="number" min={1} max={1000} value={l.quantity} onChange={(e) => { setQuantity(l.listingId, Math.max(1, Number(e.target.value) || 1)); onChange(); }} />
            <button className="link" onClick={() => { removeFromCart([l.listingId]); onChange(); }}>Remove</button>
          </div></li>
      ))}</ul>
      <p>Total: <strong>{inr(goods + extra)}</strong>{extra > 0 && ` including ${inr(extra)} delivery`}</p>
      <Form submit="Place order" onSubmit={async (v) => {
        await api('/market/orders', 'POST', { items: lines.map((l) => ({ listingId: l.listingId, quantity: l.quantity })), fulfilment, address: text(v.address), phone: text(v.phone), preferredDate: null, note: text(v.note) });
        removeFromCart(lines.map((l) => l.listingId));
        nav('/orders');
      }}>
        <Field label="How"><select value={fulfilment} onChange={(e) => setFulfilment(e.target.value)}><Options values={['PICKUP', 'DELIVERY']} /></select></Field>
        {fulfilment === 'DELIVERY' && <Field label="Address"><textarea name="address" required maxLength={500} /></Field>}
        <Field label="Phone"><input name="phone" type="tel" required={fulfilment === 'DELIVERY'} maxLength={30} /></Field>
        <Field label="Note"><input name="note" maxLength={500} /></Field>
      </Form>
    </article>
  );
}

export function CartPage() {
  const [lines, setLines] = useState(cart);
  const sellers = [...new Set(lines.map((l) => l.businessId))];
  return (
    <>
      <h1>Basket</h1>
      <p className="muted">Each seller is ordered from separately.</p>
      {sellers.length ? sellers.map((id) => <SellerBasket key={id} lines={lines.filter((l) => l.businessId === id)} onChange={() => setLines(cart())} />)
        : <Empty title="Your basket is empty"><Link to="/market">Browse the market</Link></Empty>}
    </>
  );
}

interface Tracking { deliveryStatus: string | null; tracking: string | null; returnRequest: { status: string; reason: string; sellerNote: string | null } | null }

export function Fulfilment({ orderId, selling, status, fulfilment }: { orderId: string; selling: boolean; status: string; fulfilment: string }) {
  const t = useLoad(() => api<Tracking>(`/market/orders/${orderId}/tracking`), [orderId, status]);
  const r = t.data?.returnRequest;
  const decide = async (next: string) => { await api(`/market/orders/${orderId}/return`, 'PUT', { status: next, note: null }); t.reload(); };
  if (!t.data) return null;
  return (
    <>
      {t.data.deliveryStatus && <p>Delivery: {label(t.data.deliveryStatus)}{t.data.tracking && ` · ${t.data.tracking}`}</p>}
      {selling && status === 'ACCEPTED' && fulfilment === 'DELIVERY' && (
        <Form submit="Update delivery" onSubmit={async (v) => { await api(`/market/orders/${orderId}/delivery`, 'PUT', { status: v.status, tracking: text(v.tracking) }); t.reload(); }}>
          <div className="grid2"><Field label="Stage"><select name="status"><Options values={['PREPARING', 'DISPATCHED', 'DELIVERED']} /></select></Field>
            <Field label="Courier and tracking number"><input name="tracking" maxLength={200} /></Field></div>
        </Form>
      )}
      {r && <p className="banner">Return {label(r.status).toLowerCase()}: {r.reason}</p>}
      {selling && r?.status === 'REQUESTED' && <div className="actions"><button onClick={() => decide('APPROVED')}>Approve return</button><button className="ghost" onClick={() => decide('REJECTED')}>Refuse</button></div>}
      {selling && r?.status === 'APPROVED' && <button onClick={() => decide('RECEIVED')}>Goods received back</button>}
      {!selling && !r && status === 'COMPLETED' && fulfilment !== 'SERVICE' && (
        <details><summary>Return these goods</summary>
          <Form submit="Request return" onSubmit={async (v) => { await api(`/market/orders/${orderId}/return`, 'POST', { reason: v.reason }); t.reload(); }}>
            <Field label="Why?"><input name="reason" required maxLength={500} /></Field>
          </Form>
        </details>
      )}
    </>
  );
}

interface Quote { id: string; businessName: string; buyer: string; details: string; status: string; priceMinor: number | null; quoteNote: string | null; validUntil: string | null }

export function QuotesPage() {
  const [selling, setSelling] = useState(false);
  const list = useLoad(() => api<Quote[]>(`/market/quotes?selling=${selling}`), [selling]);
  const nav = useNavigate();
  return (
    <>
      <h1>Quotations</h1>
      <div className="actions">
        <button className={selling ? 'ghost' : ''} onClick={() => setSelling(false)}>I asked</button>
        <button className={selling ? '' : 'ghost'} onClick={() => setSelling(true)}>I was asked</button>
      </div>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <>{list.data!.map((q) => (
        <article key={q.id} className="card">
          <h3>{selling ? q.buyer : q.businessName}</h3><small>{label(q.status)}</small><p className="pre">{q.details}</p>
          {q.priceMinor && <p><strong>{inr(q.priceMinor)}</strong> valid until {date(q.validUntil!)}{q.quoteNote && ` · ${q.quoteNote}`}</p>}
          {!selling && q.status === 'QUOTED' && <button onClick={async () => { if (confirm('Accept this price and create a booking?')) { await api(`/market/quotes/${q.id}/accept`, 'POST'); nav('/orders'); } }}>Accept</button>}
          {(q.status === 'REQUESTED' || q.status === 'QUOTED') && <button className="link" onClick={async () => { await api(`/market/quotes/${q.id}/decline`, 'POST'); list.reload(); }}>Decline</button>}
          {selling && (q.status === 'REQUESTED' || q.status === 'QUOTED') && (
            <Form submit="Send quotation" onSubmit={async (v) => { await api(`/market/quotes/${q.id}/offer`, 'PUT', { priceMinor: toMinor(v.price), note: text(v.note), validUntil: v.until }); list.reload(); }}>
              <div className="grid2"><Field label="Price (₹)"><input name="price" type="number" min={1} step="0.01" required /></Field>
                <Field label="Valid until"><input name="until" type="date" min={today()} required /></Field></div>
              <Field label="Note"><input name="note" maxLength={1000} /></Field>
            </Form>
          )}
        </article>
      ))}</> : <Empty title="No quotations" />}</State>
    </>
  );
}

export function SalesSummary() {
  const s = useLoad(() => api<{ totals: { orders: number; completed: number; paid_minor: number }; top: { title: string; quantity: number }[] }>('/market/sales'));
  if (!s.data?.totals.orders) return null;
  return (
    <section><h2>Last 90 days</h2>
      <p>{s.data.totals.orders} orders · {s.data.totals.completed} completed · {inr(s.data.totals.paid_minor)} paid</p>
      <ul className="list">{s.data.top.map((t) => <li key={t.title}><strong>{t.title}</strong><small>{t.quantity} ordered</small></li>)}</ul>
    </section>
  );
}

export function DeliveryFee({ businessId }: { businessId: string }) {
  const fee = useLoad(() => api<{ deliveryFeeMinor: number }>(`/market/businesses/${businessId}/delivery-fee`), [businessId]);
  if (!fee.data) return null;
  return (
    <Form submit="Save delivery charge" reset={false} onSubmit={(v) => api(`/market/businesses/${businessId}/delivery-fee`, 'PUT', { deliveryFeeMinor: toMinor(v.fee) })}>
      <Field label="Delivery charge per order (₹)"><input name="fee" type="number" min={0} step="0.01" defaultValue={fee.data.deliveryFeeMinor / 100} required /></Field>
    </Form>
  );
}
