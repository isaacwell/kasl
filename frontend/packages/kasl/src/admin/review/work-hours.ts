import type { WorkDayView, WorkHoursPage, WorkHoursVersion } from '../../api/types.ts';
import { koreanToday } from '../../i18n/format.ts';

/** 요일(서버의 `DayOfWeek`), 월요일부터 */
export const WEEK_DAYS = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
] as const satisfies readonly WorkDayView['day'][];

export type WeekDay = (typeof WEEK_DAYS)[number];

/** 근무 시간의 시각 칸: `HH:mm`, 끝은 자정까지면 `24:00` */
const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;

/** 시각 글자를 0시부터의 분으로 읽는다. 끝 시각이면 `24:00`도 받는다. 틀리면 null */
export function minuteOf(value: string, end = false): number | null {
  const trimmed = value.trim();
  if (end && trimmed === '24:00') return 24 * 60;
  if (!TIME.test(trimmed)) return null;
  const [hour, minute] = trimmed.split(':').map(Number);
  return (hour ?? 0) * 60 + (minute ?? 0);
}

/** 요약의 한 묶음: 이어진 요일과 그 근무 시간(쉬는 요일이면 null) */
export interface DayGroup {
  days: WeekDay[];
  time: { start: string; end: string } | null;
}

/**
 * 요일별 근무 시간을 이어진 요일끼리 묶는다(월~금 09:00~18:00, 토·일 쉼).
 * 근무 시간이 같은 이어진 요일, 또는 이어진 쉬는 요일이 한 묶음이다.
 */
export function groupWorkDays(days: readonly WorkDayView[]): DayGroup[] {
  const groups: DayGroup[] = [];
  for (const day of WEEK_DAYS) {
    const found = days.find((each) => each.day === day);
    const time = found === undefined ? null : { start: found.start, end: found.end };
    const last = groups.at(-1);
    const same =
      last !== undefined &&
      (last.time === null
        ? time === null
        : time !== null && last.time.start === time.start && last.time.end === time.end);
    if (same) {
      last.days.push(day);
    } else {
      groups.push({ days: [day], time });
    }
  }
  return groups;
}

/**
 * 요일 묶음을 글로 쓴다. 셋 이상 이어지면 `월~금`, 둘이면 `토·일`, 하나면 `수`.
 * `dayName`은 요일의 짧은 이름, `join`은 묶음의 글(근무 시간 또는 쉼)을 만든다.
 */
export function describeWorkDays(
  days: readonly WorkDayView[],
  dayName: (day: WeekDay) => string,
  join: (days: string, time: { start: string; end: string } | null) => string,
  separator: string,
): string {
  return groupWorkDays(days)
    .map((group) => {
      const first = group.days[0];
      const last = group.days.at(-1);
      if (first === undefined || last === undefined) return '';
      const names =
        group.days.length >= 3
          ? `${dayName(first)}~${dayName(last)}`
          : group.days.map(dayName).join('·');
      return join(names, group.time);
    })
    .join(separator);
}

/**
 * 고른 적용 시작일의 앞뒤 기준. 기준 하나는 일주일 전체를 정하고 다음 기준이 시작되면 끝난다.
 * 오늘을 고르면 저장한 때부터 적용하므로 직전 기준은 지금 기준이다.
 * 앞날을 고르면 그날 0시(한국 시간)부터이므로 그 전에 시작한 마지막 기준이 직전 기준이다.
 */
export function neighborsOf(
  data: Pick<WorkHoursPage, 'today' | 'current' | 'versions'>,
  effectiveOn: string,
): {
  previous: WorkHoursVersion | undefined;
  next: WorkHoursVersion | undefined;
  duplicate: boolean;
} {
  // 적용 시작이 이른 것부터
  const ordered = [...data.versions].sort(
    (a, b) => Date.parse(a.effectiveFrom) - Date.parse(b.effectiveFrom),
  );
  if (effectiveOn === data.today) {
    return {
      previous: ordered.find((each) => each.id === data.current.id) ?? data.current,
      next: ordered.find((each) => each.removable),
      duplicate: false,
    };
  }
  const dayOf = (row: WorkHoursVersion) => koreanToday(row.effectiveFrom);
  return {
    previous: ordered.filter((each) => dayOf(each) < effectiveOn).at(-1),
    next: ordered.find((each) => dayOf(each) > effectiveOn),
    // 앞날 기준은 그날 0시부터라 같은 날의 기준이 있으면 서버가 받지 않는다(work-hours-duplicate)
    duplicate: ordered.some((each) => each.source === 'ADMIN' && dayOf(each) === effectiveOn),
  };
}
