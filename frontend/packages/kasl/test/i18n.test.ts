import { describe, expect, it } from 'vitest';
import {
  type Dictionary,
  type Messages,
  createI18n,
  defineMessages,
  localize,
  mergeMessages,
} from '../src/i18n/dictionary.ts';
import {
  formatDate,
  formatDateTime,
  formatDateTimeRange,
  formatMonth,
  formatLocalDateTimeRange,
  formatLocalDateTimeRangeParts,
  formatBytes,
  formatNumber,
  isoDate,
} from '../src/i18n/format.ts';
import { en as kaslEn } from '../src/i18n/messages/en.ts';
import { kaslI18n } from '../src/i18n/messages/index.ts';
import { ko as kaslKo } from '../src/i18n/messages/ko.ts';

const ko = defineMessages({
  'notice.title': '공지사항',
  'notice.greeting': '{name}님, 안녕하세요',
  'notice.count': '공지 {count}건',
});

const en: Dictionary<typeof ko> = {
  'notice.title': 'Notices',
  'notice.greeting': 'Hello, {name}',
  'notice.count': { one: '{count} notice', other: '{count} notices' },
};

const i18n = createI18n('ko', ko, { en });

describe('t', () => {
  it('언어에 맞는 문구를 읽는다', () => {
    expect(i18n.t('ko', 'notice.title')).toBe('공지사항');
    expect(i18n.t('en', 'notice.title')).toBe('Notices');
  });

  it('자리 표시에 값을 넣는다', () => {
    expect(i18n.t('ko', 'notice.greeting', { name: '홍길동' })).toBe('홍길동님, 안녕하세요');
  });

  it('복수형은 그 언어의 규칙으로 고른다', () => {
    expect(i18n.t('en', 'notice.count', { count: 1 })).toBe('1 notice');
    expect(i18n.t('en', 'notice.count', { count: 12 })).toBe('12 notices');
    expect(i18n.t('ko', 'notice.count', { count: 12 })).toBe('공지 12건');
  });

  it('사전이 없는 언어는 기준 언어로 보여 준다', () => {
    expect(i18n.t('ja', 'notice.title')).toBe('공지사항');
  });

  it('지역이 붙은 언어는 언어 부분의 사전을 쓴다', () => {
    expect(i18n.t('en-US', 'notice.title')).toBe('Notices');
  });

  it('text는 언어가 나중에 정해지는 문구를 만든다', () => {
    const title = i18n.text('notice.title');

    expect(localize(title, 'en')).toBe('Notices');
    expect(localize(title, 'ko')).toBe('공지사항');
  });

  it('없는 키, 빠진 값, 남는 값은 타입 오류다', () => {
    // @ts-expect-error 사전에 없는 키를 읽음
    i18n.t('ko', 'notice.missing');
    // @ts-expect-error 자리 표시의 값을 주지 않음
    i18n.t('ko', 'notice.greeting');
    // @ts-expect-error 자리 표시 이름이 다름
    i18n.t('ko', 'notice.greeting', { nmae: 'a' });
    // @ts-expect-error 자리 표시가 없는 문구에 값을 줌
    i18n.t('ko', 'notice.title', { name: 'a' });
    expect(true).toBe(true);
  });

  it('자리 표시가 있는 문구가 하나도 없는 사전에서도, 없는 키에 값을 주면 인자의 개수가 아니라 키가 타입 오류다', () => {
    const plain = createI18n('ko', defineMessages({ 'site.a': '하나', 'site.b': '둘' }));
    const text = plain.t(
      'ko',
      // @ts-expect-error 사전에 없는 키. 오류가 값의 줄이 아니라 이 줄에 나야 한다
      'site.missing',
      { count: 1 },
    );
    expect(text).toBe('site.missing');

    // 있는 키면 값을 줄 수 없는 것은 그대로다
    // @ts-expect-error 자리 표시가 없는 문구에 값을 줌
    plain.t('ko', 'site.a', { count: 1 });
    const either = 'site.b' as 'site.a' | 'site.b';
    expect(plain.t('ko', either)).toBe('둘');
    // @ts-expect-error 자리 표시가 없는 문구들에 값을 줌
    plain.t('ko', either, { count: 1 });
  });
});

