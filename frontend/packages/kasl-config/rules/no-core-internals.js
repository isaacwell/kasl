import path from 'node:path';
import { slashPath } from './paths.js';

/** 코어 패키지 이름 */
const CORE = '@isaacwell/kasl';

/**
 * 코어의 공개 진입점. `@isaacwell/kasl`의 `package.json` `exports`와 같은 목록이다
 * (둘이 어긋나면 `test/rules.test.js`가 실패한다).
 */
export const CORE_ENTRIES = [
  './api',
  './headless',
  './admin',
  './vite',
  './prerender',
  // 선택 모듈의 화면: 공개 화면과 관리자 화면의 진입점이 따로다
  './board',
  './board/admin',
  // 신고 모듈: 신고 부품(공개)과 관리자 화면(신고 처리). 회원·댓글 모듈이 이 모듈에 의존한다
  './moderation',
  './moderation/admin',
  // 회원 모듈: 공개 화면과 관리자 화면(회원 관리, 유출 통지)
  './member',
  './member/admin',
  // 댓글 모듈: 댓글 부품(공개)과 관리자 화면(댓글 관리, 댓글 설정)
  './comment',
  './comment/admin',
  // AI 모듈: 방문자 AI(공개)와 관리자 화면(작성 보조, 번역 초안, 챗봇, 사용량)
  './ai',
  './ai/admin',
  // 주문·결제 모듈: 구매자 화면(공개)과 관리자 화면(주문, 청약철회·환급)
  './commerce',
  './commerce/admin',
  // 사이트 선언과 기본 화면 레이아웃: `src/site.ts`, 기능의 `defineFeature`·`defineFeatureAdmin`, 기본 부품
  './site',
  './site/admin',
  './site-ui',
  // 기본 UI: headless 부품에 토큰으로 모양을 입힌 것. 관리자·공개 화면 공용
  './ui',
  // 선택 모듈의 사이트 묶음: `defineSite({ modules: [board(), moderation(), member(), comment(), ai(), commerce()] })`
  './board/site',
  './moderation/site',
  './member/site',
  './comment/site',
  './ai/site',
  './commerce/site',
  // 테스트 묶음: `kaslSuites()`, 실제 서버 E2E 도우미, axe 접근성 검사
  './testing',
  './testing/axe',
  './testing/e2e-real',
  './styles/*.css',
  './assets/*',
  './swizzle.json',
  './package.json',
];

/** 설치된 코어 패키지의 안쪽: `…/node_modules/@isaacwell/kasl/…` */
const INSTALLED = /^(.*\/)?node_modules\/@isaacwell\/kasl\//;
/** 저장소(작업 공간)에 놓인 코어 패키지의 소스·빌드 결과: `…/packages/kasl/src/…`, `…/packages/kasl/dist/…` */
const WORKSPACE = /^(.*\/)?packages\/kasl\/(?:src|dist)\//;

/** 가져오는 파일이 코어 패키지 폴더 안에 있는가 */
const IN_CORE = /\/(?:node_modules\/@isaacwell|packages)\/kasl\//;

/**
 * `exports`의 키 하나를 정규식으로 바꾼다. `*`는 Node와 같이 `/`를 포함한 한 글자 이상에 맞는다.
 * @param {string} entry 예: './styles/*.css'
 */
function entryPattern(entry) {
  const escaped = entry
    .slice(1)
    .split('*')
    .map((part) => part.replace(/[.+?^${}()|[\]\\]/g, '\\$&'))
    .join('.+');
  return new RegExp(`^${escaped}$`);
}

const ENTRY_PATTERNS = CORE_ENTRIES.map(entryPattern);

