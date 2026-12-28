import { Linter } from 'eslint';
import { describe, expect, it } from 'vitest';
import { kaslPlugin } from '../config/eslint.js';

/** 입력란이 있는 관리자 대화상자는 `closeGuard`가 있어야 한다: 없으면 Esc에 입력한 내용이 사라진다 */
describe('kasl/dialog-close-guard', () => {
  const linter = new Linter({ configType: 'flat' });
  const lint = (jsx) =>
    linter
      .verify(`const view = ${jsx};`, [
        {
          plugins: { kasl: kaslPlugin },
          languageOptions: { parserOptions: { ecmaFeatures: { jsx: true } } },
          rules: { 'kasl/dialog-close-guard': 'error' },
        },
      ])
      .map((message) => message.ruleId ?? message.message);

  it.each([
    '<AdminDialog open><TextAreaField /></AdminDialog>',
    '<AdminDialog open><form><div>{late && <TextField />}</div></form></AdminDialog>',
    '<AdminDialog open><RadioGroupField /><CheckboxField /></AdminDialog>',
    '<AdminDialog open><DataSubjectGroupFields /></AdminDialog>',
    '<AdminDialog open {...rest}><input /></AdminDialog>',
  ])('%s는 걸린다', (jsx) => {
    expect(lint(jsx)).toEqual(['kasl/dialog-close-guard']);
  });

  it.each([
    '<AdminDialog open closeGuard={guard}><TextAreaField /></AdminDialog>',
    '<AdminDialog open {...(asks ? { closeGuard: guard } : {})}><TextAreaField /></AdminDialog>',
    '<AdminDialog open><p>읽을 내용</p></AdminDialog>',
    '<AdminDialog open><FieldError /><LoadingState /></AdminDialog>',
    // 고르는 칸 하나는 다시 고르면 된다
    '<AdminDialog open><RadioGroupField /></AdminDialog>',
    // 스스로 묻는 대화상자와 대화상자 밖의 칸
    '<FormDialog><TextField /></FormDialog>',
    '<><TextField /><AdminDialog open><p>글</p></AdminDialog></>',
  ])('%s는 통과한다', (jsx) => {
    expect(lint(jsx)).toEqual([]);
  });

  it('바깥 대화상자의 입력란과 안의 대화상자를 따로 본다', () => {
    expect(
      lint(
        '<AdminDialog open closeGuard={guard}><TextField /><AdminDialog open><TextField /></AdminDialog></AdminDialog>',
      ),
    ).toEqual(['kasl/dialog-close-guard']);
  });
});
