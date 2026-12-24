export interface Profile {
  email: string; displayName: string; personas: string; language: string; timeZone: string; units: string;
  currency: string; locationName: string | null; latitude: number | null; longitude: number | null;
  experience: string | null; spaceType: string | null; spaceAreaSqm: number | null; sunlight: string | null;
  soilType: string | null; waterAvailability: string | null; budget: number | null; minutesPerWeek: number | null;
  interests: string; goals: string; hasChildren: boolean; hasPets: boolean; onboarded: boolean;
}
export interface Garden {
  id: string; name: string; description: string | null; gardenType: string; locationName: string | null;
  latitude: number | null; longitude: number | null; areaSqm: number | null; sunlight: string;
  soilInfo: string | null; soilType?: string | null; waterSource: string | null; role: 'OWNER' | 'EDITOR' | 'VIEWER'; plantCount: number;
}
export interface Species {
  id: string; commonName: string; scientificName: string; family: string; regionalNames: string; category: string;
  nativeRange: string; sunlight: string; waterIntervalDays: number; difficulty: string; edible: boolean;
  pollinatorFriendly: boolean; toxicToPets: boolean | null; toxicToHumans: boolean | null;
  toxicityNote: string | null; sowMonths: string; description: string; reviewStatus: string;
  minPotLitres?: number | null; fertilizeIntervalDays?: number | null; pruneIntervalDays?: number | null;
}
export interface Plant {
  id: string; gardenId: string; gardenName: string; speciesId: string | null; commonName: string | null;
  scientificName: string | null; nickname: string; acquiredOn: string | null; plantedOn: string | null;
  purchaseCost: number | null; sourceNursery: string | null; locationNote: string | null;
  containerLitres: number | null; soilMix: string | null; notes: string | null; status: string;
  toxicToPets: boolean | null; toxicToHumans: boolean | null; toxicityNote: string | null;
}
export interface Passport {
  plant: Plant;
  schedules: { id: string; careType: string; nextDue: string; reason: string }[];
  events: { id: string; eventType: string; occurredAt: string; note: string | null }[];
  measurements: { id: string; measuredOn: string; heightCm: number | null; spreadCm: number | null }[];
}
export interface Due {
  scheduleId: string; plantId: string; plantName: string; gardenName: string; careType: string; dueOn: string;
  reason: string; advice: string | null;
}
export interface Weather {
  status: string;
  forecast: { temperatureC: number | null; humidity: number | null; days: { date: string; maxC: number | null; minC: number | null; rainMm: number | null }[] } | null;
  alerts: { type: string; date: string; message: string }[];
  attribution: string | null;
}
export interface Dashboard {
  displayName: string; onboarded: boolean;
  stats: { gardens: number; plants: number; careLast30Days: number; unreadNotifications: number };
  due: Due[]; weather: Weather;
}
