import { readFileSync } from 'node:fs';
import { RuleTester } from 'eslint';
import tseslint from 'typescript-eslint';
import { afterAll, describe, expect, it } from 'vitest';
import featureBoundaries from '../rules/feature-boundaries.js';
import noAdminInPublic from '../rules/no-admin-in-public.js';
import noArbitraryValue from '../rules/no-arbitrary-value.js';
import noCoreInternals, { CORE_ENTRIES } from '../rules/no-core-internals.js';
import noHardcodedText from '../rules/no-hardcoded-text.js';
import noFocusInAnimationFrame from '../rules/no-focus-in-animation-frame.js';
import noPlaceholder from '../rules/no-placeholder.js';
import noRawColor from '../rules/no-raw-color.js';
import { slashPath } from '../rules/paths.js';

RuleTester.afterAll = afterAll;
RuleTester.describe = describe;
RuleTester.it = it;
RuleTester.itOnly = it.only;

const tester = new RuleTester({
  languageOptions: {
    parser: tseslint.parser,
    parserOptions: { ecmaFeatures: { jsx: true } },
  },
});

tester.run('no-hardcoded-text', noHardcodedText, {
  valid: [
    { name: '사전에서 읽은 문구', code: '<p>{t("notice.title")}</p>' },
    { name: '영문·숫자·기호', code: '<p>KASL 2026 · v1</p>' },
    { name: '속성도 사전에서 읽음', code: '<img alt={t("logo.alt")} src="/a.png" />' },
    { name: '범위 밖 속성', code: '<div data-name="이름" />' },
    { name: 'JSX 밖의 문자열(로그, 예외)', code: 'throw new Error("제목 선언이 없다")' },
  ],
  invalid: [
    { name: 'JSX 글자', code: '<p>공지사항</p>', errors: [{ messageId: 'text' }] },
    { name: '중괄호 안의 문자열', code: '<p>{"공지사항"}</p>', errors: [{ messageId: 'text' }] },
    {
      name: '조건식의 양쪽',
      code: '<p>{ko ? "소개" : "About"}</p>',
      errors: [{ messageId: 'text' }],
    },
    { name: '템플릿', code: '<p>{`${n}건`}</p>', errors: [{ messageId: 'text' }] },
    {
      name: 'aria-label',
      code: '<nav aria-label="주 메뉴" />',
      errors: [{ messageId: 'attribute' }],
    },
    {
      name: 'alt, title, placeholder',
      code: '<><img alt="로고" /><abbr title="한국 시간" /><input placeholder={"검색어"} /></>',
      errors: [{ messageId: 'attribute' }, { messageId: 'attribute' }, { messageId: 'attribute' }],
    },
  ],
});

tester.run('no-focus-in-animation-frame', noFocusInAnimationFrame, {
  valid: [
    { name: '렌더 뒤에 옮기는 요청', code: 'setShown(x); focusAfterRender(ref);' },
    { name: '프레임에서 재기만 함', code: 'requestAnimationFrame(() => { measure(box); });' },
    { name: '이벤트 안에서 바로 옮김', code: 'onClick = () => { focusByCode(button); };' },
  ],
  invalid: [
    {
      name: 'focusByCode',
      code: 'requestAnimationFrame(() => { if (ref.current !== null) focusByCode(ref.current); });',
      errors: [{ messageId: 'focusInFrame' }],
    },
    {
      name: '요소의 focus()와 window.requestAnimationFrame',
      code: 'window.requestAnimationFrame(function () { (button ?? search.current)?.focus(); });',
      errors: [{ messageId: 'focusInFrame' }],
    },
  ],
});

tester.run('no-placeholder', noPlaceholder, {
  valid: [
    { name: '예시는 도움말에', code: '<TextField label={l} help={t("field.help")} />' },
    { name: '늦게 오는 내용의 자리', code: '<DataSection placeholder={<Loading />} />' },
    { name: '입력 칸이 아닌 요소의 데이터 속성', code: '<div data-placeholder="" />' },
  ],
  invalid: [
    {
      name: '기본 입력 요소',
      code: '<><input placeholder={t("a")} /><textarea placeholder="e.g." /></>',
      errors: [{ messageId: 'placeholder' }, { messageId: 'placeholder' }],
    },
    {
      name: '입력 칸 부품',
      code: '<><TextField placeholder="x" /><TextAreaField placeholder="x" /><SearchInput placeholder="x" /><ui.Input placeholder="x" /></>',
      errors: [
        { messageId: 'placeholder' },
        { messageId: 'placeholder' },
        { messageId: 'placeholder' },
        { messageId: 'placeholder' },
      ],
    },
  ],
});

