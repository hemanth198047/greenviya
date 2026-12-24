import { describe, expect, it } from 'vitest';
import { arrange, crowded, shoppingList } from './planning';
import type { Species } from './types';

const plant = (id: string, category: string) => ({ id, category, commonName: id }) as Species;
const tree = plant('tree', 'TREE'), herb = plant('herb', 'HERB');

describe('garden planning', () => {
  it('puts the widest plants along the top and counts what does not fit', () => {
    const { items, left } = arrange([herb, tree], 4, 3.2);
    expect(items[0].label).toBe('tree');
    expect(items.length + left).toBe(2);
  });
  it('warns when two plants are too close', () => {
    const at = (x: number) => ({ label: 'herb', speciesId: 'herb', x, y: 0 });
    expect(crowded([at(0), at(0.05)], [herb])).toHaveLength(1);
    expect(crowded([at(0), at(1)], [herb])).toHaveLength(0);
  });
  it('groups the shopping list', () => {
    const item = { label: 'herb', speciesId: 'herb', x: 0, y: 0 };
    expect(shoppingList([item, item], [herb])[0].count).toBe(2);
  });
});
