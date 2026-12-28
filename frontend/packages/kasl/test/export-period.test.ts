import { describe, expect, it } from 'vitest';
import { exportPeriodStart, withinExportPeriod } from '../src/i18n/format.ts';

describe('내려받기 기간은 한 번에 1년까지 (서버의 ExportPeriod와 같다)', () => {
  it('첫날의 1년 뒤 전날까지는 되고, 그 뒤는 안 된다', () => {
    expect(withinExportPeriod('2026-01-01', '2026-12-31')).toBe(true);
    expect(withinExportPeriod('2026-01-01', '2027-01-01')).toBe(false);
    expect(withinExportPeriod('2026-03-15', '2026-03-15')).toBe(true);
  });

  it('2월 29일에서 시작하면 다음 해 2월 28일 전날까지다', () => {
    expect(withinExportPeriod('2028-02-29', '2029-02-27')).toBe(true);
    expect(withinExportPeriod('2028-02-29', '2029-02-28')).toBe(false);
  });

  it('끝날로 끝나는 가장 긴 기간의 첫날', () => {
    expect(exportPeriodStart('2026-12-06')).toBe('2025-12-07');
    expect(exportPeriodStart('2026-12-31')).toBe('2026-01-01');
    expect(withinExportPeriod(exportPeriodStart('2028-02-29'), '2028-02-29')).toBe(true);
  });
});