tester.run('no-raw-color', noRawColor, {
  valid: [
    { name: '토큰 클래스', code: '<div className="bg-surface text-text" />' },
    { name: '토큰 변수', code: 'const style = { color: "var(--color-text)" }' },
    { name: '색이 아닌 #', code: 'document.querySelector("#root"); const href = "/a#top"' },
    { name: '가져오기 경로', code: 'import x from "#abc"' },
  ],
  invalid: [
    { name: '16진수 색', code: 'const c = "#4A2A82"', errors: [{ messageId: 'color' }] },
    { name: '짧은 16진수 색', code: 'const c = "#fff"', errors: [{ messageId: 'color' }] },
    {
      name: '색 함수',
      code: 'const style = { color: "rgb(0 0 0 / 50%)" }',
      errors: [{ messageId: 'color' }],
    },
    {
      name: '템플릿 안의 색',
      code: 'const c = `1px solid oklch(0.5 0.1 200)`',
      errors: [{ messageId: 'color' }],
    },
  ],
});

tester.run('no-arbitrary-value', noArbitraryValue, {
  valid: [
    { name: '토큰 클래스', code: '<div className="rounded-card bg-surface p-4 md:flex" />' },
    { name: '임의 변형은 값이 아니다', code: '<div className="data-[state=open]:flex" />' },
    { name: '배열 표기', code: 'const a = "items[0]"' },
  ],
  invalid: [
    {
      name: '임의 색',
      code: '<div className="bg-[#4A2A82]" />',
      errors: [{ messageId: 'arbitrary' }],
    },
    {
      name: '임의 크기와 변형',
      code: '<div className="p-4 md:w-[13px]" />',
      errors: [{ messageId: 'arbitrary' }],
    },
    {
      name: '변수 줄임 표기',
      code: 'const c = "text-(--my-color)"',
      errors: [{ messageId: 'arbitrary' }],
    },
    { name: '임의 속성', code: 'const c = "[color:red]"', errors: [{ messageId: 'arbitrary' }] },
  ],
});

tester.run('feature-boundaries', featureBoundaries, {
  valid: [
    {
      name: '같은 기능 안',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: 'import { api } from "./api"',
    },
    {
      name: '다른 기능의 index',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: 'import { albumRoutes } from "../album"; import { x } from "../album/index.ts"',
    },
    {
      name: '앱 기본 구조가 기능의 진입 파일을 등록',
      filename: '/site/src/admin/entry.tsx',
      code: 'import { noticeAdmin } from "../features/notice/admin"',
    },
    {
      name: '기능 폴더 밖',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: 'import { Button } from "../../ui/Button"; import { useQuery } from "@tanstack/react-query"',
    },
    {
      name: '사이트 사전이 기능의 문구 사전을 합침',
      filename: '/site/src/i18n.ts',
      code: 'import { koNotice } from "./features/notice/messages.ts"; import { koAlbum } from "./features/album/messages"',
    },
    {
      name: '별칭 경로로 문구 사전을 합침',
      filename: '/site/src/i18n.ts',
      options: [{ aliases: { '@/': 'src/' } }],
      code: 'import { koNotice } from "@/features/notice/messages.ts"',
    },
  ],
  invalid: [
    {
      name: '다른 기능의 문구 사전',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: 'import { koAlbum } from "../album/messages.ts"',
      errors: [{ messageId: 'internal', data: { feature: 'album' } }],
    },
    {
      name: '사이트 사전 밖에서 기능의 문구 사전',
      filename: '/site/src/pages/home/HomePage.tsx',
      code: 'import { koNotice } from "../../features/notice/messages.ts"',
      errors: [{ messageId: 'internal', data: { feature: 'notice' } }],
    },
    {
      name: '사이트 사전도 기능의 다른 내부 파일은 가져오지 않음',
      filename: '/site/src/i18n.ts',
      code: 'import { noticeApi } from "./features/notice/api.ts"',
      errors: [{ messageId: 'internal', data: { feature: 'notice' } }],
    },
    {
      name: '다른 기능의 내부 파일',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: 'import { albumApi } from "../album/api"',
      errors: [{ messageId: 'internal', data: { feature: 'album' } }],
    },
    {
      name: '앱 기본 구조가 기능 내부를 직접 가져옴',
      filename: '/site/src/app/routes.tsx',
      code: 'import { NoticeListPage } from "../features/notice/NoticeListPage"',
      errors: [{ messageId: 'internal' }],
    },
    {
      name: '별칭 경로',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      options: [{ aliases: { '@/': 'src/' } }],
      code: 'const m = import("@/features/album/admin/api")',
      errors: [{ messageId: 'internal' }],
    },
  ],
});

