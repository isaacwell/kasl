/**
 * 한국어 조사 고르기. 사례 표 `fixtures/korean-josa.json`은 백엔드의 `KoreanJosaTest`(kasl-core)도 읽는다:
 * 규칙을 바꾸면 백엔드의 `KoreanJosa.java`도 함께 고친다.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { createI18n, defineMessages } from '../src/i18n/dictionary.ts';
import { kaslAdminI18n } from '../src/admin/messages/index.ts';
import { memberI18n } from '../src/member/messages/index.ts';

interface JosaCase {
  readonly template: string;
  readonly values: Readonly<Record<string, string>>;
  readonly expected: string;
  readonly note?: string;
}

const { cases } = JSON.parse(
  readFileSync(path.join(import.meta.dirname, 'fixtures/korean-josa.json'), 'utf8'),
) as { cases: readonly JosaCase[] };

/** 실행할 때 정한 문구 하나를 읽는다. 자리 표시의 이름은 타입으로 알 수 없어 아무 이름이나 받는 문구로 둔다. */
function formatOne(template: string, values: Readonly<Record<string, string>>): string {
  const i18n = createI18n('ko', { one: template as `{${string}}` });
  return i18n.t('ko', 'one', values);
}

describe('조사 고르기: 공유 사례 표', () => {
  it.each(cases.map((c) => [`${c.template} ← ${JSON.stringify(c.values)}`, c] as const))(
    '%s',
    (_name, c) => {
      expect(formatOne(c.template, c.values)).toBe(c.expected);
    },
  );
});

describe('조사 고르기: 사전', () => {
  const ko = defineMessages({ 'trash.done': '"{title}"을(를) 복구했습니다.' });
  const en = { 'trash.done': 'Restored "{title}".' };

  it('수로 넣은 값도 읽어서 고른다', () => {
    const i18n = createI18n('ko', defineMessages({ left: '{count}이(가) 남았습니다' }));
    expect(i18n.t('ko', 'left', { count: 20000 })).toBe('20000이 남았습니다');
    expect(i18n.t('ko', 'left', { count: 2 })).toBe('2가 남았습니다');
  });

  it('영어 문구는 그대로다', () => {
    const i18n = createI18n('ko', ko, { en });
    expect(i18n.t('en', 'trash.done', { title: '공지' })).toBe('Restored "공지".');
  });

  it('다른 언어의 사전에 없어 한국어 문구로 대신할 때도 고른다', () => {
    const i18n = createI18n('ko', ko);
    expect(i18n.t('en', 'trash.done', { title: '공지' })).toBe('"공지"를 복구했습니다.');
  });

  it('값을 주지 않은 자리 표시는 조사 표기와 함께 그대로 둔다', () => {
    expect(formatOne('{name}을(를) 올렸습니다.', {})).toBe('{name}을(를) 올렸습니다.');
  });

  it('관리자 문구에서 고른다', () => {
    expect(
      kaslAdminI18n.t('ko', 'kasl.settings.saved', { label: '사이트 이름', time: '오후 3:04:05' }),
    ).toBe('오후 3:04:05에 "사이트 이름"을 저장했습니다.');
    expect(
      kaslAdminI18n.t('ko', 'kasl.trash.restore.doneWithSlug', {
        title: '겨울 행사',
        slug: 'winter-3',
      }),
    ).toBe('"겨울 행사"를 글 주소 winter-3으로 복구했습니다. 아직 공개되지 않은 상태입니다.');
  });

  it('공개 화면 문구에서 고른다', () => {
    expect(memberI18n.t('ko', 'kasl.member.social.loginWith', { provider: '카카오' })).toBe(
      '카카오로 로그인',
    );
    expect(memberI18n.t('ko', 'kasl.member.error.fieldRequired', { label: '이름' })).toBe(
      '이름을 입력해 주세요.',
    );
  });
});
