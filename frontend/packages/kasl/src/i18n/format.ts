/** 시각은 언어와 관계없이 한국 시간으로 보여 준다. 시간대 표기는 한국어가 아닌 화면에만. */
export const DISPLAY_TIME_ZONE = 'Asia/Seoul';
const TIME_ZONE_LABEL = 'KST';

/**
 * 한국 날짜(`YYYY-MM-DD`)의 오늘. 기본값을 입력란에 미리 채울 때 쓴다("비워 두면 오늘"이 아니라 오늘을 채워 둔다).
 * 날짜 칸(`type="date"`)의 값 형식과 같다.
 */
export function koreanToday(now: DateInput = Date.now()): string {
  return isoDate(now);
}

/** 한국 날짜의 이번 달(`YYYY-MM`). 달 칸(`type="month"`)의 값 형식과 같다 */
export function koreanMonth(now: DateInput = Date.now()): string {
  return koreanToday(now).slice(0, 7);
}

/** 한국 날짜의 이번 달 1일(`YYYY-MM-01`) */
export function koreanMonthStart(now: DateInput = Date.now()): string {
  return `${koreanMonth(now)}-01`;
}

/** 날짜(`YYYY-MM-DD`)의 해를 옮긴다. 없는 날(2월 29일)은 그달의 끝날로 맞춘다(서버의 `LocalDate.plusYears`와 같다) */
function shiftYears(date: string, years: number): string {
  const year = Number(date.slice(0, 4)) + years;
  const monthDay = date.slice(5);
  const leap = (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
  const day = monthDay === '02-29' && !leap ? '02-28' : monthDay;
  return `${String(year).padStart(4, '0')}-${day}`;
}

/**
 * 개인정보·기록 내려받기를 한 번에 받을 수 있는 기간(1년, 서버의 `ExportPeriod`) 안인지.
 * 첫날의 1년 뒤 같은 날의 전날까지다(예: 2026-01-01 ~ 2026-12-31).
 */
export function withinExportPeriod(from: string, to: string): boolean {
  return to < shiftYears(from, 1);
}

/** 끝날(`YYYY-MM-DD`)로 끝나는 가장 긴 내려받기 기간(1년)의 첫날 */
export function exportPeriodStart(to: string): string {
  const start = new Date(`${shiftYears(to, -1)}T00:00:00Z`);
  start.setUTCDate(start.getUTCDate() + 1);
  return start.toISOString().slice(0, 10);
}

export type DateInput = Date | string | number;

const dateFormats = new Map<string, Intl.DateTimeFormat>();
const numberFormats = new Map<string, Intl.NumberFormat>();

function dateFormat(locale: string, withTime: boolean): Intl.DateTimeFormat {
  const cacheKey = `${locale}|${withTime ? 'datetime' : 'date'}`;
  let formatter = dateFormats.get(cacheKey);
  if (formatter === undefined) {
    formatter = new Intl.DateTimeFormat(locale, {
      timeZone: DISPLAY_TIME_ZONE,
      dateStyle: 'medium',
      ...(withTime ? { timeStyle: 'short' } : {}),
    });
    dateFormats.set(cacheKey, formatter);
  }
  return formatter;
}

/** 날짜를 그 언어의 표기로 보여 준다. 날짜가 바뀌는 기준은 한국 시간이다. */
export function formatDate(value: DateInput, locale: string): string {
  return dateFormat(locale, false).format(new Date(value));
}

/** 한국어 화면인지. 한국어 화면에서는 시간대를 밝히지 않는다 */
function isKoreanLocale(locale: string): boolean {
  return locale.split('-')[0]?.toLowerCase() === 'ko';
}

/**
 * 날짜와 시각을 그 언어의 표기로 보여 준다. 한국어가 아닌 화면에서는 "KST"를 붙여 한국 시간임을 알린다.
 * 한국어 화면에서는 한국 시간이 당연해 붙이지 않는다.
 */
export function formatDateTime(value: DateInput, locale: string): string {
  const text = dateFormat(locale, true).format(new Date(value));
  return isKoreanLocale(locale) ? text : `${text} ${TIME_ZONE_LABEL}`;
}

/**
 * 날짜와 시각을 "KST" 없이 보여 준다. 열 머리 등에서 한국 시간임을 이미 알린 표의 칸에 쓴다.
 * 한국어 화면의 열 머리는 시간대를 밝히지 않고, 다른 언어의 열 머리는 "(KST)"를 밝힌다.
 */
export function formatLocalDateTime(value: DateInput, locale: string): string {
  return dateFormat(locale, true).format(new Date(value));
}

/**
 * 두 시각 사이를 "KST" 없이 보여 준다. 같은 날이면 날짜를 한 번만 쓴다("2026. 12. 7. 오전 10:21~10:22").
 */
export function formatLocalDateTimeRange(from: DateInput, to: DateInput, locale: string): string {
  return dateFormat(locale, true).formatRange(new Date(from), new Date(to));
}

/**
 * 시작과 끝 시각(행사 일시 등)을 그 언어의 표기로 보여 준다. 같은 날이면 날짜를 한 번만 쓴다. 한국어가 아닌 화면에서는 끝에 "KST"를 붙인다.
 */
export function formatDateTimeRange(from: DateInput, to: DateInput, locale: string): string {
  const text = formatLocalDateTimeRange(from, to, locale);
  return isKoreanLocale(locale) ? text : `${text} ${TIME_ZONE_LABEL}`;
}

/**
 * `formatLocalDateTimeRange`를 시작 덩이와 나머지(구분 기호와 끝 시각) 덩이로 나눈다. 이어 붙이면 같은 글이다.
 * 좁은 표 칸에서 덩이 안은 줄을 바꾸지 않고 덩이 사이에서만 바꾸게 그릴 때 쓴다("2026. 12. 7. 오후 11:42" / "~11:45").
 * 두 시각이 같은 분이면 나머지 덩이는 빈 글이다.
 */
export function formatLocalDateTimeRangeParts(
  from: DateInput,
  to: DateInput,
  locale: string,
): readonly [string, string] {
  const parts = dateFormat(locale, true).formatRangeToParts(new Date(from), new Date(to));
  const lastStart = parts.findLastIndex((part) => part.source === 'startRange');
  const text = (slice: typeof parts) => slice.map((part) => part.value).join('');
  if (lastStart < 0) return [text(parts), ''];
  return [text(parts.slice(0, lastStart + 1)), text(parts.slice(lastStart + 1))];
}

const timeFormats = new Map<string, Intl.DateTimeFormat>();

/**
 * 시각만(초까지) 그 언어의 표기로 보여 준다. 같은 화면에서 방금 한 동작의 결과("오후 3:04:12에 저장했습니다")에 쓴다:
 * 두 번 저장해도 글이 달라 바뀐 것을 알 수 있다. 한국어가 아닌 화면에서는 "KST"를 붙인다.
 */
export function formatTime(value: DateInput, locale: string): string {
  let formatter = timeFormats.get(locale);
  if (formatter === undefined) {
    formatter = new Intl.DateTimeFormat(locale, {
      timeZone: DISPLAY_TIME_ZONE,
      timeStyle: 'medium',
    });
    timeFormats.set(locale, formatter);
  }
  const text = formatter.format(new Date(value));
  return isKoreanLocale(locale) ? text : `${text} ${TIME_ZONE_LABEL}`;
}

/** `<time dateTime>`에 넣을 한국 시간 기준 날짜(`2026-11-27`). */
export function isoDate(value: DateInput): string {
  // sv-SE 표기가 ISO 8601 날짜와 같다
  return new Intl.DateTimeFormat('sv-SE', { timeZone: DISPLAY_TIME_ZONE }).format(new Date(value));
}

/** 연·월(`2026-12`)을 글로: "2026년 12월". 형식이 다르면 받은 글자 그대로다 */
export function formatMonth(value: string, locale: string): string {
  if (!/^\d{4}-\d{2}$/.test(value)) return value;
  return new Intl.DateTimeFormat(locale, {
    year: 'numeric',
    month: 'long',
    timeZone: 'UTC',
  }).format(new Date(`${value}-01T00:00:00Z`));
}

/** 숫자를 그 언어의 자릿수 구분으로 보여 준다. */
export function formatNumber(value: number, locale: string): string {
  let formatter = numberFormats.get(locale);
  if (formatter === undefined) {
    formatter = new Intl.NumberFormat(locale);
    numberFormats.set(locale, formatter);
  }
  return formatter.format(value);
}

const BYTES_PER_UNIT = 1024;

/**
 * 파일 크기를 "70 B", "340 KB", "2.4 MB"처럼 적는다. 화면마다 다르게 적지 않게 어디서나 이것을 쓴다.
 * 1,024바이트보다 작으면 바이트 그대로, 그보다 크면 10보다 작은 값만 소수 첫째 자리까지 적는다.
 */
export function formatBytes(bytes: number, locale: string): string {
  if (bytes < BYTES_PER_UNIT) return `${formatNumber(bytes, locale)} B`;
  const round = (value: number) => (value >= 10 ? Math.round(value) : Math.round(value * 10) / 10);
  const kilobytes = round(bytes / BYTES_PER_UNIT);
  if (kilobytes < BYTES_PER_UNIT) return `${formatNumber(kilobytes, locale)} KB`;
  return `${formatNumber(round(bytes / BYTES_PER_UNIT / BYTES_PER_UNIT), locale)} MB`;
}