tester.run('no-admin-in-public', noAdminInPublic, {
  valid: [
    {
      name: '관리자 폴더 안에서는 가져와도 된다',
      filename: '/site/src/features/notice/admin/index.ts',
      code: 'import { DataTable } from "@isaacwell/kasl/admin"; import { api } from "./api"',
    },
    {
      name: '공개 코드가 공개 진입점을 가져옴',
      filename: '/site/src/app/routes.tsx',
      code: 'import { noticeRoutes } from "../features/notice"; import { apiKey } from "@isaacwell/kasl/api"',
    },
    {
      name: '관리자 진입 파일(src/admin/**)이 기능의 관리자 진입 파일을 등록',
      filename: '/site/src/admin/entry.tsx',
      code: 'import { noticeAdmin } from "../features/notice/admin"; import { createAdminApp } from "@isaacwell/kasl/admin"',
    },
    {
      name: '이름만 비슷한 경로',
      filename: '/site/src/app/routes.tsx',
      code: 'import { a } from "../lib/administrator"; import { b } from "@/lib/admin-like"',
      options: [{ aliases: { '@/': 'src/' } }],
    },
  ],
  invalid: [
    {
      name: '공개 코드가 기능의 관리자 진입 파일을 가져옴',
      filename: '/site/src/app/routes.tsx',
      code: 'import { noticeAdmin } from "../features/notice/admin"',
      errors: [{ messageId: 'admin' }],
    },
    {
      name: '공개 코드가 코어의 관리자 진입점을 가져옴',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: 'import { DataTable } from "@isaacwell/kasl/admin"',
      errors: [{ messageId: 'admin' }],
    },
    {
      name: '같은 기능의 공개 쪽 파일이 자기 admin/을 가져옴',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: 'import { adminApi } from "./admin/api"',
      errors: [{ messageId: 'admin' }],
    },
    {
      name: '나중에 불러오기(동적 import)와 다시 내보내기',
      filename: '/site/src/pages/home/HomePage.tsx',
      code: 'const m = import("../../admin/entry"); export * from "../../features/notice/admin/index.ts"',
      errors: [{ messageId: 'admin' }, { messageId: 'admin' }],
    },
    {
      name: '별칭 경로',
      filename: '/site/src/app/routes.tsx',
      options: [{ aliases: { '@/': 'src/' } }],
      code: 'import { noticeAdmin } from "@/features/notice/admin"',
      errors: [{ messageId: 'admin' }],
    },
  ],
});

