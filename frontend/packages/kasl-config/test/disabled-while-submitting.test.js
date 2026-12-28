import { Linter } from 'eslint';
import { describe, expect, it } from 'vitest';
import { disabledWhileSubmitting, kaslEslint } from '../config/eslint.js';

/** 보내는 동안 `disabled`를 붙인 버튼은 초점을 잃는다: 공개 화면과 관리자 화면에서 걸린다 */
describe('보내는 동안의 disabled 규칙', () => {
  const linter = new Linter({ configType: 'flat' });
  const lint = (jsx) =>
    linter
      .verify(`const view = ${jsx};`, [
        {
          languageOptions: { parserOptions: { ecmaFeatures: { jsx: true } } },
          rules: { 'no-restricted-syntax': ['error', disabledWhileSubmitting] },
        },
      ])
      .map((message) => message.ruleId ?? message.message);

  it.each([
    '<button disabled={form.submitting} />',
    '<button disabled={submitting} />',
    '<button disabled={link.submitting || locked} />',
    '<button disabled={busy} />',
    '<input type="checkbox" disabled={rows.length === 0 || busy} />',
    '<button disabled={saving} />',
    '<button disabled={sending} />',
    '<button disabled={pending} />',
  ])('%s는 걸린다', (jsx) => {
    expect(lint(jsx)).toEqual(['no-restricted-syntax']);
  });

  it.each([
    '<button aria-disabled={form.submitting ? true : undefined} />',
    '<button aria-disabled={busy ? true : undefined} />',
    '<button disabled={page <= 1} />',
    '<SubmitButton submitting={form.submitting} />',
  ])('%s는 통과한다', (jsx) => {
    expect(lint(jsx)).toEqual([]);
  });

  it('공통 설정이 공개 화면과 관리자 화면에 이 규칙을 켜고 테스트에는 켜지 않는다', () => {
    const block = kaslEslint().find((config) =>
      config.rules?.['no-restricted-syntax']?.includes(disabledWhileSubmitting),
    );
    expect(block?.files).toEqual(['**/*.tsx']);
    expect(block?.ignores).toEqual(expect.arrayContaining(['**/*.test.tsx']));
    expect(block?.ignores).not.toContain('**/admin/**');
  });
});
