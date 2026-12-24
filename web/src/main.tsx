import { setTheme, theme } from './theme';
import { StrictMode } from 'react';
setTheme(theme());
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import './styles.css';

document.documentElement.lang = localStorage.getItem('gv-lang') ?? 'en';
document.documentElement.dataset.theme = localStorage.getItem('gv-theme') ?? 'system';
if ('serviceWorker' in navigator && import.meta.env.PROD) navigator.serviceWorker.register('/sw.js');

createRoot(document.getElementById('root')!).render(
  <StrictMode><BrowserRouter><App /></BrowserRouter></StrictMode>,
);