tester.run('no-core-internals', noCoreInternals, {
  valid: [
    {
      name: '공개 진입점',
      filename: '/site/src/features/notice/NoticeListPage.tsx',
      code: [
        'import { createApi } from "@isaacwell/kasl/api"',
        'import { type PublicRoute } from "@isaacwell/kasl/site"',
        'import { useT } from "@isaacwell/kasl/headless"',
        'import { createAdminApp } from "@isaacwell/kasl/admin"',
        'import { kasl } from "@isaacwell/kasl/vite"',
        'import { prerender } from "@isaacwell/kasl/prerender"',
        'import pkg from "@isaacwell/kasl/package.json"',
      ].join(';'),
    },
    {
      name: '스타일 (Vite 쿼리 접미어 포함)',
      filename: '/site/src/admin/entry.tsx',
      code: 'import "@isaacwell/kasl/styles/admin.css"; import css from "@isaacwell/kasl/styles/base.css?inline"',
    },
    {
      name: '이름이 비슷한 다른 패키지',
      filename: '/site/src/app/routes.tsx',
      code: 'import a from "@isaacwell/kasl-config/eslint"; import b from "@isaacwell/kaslx/src/a"; import c from "kasl/src/a"',
    },
    {
      name: '사이트 안의 상대 경로',
      filename: '/site/src/app/routes.tsx',
      code: 'import { a } from "../features/notice"; import { b } from "../../packages/kasl-extra/src/b"',
    },
    {
      name: '코어 패키지 안: 소스끼리',
      filename: '/repo/frontend/packages/kasl/src/admin/AdminApp.tsx',
      code: 'import { api } from "../api/index.ts"; import { x } from "./editor/x.ts"',
    },
    {
      name: '코어 패키지 안: 테스트, 스타일 가이드, E2E가 소스를 상대 경로로',
      filename: '/repo/frontend/packages/kasl/test/vite/checks.test.ts',
      code: 'import { check } from "../../src/vite/checks.ts"; const m = import("../../dist/cli/contrast.js")',
    },
    {
      name: '코어 패키지 안: 견본 사이트가 공개 진입점으로',
      filename: '/repo/frontend/packages/kasl/test/fixtures/site/src/app/routes.tsx',
      code: 'import type { PublicRoute } from "@isaacwell/kasl/site"',
    },
    {
      name: '코어 패키지 안: 별칭으로 자기 소스를',
      filename: '/repo/frontend/packages/kasl/styleguide/main.tsx',
      code: 'import { x } from "~/packages/kasl/src/admin/x.ts"',
    },
    {
      name: '설치된 코어 패키지 안의 파일끼리',
      filename: '/site/node_modules/@isaacwell/kasl/dist/admin/index.js',
      code: 'export * from "../api/index.js"',
    },
  ],
  invalid: [
    {
      name: '패키지 이름만',
      filename: '/site/src/app/routes.tsx',
      code: 'import { x } from "@isaacwell/kasl"',
      errors: [{ messageId: 'noRoot' }],
    },
    {
      name: '소스·빌드 결과 경로',
      filename: '/site/src/app/routes.tsx',
      code: 'import { a } from "@isaacwell/kasl/src/api/client.ts"; import { b } from "@isaacwell/kasl/dist/api/index.js"',
      errors: [
        { messageId: 'subpath', data: { source: '@isaacwell/kasl/src/api/client.ts' } },
        { messageId: 'subpath', data: { source: '@isaacwell/kasl/dist/api/index.js' } },
      ],
    },
    {
      name: '진입점 아래의 내부 모듈',
      filename: '/site/src/features/notice/admin/NoticeAdminEditPage.tsx',
      code: 'import { Editor } from "@isaacwell/kasl/admin/editor/RichTextEditor"; import { c } from "@isaacwell/kasl/api/client"',
      errors: [{ messageId: 'subpath' }, { messageId: 'subpath' }],
    },
    {
      name: '진입점이 아닌 것: 스타일 폴더의 css 아닌 파일, 실행 파일, 없는 진입점',
      filename: '/site/src/app/routes.tsx',
      code: 'import a from "@isaacwell/kasl/styles/tokens.json"; import b from "@isaacwell/kasl/cli/contrast"; import c from "@isaacwell/kasl/api/"',
      errors: [{ messageId: 'subpath' }, { messageId: 'subpath' }, { messageId: 'subpath' }],
    },
    {
      name: '다시 내보내기, 나중에 불러오기, 타입 자리의 import, require',
      filename: '/site/src/app/routes.tsx',
      code: [
        'export * from "@isaacwell/kasl/src/headless/index.ts"',
        'export { a } from "@isaacwell/kasl/dist/headless/index.js"',
        'const m = import("@isaacwell/kasl/src/admin/index.ts")',
        'type T = import("@isaacwell/kasl/src/api/client.ts").Client',
        'import r = require("@isaacwell/kasl/dist/api/index.js")',
      ].join(';'),
      errors: [
        { messageId: 'subpath' },
        { messageId: 'subpath' },
        { messageId: 'subpath' },
        { messageId: 'subpath' },
        { messageId: 'subpath' },
      ],
    },
    {
      name: '설치된 패키지를 상대 경로로',
      filename: '/site/src/app/routes.tsx',
      code: 'import { a } from "../../node_modules/@isaacwell/kasl/dist/api/index.js"',
      errors: [{ messageId: 'file' }],
    },
    {
      name: '설치된 패키지의 공개 진입 파일이라도 경로로는 안 된다',
      filename: '/site/src/app/routes.tsx',
      code: 'import pkg from "../../node_modules/@isaacwell/kasl/package.json"',
      errors: [{ messageId: 'file' }],
    },
    {
      name: '저장소의 코어 소스를 상대 경로로 (밖에서 안으로)',
      filename: '/repo/examples/demo-site/frontend/src/app/routes.tsx',
      code: 'import { a } from "../../../../../frontend/packages/kasl/src/api/index.ts"; import { b } from "../../../../../frontend/packages/kasl/dist/api/index.js"',
      errors: [{ messageId: 'file' }, { messageId: 'file' }],
    },
    {
      name: '같은 작업 공간의 다른 패키지에서 코어 소스로',
      filename: '/repo/frontend/packages/kasl-config/test/a.ts',
      code: 'import { a } from "../../kasl/src/api/index.ts"',
      errors: [{ messageId: 'file' }],
    },
    {
      name: '다른 저장소의 코어 패키지에서 이쪽 코어 소스로',
      filename: '/other/packages/kasl/src/a.ts',
      code: 'import { a } from "/repo/frontend/packages/kasl/src/api/index.ts"',
      errors: [{ messageId: 'file' }],
    },
    {
      name: '절대 경로, 별칭, Vite의 /@fs/',
      filename: '/site/src/app/routes.tsx',
      code: [
        'import { a } from "/repo/frontend/packages/kasl/src/api/index.ts"',
        'import { b } from "~/node_modules/@isaacwell/kasl/dist/api/index.js"',
        'import { c } from "/@fs/repo/frontend/packages/kasl/dist/api/index.js"',
      ].join(';'),
      errors: [{ messageId: 'file' }, { messageId: 'file' }, { messageId: 'file' }],
    },
  ],
});

