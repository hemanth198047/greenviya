// Original line drawings, one per plant category. They show the kind of plant, not the species.
const SHAPES: Record<string, string> = {
  TREE: 'M32 58V38M32 38C16 40 12 22 24 18C24 4 44 4 44 18C56 22 50 40 32 38Z',
  SHRUB: 'M32 58V46M14 46C6 36 18 28 24 32C24 20 44 20 42 32C52 28 60 42 46 46Z',
  HERB: 'M32 58V20M32 44C20 44 16 36 16 32C28 32 32 38 32 44M32 34C44 34 48 26 48 22C36 22 32 28 32 34M32 20C26 16 28 8 32 6C36 8 38 16 32 20Z',
  FLOWER: 'M32 58V34M32 26a6 6 0 1 0 .1 0M32 26C24 8 40 8 32 26M38 32C56 24 56 40 38 32M32 38C40 56 24 56 32 38M26 32C8 40 8 24 26 32',
  VEGETABLE: 'M32 26C18 26 20 44 32 58C44 44 46 26 32 26ZM32 26C24 22 22 12 24 8C30 12 32 18 32 26C32 18 34 12 40 8C42 12 40 22 32 26',
  FRUIT: 'M32 22C18 12 8 32 18 48C24 58 30 54 32 52C34 54 40 58 46 48C56 32 46 12 32 22ZM32 22C32 14 36 10 40 8',
  SUCCULENT: 'M32 56C24 40 26 22 32 10C38 22 40 40 32 56C18 52 10 40 8 28C22 30 30 42 32 56C46 52 54 40 56 28C42 30 34 42 32 56',
  CLIMBER: 'M22 60C52 50 14 36 40 24C50 18 44 8 34 8M30 42C18 44 14 36 14 32C24 30 30 36 30 42M40 24C50 30 56 24 56 20C46 16 40 20 40 24',
  INDOOR: 'M22 44H42L39 58H25ZM32 44V24M32 34C20 34 16 24 16 20C28 20 32 26 32 34M32 28C44 28 48 16 48 12C36 12 32 20 32 28',
};

export const PlantArt = ({ category, size = 48 }: { category: string; size?: number }) => (
  <svg width={size} height={size} viewBox="0 0 64 64" fill="none" stroke="var(--green)" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
    <path d={SHAPES[category] ?? SHAPES.HERB} />
  </svg>
);

/** The children's guide: a sprout with a face. */
export const Sprout = () => (
  <svg className="sprout" width="72" height="72" viewBox="0 0 64 64" aria-hidden="true">
    <path d="M32 30C30 14 18 8 8 10C10 24 20 30 32 30C34 16 44 6 56 8C56 22 46 30 32 30Z" fill="var(--leaf)" stroke="var(--green)" strokeWidth="2" />
    <circle cx="32" cy="45" r="15" fill="var(--surface)" stroke="var(--green)" strokeWidth="2" />
    <circle cx="27" cy="43" r="2" fill="var(--ink)" /><circle cx="37" cy="43" r="2" fill="var(--ink)" />
    <path d="M26 50Q32 55 38 50" fill="none" stroke="var(--ink)" strokeWidth="2" strokeLinecap="round" />
  </svg>
);
