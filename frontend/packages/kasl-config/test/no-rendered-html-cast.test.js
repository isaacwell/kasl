import { RuleTester } from 'eslint';
import tseslint from 'typescript-eslint';
import { afterAll, describe, it } from 'vitest';
import noRenderedHtmlCast from '../rules/no-rendered-html-cast.js';

RuleTester.afterAll = afterAll;
RuleTester.describe = describe;
RuleTester.it = it;
RuleTester.itOnly = it.only;

const tester = new RuleTester({
  languageOptions: {
    parser: tseslint.parser,
    parserOptions: {
      projectService: { allowDefaultProject: ['*.ts'] },
      tsconfigRootDir: import.meta.dirname,
    },
  },
});

// 코어의 `src/api/rendered-html.ts`와 같은 선언
const BRAND = `
declare const renderedHtml: unique symbol;
type RenderedHtml = string & { readonly [renderedHtml]: true };
interface BodyHtmlProps { html: RenderedHtml | null }
declare const raw: string;
declare const page: { renderedHtml: RenderedHtml; title: unknown };
`;

/** @param {string} name @param {string} code */
const sample = (name, code) => ({ name, code: BRAND + code, filename: 'sample.ts' });

tester.run('no-rendered-html-cast', noRenderedHtmlCast, {
  valid: [
    sample('응답의 출력본을 그대로 씀', 'export const html = page.renderedHtml;'),
    sample(
      '이미 출력본인 값의 단언',
      'export const html = page.renderedHtml as RenderedHtml | null;',
    ),
    sample('다른 타입의 단언', 'export const title = page.title as string;'),
  ],
  invalid: [
    { ...sample('문자열을 단언', 'export const html = raw as RenderedHtml;'), errors: 1 },
    { ...sample('꺾쇠 단언', 'export const html = <RenderedHtml>raw;'), errors: 1 },
    {
      ...sample('unknown을 거친 단언', 'export const html = raw as unknown as RenderedHtml;'),
      errors: 1,
    },
    {
      ...sample('다른 이름으로 적은 단언', "export const html = raw as BodyHtmlProps['html'];"),
      errors: 1,
    },
    {
      ...sample('이름을 바꾼 타입', 'type Safe = RenderedHtml;\nexport const html = raw as Safe;'),
      errors: 1,
    },
  ],
});
