import type { Species } from './types';

export interface Item { label: string; speciesId: string | null; x: number; y: number; kind?: string | null }
export const isPlant = (i: Item) => !i.kind || i.kind === 'PLANT';

// Rough spacing for container and home gardens, in metres. A starting point, not horticultural advice.
const SPACING: Record<string, number> = { TREE: 3, FRUIT: 1.5, SHRUB: 1, FLOWER: 0.35, VEGETABLE: 0.45, HERB: 0.3, INDOOR: 0.5, SUCCULENT: 0.25, CLIMBER: 0.5 };
export const spacing = (s?: Species) => SPACING[s?.category ?? ''] ?? 0.4;

/** Rows with the tallest plants at the top edge (treated as north), so they shade the others least. */
export function arrange(chosen: Species[], widthM: number, depthM: number): { items: Item[]; left: number } {
  const sorted = [...chosen].sort((a, b) => spacing(b) - spacing(a));
  const items: Item[] = [];
  let x = 0, y = 0, row = 0;
  for (const s of sorted) {
    const gap = spacing(s);
    if (x + gap > widthM) { x = 0; y += row; row = 0; }
    if (y + gap > depthM || gap > widthM) continue;
    items.push({ label: s.commonName, speciesId: s.id, x: Math.round((x + gap / 2) * 100) / 100, y: Math.round((y + gap / 2) * 100) / 100 });
    x += gap;
    row = Math.max(row, gap);
  }
  return { items, left: chosen.length - items.length };
}

export function crowded(all: Item[], species: Species[]): string[] {
  const items = all.filter(isPlant);
  const out = new Set<string>();
  items.forEach((a, i) => items.slice(i + 1).forEach((b) => {
    const need = (spacing(species.find((s) => s.id === a.speciesId)) + spacing(species.find((s) => s.id === b.speciesId))) / 2;
    if (Math.hypot(a.x - b.x, a.y - b.y) < need * 0.8) out.add(`${a.label} and ${b.label} are close together (allow about ${need.toFixed(2)} m).`);
  }));
  return [...out];
}

export function shoppingList(items: Item[], species: Species[]) {
  const counts = new Map<string, { name: string; count: number; s?: Species }>();
  for (const i of items.filter(isPlant)) {
    const key = i.speciesId ?? i.label;
    const entry = counts.get(key) ?? { name: i.label, count: 0, s: species.find((s) => s.id === i.speciesId) };
    entry.count++;
    counts.set(key, entry);
  }
  return [...counts.values()];
}