describe('formatMonth', () => {
  it('해와 달을 화면의 언어로 적는다', () => {
    expect(formatMonth('2026-12', 'ko')).toBe('2026년 12월');
    expect(formatMonth('2026-12', 'en')).toBe('December 2026');
  });
});

describe('Dictionary', () => {
  it('키가 빠진 사전은 타입 오류다', () => {
    // @ts-expect-error notice.count가 빠짐
    const missing: Dictionary<typeof ko> = {
      'notice.title': 'Notices',
      'notice.greeting': 'Hello, {name}',
    };
    expect(Object.keys(missing)).toHaveLength(2);
  });

  it('기준 사전에 없는 키가 있으면 타입 오류다', () => {
    const extra: Dictionary<typeof ko> = {
      'notice.title': 'Notices',
      'notice.greeting': 'Hello, {name}',
      'notice.count': '{count}',
      // @ts-expect-error 기준 사전에 없는 키
      'notice.extra': 'Extra',
    };
    expect(Object.keys(extra)).toHaveLength(4);
  });

  it('코어의 영어 사전은 한국어 사전과 키가 같다', () => {
    expect(Object.keys(kaslEn).sort()).toEqual(Object.keys(kaslKo).sort());
  });

  it('코어 문구는 한국어와 영어를 제공하고 그 밖의 언어는 한국어로 보인다', () => {
    expect(kaslI18n.t('ko', 'kasl.route.loading')).toBe('불러오는 중');
    expect(kaslI18n.t('en', 'kasl.route.loading')).toBe('Loading');
    expect(kaslI18n.t('vi', 'kasl.route.loading')).toBe('불러오는 중');
  });
});

describe('mergeMessages', () => {
  const koCommon = defineMessages({ 'site.name': '데모문화재단', 'site.nav.about': '소개' });
  const enCommon: Dictionary<typeof koCommon> = {
    'site.name': 'Sample',
    'site.nav.about': 'About',
  };
  const koNotice = defineMessages({
    'site.notice.title': '공지',
    'site.notice.total': '{count}건',
  });
  const enNotice: Dictionary<typeof koNotice> = {
    'site.notice.title': 'Notices',
    'site.notice.total': { one: '{count} notice', other: '{count} notices' },
  };

  it('사전들의 키를 모두 모으고 문구의 자리 표시 검사를 남긴다', () => {
    const merged = createI18n('ko', mergeMessages(koCommon, koNotice), {
      en: mergeMessages(enCommon, enNotice),
    });

    expect(merged.t('ko', 'site.name')).toBe('데모문화재단');
    expect(merged.t('en', 'site.notice.total', { count: 2 })).toBe('2 notices');
    // @ts-expect-error 자리 표시의 값을 주지 않음
    merged.t('ko', 'site.notice.total');
  });

  it('다른 언어의 합친 사전에서 기능 하나가 빠지면 타입 오류다', () => {
    const missing = createI18n('ko', mergeMessages(koCommon, koNotice), {
      // @ts-expect-error enNotice를 합치지 않음
      en: mergeMessages(enCommon),
    });
    expect(missing.t('en', 'site.notice.title')).toBe('공지');
  });

  it('같은 키가 두 사전에 있으면 타입 오류이고 실행할 때도 실패한다', () => {
    const koOther = defineMessages({ 'site.notice.title': '다른 공지' });

    // @ts-expect-error site.notice.title이 앞 사전에도 있음
    expect(() => mergeMessages(koCommon, koNotice, koOther)).toThrow(
      '문구 키 "site.notice.title"가 두 사전에 있습니다',
    );
  });

  it('키를 모르는 사전도 실행할 때 같은 키를 막는다', () => {
    const loose: Messages = { 'site.name': '덮어쓰기' };

    expect(() => mergeMessages(koCommon, loose)).toThrow(
      '문구 키 "site.name"가 두 사전에 있습니다',
    );
  });
});

