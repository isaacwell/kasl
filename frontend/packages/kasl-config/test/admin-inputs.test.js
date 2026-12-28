import { Linter } from 'eslint';
import { describe, expect, it } from 'vitest';
import { combinedDateTime, handmadeNumberField, kaslEslint } from '../config/eslint.js';

/** 직접 만든 수 입력란(문자가 들어가고 쉼표가 없다)과 날짜·시각을 한 칸으로 받는 입력란은 관리자 화면에서 걸린다 */
describe('관리자 화면의 입력란 규칙', () => {
  const linter = new Linter({ configType: 'flat' });
  const lint = (jsx) =>
    linter
      .verify(`const view = ${jsx};`, [
        {
          languageOptions: { parserOptions: { ecmaFeatures: { jsx: true } } },
          rules: { 'no-restricted-syntax': ['error', handmadeNumberField, combinedDateTime] },
        },
      ])
      .map((message) => message.ruleId ?? message.message);

  it.each([
    '<TextField type="number" />',
    '<TextField type="datetime-local" />',
    '<input inputMode="numeric" />',
    '<TextField inputMode="decimal" />',
    "<TextField inputMode={integer ? 'numeric' : 'text'} />",
    "<TextField {...(integer ? { inputMode: 'numeric' } : {})} />",
  ])('%s는 걸린다', (jsx) => {
    expect(lint(jsx)).toEqual(['no-restricted-syntax']);
  });

  it.each([
    '<NumberField unit="명" />',
    '<TextField type="tel" inputMode="tel" />',
    '<TextField type="date" />',
    '<SelectField value="number" />',
  ])('%s는 통과한다', (jsx) => {
    expect(lint(jsx)).toEqual([]);
  });

  it('공통 설정이 관리자 화면에 두 규칙을 켠다(공개 화면과 테스트에는 켜지 않는다)', () => {
    const blocks = kaslEslint().filter((config) =>
      config.rules?.['no-restricted-syntax']?.includes(handmadeNumberField),
    );
    expect(blocks.map((block) => block.files)).toEqual([['**/admin/**/*.tsx']]);
    expect(blocks[0]?.rules?.['no-restricted-syntax']).toContain(combinedDateTime);
    expect(blocks[0]?.ignores).toEqual(expect.arrayContaining(['**/*.test.tsx']));
  });
});
