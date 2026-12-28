import { Linter } from 'eslint';
import { describe, expect, it } from 'vitest';
import { e2eModifierKeyRule, kaslEslint } from '../config/eslint.js';

/** E2E에서 OS마다 뜻이 다른 키를 직접 누르면 걸린다(macOS의 Control+End·Control+b) */
describe('E2E 키 규칙', () => {
  const linter = new Linter({ configType: 'flat' });
  const lint = (code) =>
    linter
      .verify(code, [{ rules: e2eModifierKeyRule }])
      .map((message) => message.ruleId ?? message.message);

  it.each([
    "page.keyboard.press('Control+End');",
    "page.keyboard.press('Control+b');",
    "page.keyboard.press('Meta+a');",
    "locator.press('Control+Home');",
    "page.keyboard.down('Control+Shift');",
  ])('%s는 걸린다', (code) => {
    expect(lint(code)).toEqual(['no-restricted-syntax']);
  });

  it.each([
    "page.keyboard.press('ControlOrMeta+b');",
    "page.keyboard.press('ArrowRight');",
    'page.keyboard.press(END_OF_DOCUMENT);',
    "page.keyboard.press('Shift+Tab');",
    "const END_OF_DOCUMENT = isMac ? 'Meta+ArrowDown' : 'Control+End';",
    "page.keyboard.type('Control+End');",
  ])('%s는 통과한다', (code) => {
    expect(lint(code)).toEqual([]);
  });

  it('공통 설정이 e2e 폴더에만 이 규칙을 켠다', () => {
    const block = kaslEslint().find((config) => config.rules === e2eModifierKeyRule);
    expect(block?.files).toEqual(['**/e2e/**']);
  });
});
