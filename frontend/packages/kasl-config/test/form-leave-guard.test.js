import { Linter } from 'eslint';
import { describe, expect, it } from 'vitest';
import { kaslPlugin } from '../config/eslint.js';

/** 여러 줄 글을 입력하는 관리자 폼은 나가기 확인이 있어야 한다: 없으면 메뉴를 옮기거나 새로 고칠 때 쓰던 글이 사라진다 */
describe('kasl/form-leave-guard', () => {
  const linter = new Linter({ configType: 'flat' });
  const lint = (code) =>
    linter
      .verify(code, [
        {
          plugins: { kasl: kaslPlugin },
          languageOptions: { parserOptions: { ecmaFeatures: { jsx: true } } },
          rules: { 'kasl/form-leave-guard': 'error' },
        },
      ])
      .map((message) => message.ruleId ?? message.message);
  const page = (jsx, body = '') => `function Page() { ${body} return ${jsx}; }`;

  it.each([
    page('<AdminForm><TextAreaField /></AdminForm>'),
    page('<AdminForm {...rest}><div>{late && <TextAreaField />}</div></AdminForm>'),
    page('<ul>{rows.map((row) => <AdminForm key={row}><TextAreaField /></AdminForm>)}</ul>'),
    'const form = <AdminForm><TextAreaField /></AdminForm>;',
    // 다른 컴포넌트의 확인은 이 폼을 지키지 않는다
    `function Other() { useLeaveGuard(dirty); return null; } ${page('<AdminForm><TextAreaField /></AdminForm>')}`,
  ])('%s는 걸린다', (code) => {
    expect(lint(code)).toEqual(['kasl/form-leave-guard']);
  });

  it.each([
    page('<AdminForm guardLeave={guard}><TextAreaField /></AdminForm>'),
    page('<AdminForm {...(asks ? { guardLeave: guard } : {})}><TextAreaField /></AdminForm>'),
    page('<AdminForm><TextAreaField /></AdminForm>', 'const leave = useLeaveGuard(dirty);'),
    page('<AdminForm><TextAreaField /></AdminForm>', "useUnsavedInput(note !== '');"),
    // 콜백 안의 폼은 바깥 컴포넌트의 확인을 본다
    page(
      '<ul>{rows.map((row) => <AdminForm key={row}><TextAreaField /></AdminForm>)}</ul>',
      'useUnsavedInput(dirty);',
    ),
    // 검색·필터처럼 짧은 칸만 있는 폼
    page('<AdminForm><TextField /><SelectField /></AdminForm>'),
    // 대화상자는 닫기 전에 스스로 묻는다
    page('<AdminDialog><AdminForm><TextAreaField /></AdminForm></AdminDialog>'),
    page('<AdminForm><TextField /><ReasonDialog><TextAreaField /></ReasonDialog></AdminForm>'),
    page('<TextAreaField />'),
  ])('%s는 통과한다', (code) => {
    expect(lint(code)).toEqual([]);
  });

  it('한 컴포넌트의 폼마다 따로 알린다', () => {
    expect(
      lint(
        page(
          '<><AdminForm><TextAreaField /></AdminForm><AdminForm guardLeave={g}><TextAreaField /></AdminForm><AdminForm><TextAreaField /></AdminForm></>',
        ),
      ),
    ).toEqual(['kasl/form-leave-guard', 'kasl/form-leave-guard']);
  });
});
