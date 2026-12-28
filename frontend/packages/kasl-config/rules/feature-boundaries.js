import path from 'node:path';
import { slashPath } from './paths.js';

/** 다른 기능에서 가져와도 되는 진입 파일 (공개용 index, 관리자용 admin/index) */
const ENTRY = /^(?:admin(?:\/|$))?(?:index(?:\.[cm]?[jt]sx?)?)?$/;

/** 기능의 문구 사전. 사이트 사전(`src/i18n.ts`)만 가져와 합친다 */
const MESSAGES = /^messages(?:\.[cm]?[jt]sx?)?$/;

/**
 * @param {string} file 슬래시로 통일한 경로
 * @param {string} featuresDir 예: 'src/features'
 * @returns {{ feature: string, rest: string } | null}
 */
function featureOf(file, featuresDir) {
  const marker = `/${featuresDir}/`;
  const at = file.lastIndexOf(marker);
  if (at === -1) return null;
  const [feature = '', ...rest] = file.slice(at + marker.length).split('/');
  return feature === '' ? null : { feature, rest: rest.join('/') };
}

/**
 * 기능 폴더끼리는 진입 파일(`index.ts`, `admin/index.ts`)로만 참조하게 한다.
 * 기능을 없앨 때 폴더와 등록 한 줄만 지우면 되도록, 다른 기능의 내부 파일에 기대지 못하게 막는다.
 * 기능의 문구 사전(`messages.ts`)은 기능 폴더 옆의 사이트 사전(`src/i18n.ts`)만 가져온다: 사전을 합치는 곳이 거기 하나다.
 * 기능의 화면은 합친 사전(`src/i18n.ts`의 `i18n`)으로 읽는다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '다른 기능 폴더의 내부 파일을 직접 가져오지 않습니다' },
    schema: [
      {
        type: 'object',
        properties: {
          featuresDir: { type: 'string' },
          aliases: { type: 'object', additionalProperties: { type: 'string' } },
        },
        additionalProperties: false,
      },
    ],
    messages: {
      internal:
        '다른 기능 "{{feature}}"의 내부 파일을 직접 가져오지 마세요. 그 기능의 index.ts(관리자 화면은 admin/index.ts)가 내보낸 것만 쓰세요. 기능의 문구 사전(messages.ts)은 사이트 사전(src/i18n.ts)에서만 가져올 수 있습니다.',
    },
  },
  create(context) {
    const options = context.options[0] ?? {};
    const featuresDir = (options.featuresDir ?? 'src/features').replace(/^\/|\/$/g, '');
    /** @type {Record<string, string>} 예: { '@/': 'src/' } */
    const aliases = options.aliases ?? {};
    const filename = slashPath(context.filename);
    const self = featureOf(filename, featuresDir);
    /** 사이트 사전인가: 기능 폴더의 부모 폴더에 있는 `i18n.ts` (예: `src/i18n.ts`) */
    const dictionary = path.posix.join(path.posix.dirname(featuresDir), 'i18n');
    const isDictionary = filename.replace(/\.[cm]?[jt]sx?$/, '').endsWith(`/${dictionary}`);

    /** 가져오기 경로를 파일 경로로 바꾼다. 패키지 이름이면 null. @param {string} source */
    function resolve(source) {
      if (source.startsWith('.')) return path.posix.resolve(path.posix.dirname(filename), source);
      for (const [prefix, target] of Object.entries(aliases)) {
        if (source.startsWith(prefix)) return `/${target}${source.slice(prefix.length)}`;
      }
      return null;
    }

    /** @param {import('estree').Node | null | undefined} sourceNode */
    function check(sourceNode) {
      if (sourceNode?.type !== 'Literal' || typeof sourceNode.value !== 'string') return;
      const resolved = resolve(sourceNode.value);
      if (resolved === null) return;
      const target = featureOf(resolved, featuresDir);
      if (target === null || target.feature === self?.feature) return;
      if (ENTRY.test(target.rest)) return;
      if (isDictionary && MESSAGES.test(target.rest)) return;
      context.report({
        node: sourceNode,
        messageId: 'internal',
        data: { feature: target.feature },
      });
    }

    return {
      ImportDeclaration: (node) => check(node.source),
      ExportNamedDeclaration: (node) => check(node.source),
      ExportAllDeclaration: (node) => check(node.source),
      ImportExpression: (node) => check(node.source),
    };
  },
};
