import { expect, test } from 'vitest';
import { areaStored, setUnits, temp, volumeStored, weightStored } from './units';

test('metric values pass through and imperial input converts back', () => {
  setUnits('METRIC');
  expect(areaStored(10)).toBe(10);
  expect(temp(30)).toBe('30°C');
  setUnits('IMPERIAL');
  expect(temp(30)).toBe('86°F');
  expect(areaStored(107.64)).toBeCloseTo(10, 1);
  expect(volumeStored(1)).toBeCloseTo(3.79, 2);
  expect(weightStored(1)).toBeCloseTo(28.35, 2);
  setUnits('METRIC');
});
