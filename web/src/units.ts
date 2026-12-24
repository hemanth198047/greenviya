// Values are stored in metric. These convert for display and for typed input.
let imperial = false;
export const setUnits = (units: string) => { imperial = units === 'IMPERIAL'; };

const show = (v: number, unit: string, digits = 0) => `${v.toLocaleString(undefined, { maximumFractionDigits: digits })} ${unit}`;

export const temp = (c: number) => (imperial ? `${Math.round(c * 9 / 5 + 32)}°F` : `${Math.round(c)}°C`);
export const rain = (mm: number) => (imperial ? show(mm / 25.4, 'in', 1) : show(mm, 'mm'));
export const area = (m2: number) => (imperial ? show(m2 * 10.7639, 'ft²') : show(m2, 'm²', 1));
export const volume = (l: number) => (imperial ? show(l * 0.264172, 'gal', 1) : show(l, 'L', 1));
export const weight = (g: number) => (imperial ? show(g / 453.592, 'lb', 2) : show(g / 1000, 'kg', 2));

export const areaUnit = () => (imperial ? 'ft²' : 'm²');
export const volumeUnit = () => (imperial ? 'gal' : 'L');
export const weightUnit = () => (imperial ? 'oz' : 'g');

const round = (v: number) => Math.round(v * 100) / 100;
/** For form defaults: a stored metric value in the viewer's unit. */
export const areaShown = (m2: number | null | undefined) => (m2 == null ? '' : imperial ? round(m2 * 10.7639) : m2);
export const volumeShown = (l: number | null | undefined) => (l == null ? '' : imperial ? round(l * 0.264172) : l);
/** For submitting: what was typed, back to metric. */
export const areaStored = (v: number | null) => (v == null || !imperial ? v : round(v / 10.7639));
export const volumeStored = (v: number | null) => (v == null || !imperial ? v : round(v / 0.264172));
export const weightStored = (v: number | null) => (v == null || !imperial ? v : round(v * 28.3495));
