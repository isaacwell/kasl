/*
 * 예약 시각의 입력은 브라우저의 시간대와 관계없이 한국 시간(KST)으로 읽는다 (시각은 한국 시간으로 보인다).
 * 한국은 서머타임이 없어 UTC+9 고정이다. `Date`의 지역 시간 함수와 `process.env.TZ`에 기대지 않고 UTC 계산만 쓴다.
 */

const KST_OFFSET_MS = 9 * 60 * 60 * 1000;
const DATE = /^(\d{4})-(\d{2})-(\d{2})$/;
const TIME = /^(\d{2}):(\d{2})(?::\d{2}(?:\.\d+)?)?$/;

/** KST의 날짜(`2026-11-27`)와 시각(`09:30`). `<input type="date">`·`<input type="time">`의 값 모양이다 */
export interface KstDateTime {
  date: string;
  time: string;
}

/**
 * KST의 날짜와 시각을 epoch ms로 바꾼다. 형식이 틀렸거나 없는 날짜(2월 30일 등)면 null.
 */
export function kstToEpochMs(date: string, time: string): number | null {
  const d = DATE.exec(date.trim());
  const t = TIME.exec(time.trim());
  if (d === null || t === null) return null;
  const [year, month, day] = [Number(d[1]), Number(d[2]), Number(d[3])];
  const [hour, minute] = [Number(t[1]), Number(t[2])];
  if (hour > 23 || minute > 59) return null;
  const asUtc = Date.UTC(year, month - 1, day, hour, minute);
  // 없는 날짜는 Date가 다음 달로 넘긴다. 되읽어 같은 날인지 본다
  const check = new Date(asUtc);
  if (
    check.getUTCFullYear() !== year ||
    check.getUTCMonth() !== month - 1 ||
    check.getUTCDate() !== day
  ) {
    return null;
  }
  return asUtc - KST_OFFSET_MS;
}

/**
 * KST의 날짜와 시각을 서버에 보낼 ISO 8601 시각(UTC, `2026-11-27T00:30:00.000Z`)으로 바꾼다.
 * 형식이 틀렸거나 없는 날짜면 null.
 */
export function kstToInstant(date: string, time: string): string | null {
  const ms = kstToEpochMs(date, time);
  return ms === null ? null : new Date(ms).toISOString();
}

const two = (value: number) => String(value).padStart(2, '0');

/** 시각을 KST의 날짜와 시각(분까지)으로 바꾼다. 입력 칸의 처음 값을 만들 때 쓴다 */
export function instantToKst(instant: string | number | Date): KstDateTime {
  const shifted = new Date(new Date(instant).getTime() + KST_OFFSET_MS);
  return {
    date: `${String(shifted.getUTCFullYear()).padStart(4, '0')}-${two(shifted.getUTCMonth() + 1)}-${two(shifted.getUTCDate())}`,
    time: `${two(shifted.getUTCHours())}:${two(shifted.getUTCMinutes())}`,
  };
}

/** 날짜와 시각을 값 하나(`2026-12-01T09:30`)로 잇는다. 한 칸이 비었으면 빈 채로 둔다(`T09:30`). 둘 다 비면 빈 글 */
export function joinKstLocal(date: string, time: string): string {
  return date === '' && time === '' ? '' : `${date}T${time}`;
}

/** `joinKstLocal`이 이은 값을 날짜와 시각으로 나눈다 */
export function splitKstLocal(local: string): KstDateTime {
  const [date = '', time = ''] = local.split('T');
  return { date, time };
}

/** 이은 값(한국 시간)을 서버가 받는 순간으로 바꾼다. 한 칸이라도 비었거나 틀렸으면 null */
export function kstLocalInstant(local: string): string | null {
  const { date, time } = splitKstLocal(local);
  return kstToInstant(date, time);
}

/** 순간을 이은 값(한국 시간)으로 바꾼다 */
export function kstLocal(instant: string): string {
  const { date, time } = instantToKst(instant);
  return joinKstLocal(date, time);
}