describe('no-core-internals의 진입점 목록', () => {
  it('코어 package.json의 exports와 같다', () => {
    const corePackage = JSON.parse(
      readFileSync(new URL('../../kasl/package.json', import.meta.url), 'utf8'),
    );
    expect([...CORE_ENTRIES].sort()).toEqual(Object.keys(corePackage.exports).sort());
  });
});

describe('규칙이 다루는 파일 경로 (Windows)', () => {
  it('Windows 경로는 슬래시로 바꾸고 앞에 /를 붙여 path.posix가 절대 경로로 본다', () => {
    expect(slashPath('C:\\site\\src\\features\\notice\\index.ts', '\\')).toBe(
      '/C:/site/src/features/notice/index.ts',
    );
    expect(slashPath('c:\\site', '\\')).toBe('/c:/site');
    expect(slashPath('\\\\server\\share\\site\\a.ts', '\\')).toBe('//server/share/site/a.ts');
  });

  it('리눅스·macOS 경로는 그대로 둔다', () => {
    expect(slashPath('/site/src/a.ts', '/')).toBe('/site/src/a.ts');
  });
});

// Windows에서 slashPath가 만든 모양(`/C:/…`)의 파일 이름으로 판정이 리눅스와 같은지 본다
tester.run('no-core-internals (Windows 경로)', noCoreInternals, {
  valid: [
    {
      name: '코어 패키지 안의 상대 참조',
      filename: '/C:/repo/frontend/packages/kasl/src/admin/AdminApp.tsx',
      code: 'import { a } from "../api/index.ts"',
    },
  ],
  invalid: [
    {
      name: '사이트에서 코어의 소스로 들어오는 상대 경로',
      filename: '/C:/repo/examples/demo-site/frontend/src/app/routes.tsx',
      code: 'import { a } from "../../../../../frontend/packages/kasl/src/api/index.ts"',
      errors: [{ messageId: 'file' }],
    },
    {
      name: 'Windows 절대 경로',
      filename: '/C:/site/src/app/routes.tsx',
      code: 'import { a } from "C:\\\\repo\\\\frontend\\\\packages\\\\kasl\\\\src\\\\api\\\\index.ts"',
      errors: [{ messageId: 'file' }],
    },
  ],
});
