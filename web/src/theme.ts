export const THEMES = ['system', 'light', 'dark', 'contrast'] as const;
export type Theme = (typeof THEMES)[number];

export function theme(): Theme {
  try {
    const v = localStorage.getItem('gv-theme') as Theme;
    return THEMES.includes(v) ? v : 'system';
  } catch {
    return 'system';
  }
}

export function setTheme(v: Theme) {
  document.documentElement.dataset.theme = v;
  try { localStorage.setItem('gv-theme', v); } catch { /* not kept */ }
}
