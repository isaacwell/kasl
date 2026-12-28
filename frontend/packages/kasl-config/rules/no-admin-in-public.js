import { slashPath } from './paths.js';

/** 관리자 코드가 있는 곳: `src/admin/**`, `src/features/<기능>/admin/**`, 코어의 `/admin` 진입점 */
const ADMIN_PATH = /(?:^|\/)admin(?:\/|$)/;
// 코어의 관리자 진입점과 선택 모듈의 관리자 진입점(`@isaacwell/kasl/board/admin`)
const ADMIN_PACKAGE = /^@isaacwell\/kasl\/(?:[a-z-]+\/)?admin(?:\/|$)/;

/**
 * 공개 화면 코드가 관리자 코드를 가져오지 못하게 한다.
 * 관리자 코드가 공개 번들에 딸려 가면 관리자 화면의 구조가 모든 방문자에게 내려간다.
 * 빌드의 번들 검사가 최종 판정을 하고, 이 규칙은 작성 중에 먼저 알려 준다.
 *
 * 관리자 코드로 보는 것: 경로에 `admin` 폴더가 있는 상대 경로·별칭 경로(`src/admin/**`,
 * `src/features/<기능>/admin/**`. 같은 기능의 `./admin/…`도 포함), 코어의 `@isaacwell/kasl/admin`.
 * 관리자 코드를 써도 되는 파일: `admin` 폴더 아래의 파일과 관리자 진입 파일(`admin.tsx` 등).
 * 파일 위치는 린트를 돌린 폴더 기준으로 본다(프로젝트가 `admin`이라는 폴더 아래에 있어도 규칙이 꺼지지 않게).
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '공개 화면 코드에서 관리자 코드를 가져오지 않습니다' },
    schema: [
      {
        type: 'object',
        properties: { aliases: { type: 'object', additionalProperties: { type: 'string' } } },
        additionalProperties: false,
      },
    ],
    messages: {
      admin:
        '공개 화면 코드에서 관리자 코드 "{{source}}"를 가져오지 마세요. 관리자 코드는 admin/ 아래 파일에서만 쓸 수 있습니다.',
    },
  },
  create(context) {
    /** @type {Record<string, string>} 예: { '@/': 'src/' } */
    const aliases = context.options[0]?.aliases ?? {};
    const absolute = slashPath(context.filename);
    const cwd = `${slashPath(context.cwd).replace(/\/$/, '')}/`;
    const filename = absolute.startsWith(cwd) ? absolute.slice(cwd.length) : absolute;
    // 관리자 폴더 안의 파일과 관리자 진입 파일(admin.tsx 등)은 관리자 코드를 써도 된다
    if (ADMIN_PATH.test(filename) || /(?:^|\/)admin\.[cm]?[jt]sx?$/.test(filename)) return {};

    /** 별칭을 풀어 파일 경로로 바꾼다. 별칭이 아니면 null. @param {string} source */
    function unalias(source) {
      for (const [prefix, target] of Object.entries(aliases)) {
        if (source.startsWith(prefix)) return `${target}${source.slice(prefix.length)}`;
      }
      return null;
    }

    /** @param {import('estree').Node | null | undefined} sourceNode */
    function check(sourceNode) {
      if (sourceNode?.type !== 'Literal' || typeof sourceNode.value !== 'string') return;
      const source = sourceNode.value;
      const local = source.startsWith('.') ? source : unalias(source);
      const isAdmin = local === null ? ADMIN_PACKAGE.test(source) : ADMIN_PATH.test(local);
      if (isAdmin) context.report({ node: sourceNode, messageId: 'admin', data: { source } });
    }

    return {
      ImportDeclaration: (node) => check(node.source),
      ExportNamedDeclaration: (node) => check(node.source),
      ExportAllDeclaration: (node) => check(node.source),
      ImportExpression: (node) => check(node.source),
    };
  },
};
