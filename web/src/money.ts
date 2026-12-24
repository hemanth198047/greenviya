/** Amounts travel as paise. */
export const inr = (minor: number) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' }).format(minor / 100);
export const toMinor = (rupees: string) => Math.round(Number(rupees) * 100);
