// The basket lives in this browser until an order is placed. Prices and stock are checked by the server then.
export interface CartLine { listingId: string; businessId: string; businessName: string; title: string; priceMinor: number; quantity: number; currency?: string }
const KEY = 'gv-cart';

export function cart(): CartLine[] {
  try { return JSON.parse(localStorage.getItem(KEY) ?? '[]') as CartLine[]; } catch { return []; }
}
const save = (lines: CartLine[]) => localStorage.setItem(KEY, JSON.stringify(lines));
export function addToCart(line: CartLine) {
  const lines = cart();
  const same = lines.find((l) => l.listingId === line.listingId);
  if (same) same.quantity += line.quantity; else lines.push(line);
  save(lines);
}
export const removeFromCart = (ids: string[]) => save(cart().filter((l) => !ids.includes(l.listingId)));
export const setQuantity = (id: string, quantity: number) => save(cart().map((l) => (l.listingId === id ? { ...l, quantity } : l)));
export const clearCart = () => localStorage.removeItem(KEY);
