/** Amounts travel as paise. */
export const inr = (minor: number, currency = 'INR') => new Intl.NumberFormat('en-IN', { style: 'currency', currency }).format(minor / 100);
export const toMinor = (rupees: string) => Math.round(Number(rupees) * 100);
