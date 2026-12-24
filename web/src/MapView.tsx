import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { useEffect, useRef } from 'react';
import { t } from './i18n';

const TILES = import.meta.env.VITE_MAP_TILE_URL as string | undefined;
export interface Pin { id: string; lat: number; lon: number; title: string }

export function MapView({ pins }: { pins: Pin[] }) {
  const el = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!TILES || !el.current || !pins.length) return;
    const map = L.map(el.current);
    L.tileLayer(TILES, { maxZoom: 18, attribution: '© OpenStreetMap contributors' }).addTo(map);
    pins.forEach((p) => {
      const label = document.createElement('span');
      label.textContent = p.title; // user-provided text is never parsed as HTML
      L.circleMarker([p.lat, p.lon], { radius: 9, color: '#1f4d36', fillOpacity: 0.7 }).bindPopup(label).addTo(map);
    });
    map.fitBounds(L.latLngBounds(pins.map((p) => [p.lat, p.lon])), { padding: [30, 30], maxZoom: 13 });
    return () => { map.remove(); };
  }, [pins]);
  if (!TILES) return <p className="muted">{t('The map is not configured on this server.')}</p>;
  return pins.length ? <div ref={el} className="map" role="region" aria-label={t('Map')} /> : null;
}