/**
 * 사이트 코드가 코어의 내부 경로를 가져오지 못하게 한다.
 * 백엔드의 "사이트가 코어 내부 패키지를 쓰지 않음(공개 API만)"(ArchUnit)과 짝이 되는 프론트 규칙이다.
 * 내부 파일은 코어를 올릴 때 예고 없이 옮겨지고, 관리자 화면의 내부 모듈을 공개 화면이 끌어 쓰는 길도 된다.
 *
 * 판정:
 * - 패키지 이름으로 쓴 경로(`@isaacwell/kasl/…`)는 공개 진입점 목록에 있을 때만 허용한다.
 *   패키지 이름만 쓰는 것도 진입점이 없으므로 잡는다. Vite의 `?inline` 같은 쿼리 접미어는 떼고 본다.
 * - 상대 경로·절대 경로·별칭은 `node_modules/@isaacwell/kasl/`이나 `packages/kasl/(src|dist)/`에 닿으면 잡는다.
 *   단, **밖에서 안으로 들어올 때만** 잡는다. 가져오는 파일이 같은 코어 패키지 폴더 안에 있으면
 *   (코어의 소스, 테스트, 스타일 가이드, E2E) 패키지 안의 상대 참조이므로 허용한다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '코어(@isaacwell/kasl)의 공개 진입점 밖의 경로를 가져오지 않습니다' },
    schema: [],
    messages: {
      noRoot:
        '"@isaacwell/kasl"에는 기본 진입점이 없습니다. @isaacwell/kasl/api, /headless, /admin, /vite, /prerender 가운데 필요한 진입점을 적으세요.',
      subpath:
        '코어의 내부 경로 "{{source}}"를 가져오지 마세요. 공개 진입점(@isaacwell/kasl/api, /headless, /admin, /vite, /prerender, /styles/*.css)이 내보낸 것만 쓰세요.',
      file: '코어 패키지의 파일 "{{source}}"를 경로로 직접 가져오지 마세요. 공개 진입점(@isaacwell/kasl/api, /headless, /admin, /vite, /prerender, /styles/*.css)으로 가져오세요.',
    },
  },
  create(context) {
    const filename = slashPath(context.filename);

    /**
     * 경로가 코어 패키지 안쪽을 가리키면 그 패키지 폴더(끝에 `/`)를 돌려준다.
     * @param {string} target 슬래시로 통일한 경로
     */
    function coreRootOf(target) {
      const installed = INSTALLED.exec(target);
      if (installed) return `${installed[1] ?? ''}node_modules/@isaacwell/kasl/`;
      const workspace = WORKSPACE.exec(target);
      if (workspace) return `${workspace[1] ?? ''}packages/kasl/`;
      return null;
    }

    /** @param {any} sourceNode */
    function check(sourceNode) {
      if (sourceNode?.type !== 'Literal' || typeof sourceNode.value !== 'string') return;
      const source = sourceNode.value;

      if (source === CORE || source.startsWith(`${CORE}/`)) {
        const subpath = source.slice(CORE.length).replace(/[?#].*$/, '');
        if (subpath === '' || subpath === '/') {
          context.report({ node: sourceNode, messageId: 'noRoot' });
        } else if (!ENTRY_PATTERNS.some((pattern) => pattern.test(subpath))) {
          context.report({ node: sourceNode, messageId: 'subpath', data: { source } });
        }
        return;
      }

      const relative = source.startsWith('.');
      const target = relative
        ? path.posix.resolve(path.posix.dirname(filename), source)
        : slashPath(source, '\\');
      const root = coreRootOf(target);
      if (root === null) return;
      // 코어 패키지 자신: 같은 패키지 폴더 안의 파일끼리는 경로로 참조한다.
      // 별칭처럼 어느 폴더인지 알 수 없는 경로는 가져오는 파일이 코어 패키지 폴더 안에 있는지만 본다.
      const located = relative || source.startsWith('/');
      if (located ? filename.startsWith(root) : IN_CORE.test(filename)) return;
      context.report({ node: sourceNode, messageId: 'file', data: { source } });
    }

    return {
      ImportDeclaration: (node) => check(node.source),
      ExportNamedDeclaration: (node) => check(node.source),
      ExportAllDeclaration: (node) => check(node.source),
      ImportExpression: (node) => check(node.source),
      // 타입 자리의 `import('…')`. typescript-eslint 버전에 따라 경로가 놓인 자리가 다르다
      /** @param {any} node */
      TSImportType: (node) => check(node.source ?? node.argument?.literal ?? node.argument),
      /** @param {any} node `import x = require('…')` */
      TSExternalModuleReference: (node) => check(node.expression),
    };
  },
};
