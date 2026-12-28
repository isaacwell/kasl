import { describe, expect, it } from 'vitest';
import { enPolicyHelper } from '../src/admin/messages/en.policy-helper.ts';
import { koPolicyHelper } from '../src/admin/messages/ko.policy-helper.ts';
import {
  guideKey,
  reasonGuideKey,
  reasonTextKey,
} from '../src/admin/site/policy-question-fields.tsx';
import { catalogQuestions } from './policy-questions-catalog.ts';

/**
 * 초안 작성 도우미의 직접 입력하는 칸마다 "무엇을 적는지 + 예"의 안내가 있는지 본다. 이름만 있으면 처음 쓰는 사람이 어떤 형식으로
 * 적을지 알 수 없고, 적은 글은 문서의 표와 문장에 그대로 들어간다. 칸의 목록은 서버의 질문 목록 스냅숏에서 읽으므로 새 질문이나 새 칸을
 * 더하면서 안내를 빠뜨리면 실패한다.
 */
const MAX_LENGTH = 160;

/** 사유의 최대 길이(서버의 `PolicyQuestions.MAX_REASON`) */
const MAX_REASON = 300;

const questions = catalogQuestions();

/** 직접 입력하는 칸의 이름과 안내의 키: 글 칸, 목록의 글 칸, 고르는 칸의 "그 밖에(직접 입력)", 사유 칸 */
const inputs = questions.flatMap(({ id, lawGap, fields }) => [
  ...fields.flatMap((field) => [
    ...(field.kind === 'text' ? [{ name: `${id}.${field.id}`, key: guideKey(id, field) }] : []),
    ...(field.options.includes('other')
      ? [{ name: `${id}.${field.id}-other`, key: guideKey(id, field, 'other') }]
      : []),
    ...field.columns
      .filter((column) => column.kind === 'text')
      .map((column) => ({
        name: `${id}.${field.id}.${column.id}`,
        key: guideKey(id, field, { column: column.id }),
      })),
  ]),
  ...(lawGap ? [{ name: `${id}.reason`, key: reasonGuideKey(id) }] : []),
]);

const ko: Readonly<Record<string, unknown>> = koPolicyHelper;
const en: Readonly<Record<string, unknown>> = enPolicyHelper;
/** 그 키의 문구. 없으면 빈 글 */
const read = (messages: Readonly<Record<string, unknown>>, key: string | undefined): string => {
  const text = key === undefined ? undefined : messages[key];
  return typeof text === 'string' ? text : '';
};

describe('초안 작성 도우미의 입력 칸 안내', () => {
  it('서버의 질문 목록에서 직접 입력하는 칸을 찾는다', () => {
    const names = inputs.map((input) => input.name);
    expect(names.length).toBeGreaterThan(90);
    expect(names).toEqual(
      expect.arrayContaining([
        'other-processing.rows.purpose',
        'ai-training-role.basis-other',
        'identity-basis.text',
      ]),
    );
  });

  it('칸마다 예가 든 안내가 있다', () => {
    const missing = inputs
      .filter(({ key }) => {
        return !read(ko, key).includes('예: ') || !read(en, key).includes('Example: ');
      })
      .map(({ name }) => name);
    expect(missing).toEqual([]);
  });

  it(`안내는 ${String(MAX_LENGTH)}자를 넘지 않는다`, () => {
    const long = inputs
      .filter(({ key }) => read(ko, key).length > MAX_LENGTH)
      .map(({ name, key }) => `${name}: ${String(read(ko, key).length)}자`);
    expect(long).toEqual([]);
  });

  it('법의 빈틈 질문은 "직접 입력"을 뺀 선택지마다 사유 칸을 채울 완성된 문장이 있다', () => {
    const gaps = questions
      .filter((question) => question.lawGap)
      .flatMap((question) =>
        (question.fields.find((field) => field.id === 'choice')?.options ?? []).map((option) => ({
          name: `${question.id}.${option}`,
          option,
          key: reasonTextKey(question, option),
        })),
      );
    expect(gaps.length).toBeGreaterThan(15);
    const wrong = gaps
      .filter(({ option, key }) =>
        option === 'other'
          ? key !== undefined
          : !/[가-힣]습니다\.$/u.test(read(ko, key)) ||
            !read(en, key).endsWith('.') ||
            Math.max(read(ko, key).length, read(en, key).length) > MAX_REASON,
      )
      .map(({ name }) => name);
    expect(wrong).toEqual([]);
  });
});