describe('날짜와 숫자', () => {
  // UTC 15:30은 한국 시간으로 다음 날 00:30이다
  const instant = '2026-11-27T15:30:00Z';

  it('날짜는 한국 시간 기준으로 보여 준다', () => {
    expect(formatDate(instant, 'ko')).toBe('2026. 11. 28.');
    expect(formatDate(instant, 'en')).toBe('Nov 28, 2026');
  });

  it('시각은 한국어가 아닌 화면에만 KST를 붙인다', () => {
    // 오전·오후 표기(오전, AM)는 실행 환경의 언어 데이터에 따라 다르다
    expect(formatDateTime(instant, 'ko')).toMatch(/^2026\. 11\. 28\. \S+ 12:30$/);
    expect(formatDateTime(instant, 'ko-KR')).toMatch(/^2026\. 11\. 28\. \S+ 12:30$/);
    expect(formatDateTime(instant, 'en')).toMatch(/^Nov 28, 2026, 12:30\sAM KST$/);
  });

  it('기간은 시작 덩이와 "~끝" 덩이로 나눌 수 있고 이어 붙이면 같은 글이다', () => {
    const end = '2026-11-27T15:33:00Z';
    const nextDay = '2026-11-28T15:02:00Z';
    for (const locale of ['ko', 'en']) {
      for (const to of [end, nextDay]) {
        const [start, rest] = formatLocalDateTimeRangeParts(instant, to, locale);
        expect(start + rest).toBe(formatLocalDateTimeRange(instant, to, locale));
        expect(start).toMatch(/12:30(\sAM)?$/);
      }
    }
    expect(formatLocalDateTimeRangeParts(instant, end, 'ko')[1]).toBe('~12:33');
    expect(formatLocalDateTimeRangeParts(instant, nextDay, 'ko')[1]).toMatch(
      /^ ~ 2026\. 11\. 29\. \S+ 12:02$/,
    );
    // 같은 분이면 나눌 곳이 없다
    expect(formatLocalDateTimeRangeParts(instant, instant, 'ko')[1]).toBe('');
  });

  it('시작과 끝 시각은 같은 날이면 날짜를 한 번만 쓰고, 한국어가 아닌 화면에만 KST를 붙인다', () => {
    const end = '2026-11-27T17:30:00Z';
    expect(formatDateTimeRange(instant, end, 'ko')).toMatch(/^2026\. 11\. 28\. \S+ 12:30~2:30$/);
    expect(formatDateTimeRange(instant, end, 'en')).toMatch(
      /^Nov 28, 2026, 12:30\s–\s2:30\sAM KST$/,
    );
  });

  it('isoDate는 한국 시간 기준 날짜다', () => {
    expect(isoDate(instant)).toBe('2026-11-28');
  });

  it('숫자는 언어의 자릿수 구분을 따른다', () => {
    expect(formatNumber(1234567, 'ko')).toBe('1,234,567');
    expect(formatNumber(1234567, 'de')).toBe('1.234.567');
  });

  it('파일 크기는 1,024바이트보다 작으면 B로, 10보다 작은 KB·MB는 소수 첫째 자리까지 적는다', () => {
    expect(formatBytes(0, 'ko')).toBe('0 B');
    expect(formatBytes(70, 'ko')).toBe('70 B');
    expect(formatBytes(1023, 'ko')).toBe('1,023 B');
    expect(formatBytes(1024, 'ko')).toBe('1 KB');
    expect(formatBytes(2400, 'ko')).toBe('2.3 KB');
    expect(formatBytes(48_000, 'ko')).toBe('47 KB');
    // 반올림해 1,024KB가 되는 크기는 1MB로 적는다
    expect(formatBytes(1024 * 1024 - 1, 'ko')).toBe('1 MB');
    expect(formatBytes(2_400_000, 'de')).toBe('2,3 MB');
    expect(formatBytes(20 * 1024 * 1024, 'ko')).toBe('20 MB');
  });
});
