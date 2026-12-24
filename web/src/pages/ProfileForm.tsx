import { useState } from 'react';
import { api } from '../api';
import type { Profile } from '../types';
import { Field, Form, Options, num, text } from '../ui';
import { LANGUAGES, language, setLanguage } from '../i18n';

/** Used both for onboarding and later edits. Location is only read when the person asks. */
export function ProfileForm({ profile, onSaved, submit }: { profile: Profile; onSaved: () => void; submit: string }) {
  const [pos, setPos] = useState({ lat: profile.latitude, lon: profile.longitude });
  const [geoError, setGeoError] = useState('');
  function locate() {
    setGeoError('');
    navigator.geolocation.getCurrentPosition(
      (p) => setPos({ lat: Math.round(p.coords.latitude * 100) / 100, lon: Math.round(p.coords.longitude * 100) / 100 }),
      () => setGeoError('Location was not shared. You can type your city instead.'),
    );
  }
  const zone = profile.onboarded ? profile.timeZone : Intl.DateTimeFormat().resolvedOptions().timeZone;
  return (
    <Form submit={submit} reset={false} onSubmit={async (v) => {
      await api('/me', 'PUT', {
        personas: v.personas, language: v.language, timeZone: v.timeZone, units: v.units, currency: v.currency.toUpperCase(),
        locationName: text(v.locationName), latitude: pos.lat, longitude: pos.lon,
        experience: v.experience, spaceType: v.spaceType, spaceAreaSqm: num(v.spaceAreaSqm), sunlight: v.sunlight,
        soilType: text(v.soilType), waterAvailability: v.waterAvailability, budget: num(v.budget),
        minutesPerWeek: num(v.minutesPerWeek), interests: v.interests, goals: v.goals,
        hasChildren: v.hasChildren === 'on', hasPets: v.hasPets === 'on',
      });
      if (v.language !== language()) { setLanguage(v.language); location.reload(); }
      onSaved();
    }}>
      <div className="grid2">
        <Field label="I am a"><input name="personas" defaultValue={profile.personas} placeholder="Home gardener, student" /></Field>
        <Field label="Gardening experience"><select name="experience" defaultValue={profile.experience ?? 'BEGINNER'}><Options values={['NONE', 'BEGINNER', 'INTERMEDIATE', 'EXPERT']} /></select></Field>
        <Field label="Space"><select name="spaceType" defaultValue={profile.spaceType ?? 'BALCONY'}><Options values={['INDOOR', 'BALCONY', 'TERRACE', 'OUTDOOR']} /></select></Field>
        <Field label="Area (square metres)"><input name="spaceAreaSqm" type="number" min="0" step="0.5" defaultValue={profile.spaceAreaSqm ?? ''} /></Field>
        <Field label="Sunlight"><select name="sunlight" defaultValue={profile.sunlight ?? 'PARTIAL'}><Options values={['LOW', 'PARTIAL', 'FULL']} /></select></Field>
        <Field label="Water availability"><select name="waterAvailability" defaultValue={profile.waterAvailability ?? 'MODERATE'}><Options values={['SCARCE', 'MODERATE', 'ABUNDANT']} /></select></Field>
        <Field label="Soil type, if known"><input name="soilType" defaultValue={profile.soilType ?? ''} /></Field>
        <Field label="Budget"><input name="budget" type="number" min="0" defaultValue={profile.budget ?? ''} /></Field>
        <Field label="Currency"><input name="currency" defaultValue={profile.currency} minLength={3} maxLength={3} required /></Field>
        <Field label="Minutes per week"><input name="minutesPerWeek" type="number" min="0" defaultValue={profile.minutesPerWeek ?? ''} /></Field>
        <Field label="City or area"><input name="locationName" defaultValue={profile.locationName ?? ''} /></Field>
        <Field label="Time zone"><input name="timeZone" defaultValue={zone} required /></Field>
        <Field label="Units"><select name="units" defaultValue={profile.units}><Options values={['METRIC', 'IMPERIAL']} /></select></Field>
        <Field label="Language"><select name="language" defaultValue={profile.language}>{LANGUAGES.map(([code, name]) => <option key={code} value={code}>{name}</option>)}</select></Field>
      </div>
      <Field label="Interests"><input name="interests" defaultValue={profile.interests} placeholder="Herbs, butterflies" /></Field>
      <Field label="Environmental goals"><input name="goals" defaultValue={profile.goals} placeholder="Grow food, support pollinators" /></Field>
      <label className="check"><input type="checkbox" name="hasChildren" defaultChecked={profile.hasChildren} /> Children at home</label>
      <label className="check"><input type="checkbox" name="hasPets" defaultChecked={profile.hasPets} /> Pets at home</label>
      <div>
        <button type="button" className="ghost" onClick={locate}>Use my location for weather</button>
        <small className="muted"> {pos.lat != null ? `Saved to about 1 km: ${pos.lat}, ${pos.lon}` : 'Optional'}</small>
        {geoError && <p className="error">{geoError}</p>}
      </div>
    </Form>
  );
}
