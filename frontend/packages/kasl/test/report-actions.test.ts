import { describe, expect, it } from 'vitest';
import { comparesWithMeasure, handledMessage } from '../src/moderation/admin/api.ts';

const NOW = Date.parse('2026-04-10T00:00:00Z');

describe('comparesWithMeasure', () => {
  it('임시조치를 새로 걸 수 있거나 하루 이상 늘릴 수 있으면 기준을 붙인다', () => {
    expect(comparesWithMeasure({ illegalFilming: false, measureLimit: null }, NOW)).toBe(true);
    expect(
      comparesWithMeasure({ illegalFilming: false, measureLimit: '2026-04-11T00:00:00Z' }, NOW),
    ).toBe(true);
  });

  it('임시조치를 하루도 늘릴 수 없으면 기준을 붙이지 않는다', () => {
    expect(
      comparesWithMeasure({ illegalFilming: false, measureLimit: '2026-04-10T23:59:59Z' }, NOW),
    ).toBe(false);
  });

  it('불법촬영물등 신고에는 기준을 붙이지 않는다', () => {
    expect(comparesWithMeasure({ illegalFilming: true, measureLimit: null }, NOW)).toBe(false);
  });
});

describe('handledMessage', () => {
  it('해제한 글이 실제로 공개될 때만 다시 보인다고 알린다', () => {
    const deletion = { requestedAt: '2026-04-10T00:00:00Z', cause: 'AUTHOR' } as const;
    expect(
      handledMessage('RESTORE', '', { deletion: null, blockedByOther: false, targetVisible: true }),
    ).toBe('kasl.reports.handle.done.RESTORE');
    expect(
      handledMessage('RESTORE', '', { deletion: null, blockedByOther: true, targetVisible: false }),
    ).toBe('kasl.reports.handle.done.RESTORE.blockedByOther');
    expect(
      handledMessage('RESTORE', '', {
        deletion: null,
        blockedByOther: false,
        targetVisible: false,
      }),
    ).toBe('kasl.reports.handle.done.RESTORE.stillHidden');
    expect(
      handledMessage('RESTORE', '', { deletion, blockedByOther: true, targetVisible: false }),
    ).toBe('kasl.reports.handle.done.RESTORE.deleted');
  });
});
