// 백엔드의 OpenAPI 명세에서 API 타입을 만든다.
//
//   node scripts/gen-api.js                  코어와 선택 모듈(게시판·신고·회원·댓글·AI·주문)의 타입을 모두 만든다
//   node scripts/gen-api.js <openapi.json>   코어의 명세만 다른 자리의 것으로 만든다
//
// `./kasl-repo build backend`(루트 Gradle의 generateCoreApiTypes)가 모듈의 테스트 뒤에 이것을 부른다. 내용이 같은 파일은
// 쓰지 않고, 다시 쓴 파일은 한 줄씩 알린다. 커밋된 파일과 다르면 `./kasl-repo check all`이 실패한다.
// 명세는 백엔드의 테스트가 쓴다(모듈마다 `…OpenApiExportTest`):
//   backend/kasl-core/build/openapi/kasl-core.json      → src/api/generated/schema.ts
//   backend/kasl-board/build/openapi/kasl-board.json    → src/board/generated/schema.ts
//   backend/kasl-moderation/build/openapi/kasl-moderation.json → src/moderation/generated/schema.ts
//   backend/kasl-member/build/openapi/kasl-member.json  → src/member/generated/schema.ts
//   backend/kasl-comment/build/openapi/kasl-comment.json → src/comment/generated/schema.ts
//   backend/kasl-ai/build/openapi/kasl-ai.json          → src/ai/generated/schema.ts
//   backend/kasl-commerce/build/openapi/kasl-commerce.json → src/commerce/generated/schema.ts
//
// 모듈의 명세는 그 모듈을 켠 테스트용 앱의 것이라 코어 API가 함께 들어 있다. 모듈의 파일에는 코어 명세에 없는 주소와
// 그 주소가 쓰는 타입만 남긴다(코어 API가 바뀔 때 모듈의 파일까지 바뀌지 않게).
// 결과는 타입뿐이지만 `.d.ts`가 아니라 `.ts`로 둔다. `tsc`가 `.d.ts`는 dist로 옮기지 않아서, 배포된 패키지의 타입이 깨지기 때문이다.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { apiTypes } from '../../kasl-config/cli/api-types.js';

const packageDir = path.resolve(import.meta.dirname, '..');
const backendDir = path.resolve(packageDir, '../../../backend');

const CORE = {
  name: 'kasl-core',
  spec: path.join(backendDir, 'kasl-core/build/openapi/kasl-core.json'),
  output: 'src/api/generated/schema.ts',
};
/** 신고 모듈의 주소. 회원·댓글 모듈의 테스트용 앱도 신고 모듈을 켜므로 그 모듈의 파일에서는 뺀다 */
const REPORT_PATH =
  /^\/api\/(public|admin|member)\/(reports|report-objections|report-objection-settings)(\/|$)/;
const MODULES = ['board', 'moderation', 'member', 'comment', 'ai', 'commerce'].map((module) => ({
  name: `kasl-${module}`,
  spec: path.join(backendDir, `kasl-${module}/build/openapi/kasl-${module}.json`),
  output: `src/${module}/generated/schema.ts`,
  // 테스트용 앱이 함께 켠 다른 모듈의 주소는 그 모듈의 파일에 있다: 댓글 모듈(회원·게시판·신고도 켠다)은 댓글 주소와
  // 유출 사고의 비회원 댓글 통지 경로만, 회원 모듈(신고도 켠다)은 신고 주소를 제외하고,
  // 주문 모듈(회원·신고도 켠다)은 주문 주소만 남긴다
  only:
    module === 'comment'
      ? (url) =>
          /^\/api\/(public|member|admin)\/comment/.test(url) ||
          /^\/api\/admin\/privacy-incidents\/\{id\}\/comment-notices/.test(url)
      : module === 'member'
        ? (url) => !REPORT_PATH.test(url)
        : module === 'commerce'
          ? (url) => /^\/api\/(public|member|admin)\/commerce(\/|$)/.test(url)
          : () => true,
}));

const args = process.argv.slice(2);
if (args.some((arg) => arg.startsWith('-')) || args.length > 1) {
  console.error(`알 수 없는 인자입니다: ${args.join(' ')}`);
  console.error('사용법: node scripts/gen-api.js [<openapi.json>]');
  process.exit(2);
}
const specArg = args[0];
// npm은 스크립트를 패키지 폴더에서 돌리므로, 상대 경로는 명령을 친 자리(INIT_CWD) 기준으로 푼다
const coreSpec = specArg ? path.resolve(process.env.INIT_CWD ?? process.cwd(), specArg) : CORE.spec;

function readSpec(file) {
  if (!existsSync(file)) {
    console.error(`API 명세가 없습니다: ${file}`);
    console.error('./kasl-repo build backend가 명세와 API 타입을 함께 만듭니다.');
    process.exit(2);
  }
  return JSON.parse(readFileSync(file, 'utf8'));
}

/** 값 안의 `#/components/schemas/<이름>` 참조를 모은다 */
function collectRefs(value, found) {
  if (Array.isArray(value)) {
    for (const item of value) collectRefs(item, found);
  } else if (value !== null && typeof value === 'object') {
    for (const [key, child] of Object.entries(value)) {
      if (key === '$ref' && typeof child === 'string') {
        const match = /^#\/components\/schemas\/(.+)$/.exec(child);
        if (match !== null) found.add(match[1]);
      } else {
        collectRefs(child, found);
      }
    }
  }
}

/** 모듈의 명세에서 코어 명세에 있는 주소를 빼고, 남은 주소가 (건너서라도) 쓰는 타입만 남긴다 */
function moduleOnly(spec, core, only = () => true) {
  const paths = Object.fromEntries(
    Object.entries(spec.paths ?? {}).filter(([url]) => !(url in (core.paths ?? {})) && only(url)),
  );
  // springdoc이 붙인 작업 이름(`list_5`)의 번호는 앱의 다른 컨트롤러에 따라 달라진다: 떼어 내 주소 아래에 바로 적히게 한다
  for (const methods of Object.values(paths)) {
    for (const operation of Object.values(methods)) {
      if (operation !== null && typeof operation === 'object') delete operation.operationId;
    }
  }
  const all = spec.components?.schemas ?? {};
  const used = new Set();
  const pending = new Set();
  collectRefs(paths, pending);
  while (pending.size > 0) {
    const [name] = pending;
    pending.delete(name);
    if (used.has(name) || !(name in all)) continue;
    used.add(name);
    collectRefs(all[name], pending);
  }
  const schemas = Object.fromEntries(Object.entries(all).filter(([name]) => used.has(name)));
  return { ...spec, paths, components: { ...spec.components, schemas } };
}

const core = readSpec(coreSpec);
const targets = [{ ...CORE, document: core }];
if (specArg === undefined) {
  for (const module of MODULES) {
    targets.push({ ...module, document: moduleOnly(readSpec(module.spec), core, module.only) });
  }
}

for (const target of targets) {
  const output = path.join(packageDir, target.output);
  const generated = await apiTypes(
    target.document,
    // 생성 파일의 자리에서 `src/api/rendered-html.ts`까지의 상대 경로
    target.output === CORE.output ? '../rendered-html.ts' : '../../api/rendered-html.ts',
  );
  // 내용이 같으면 쓰지 않는다: 수정 시각이 바뀌면 켜 둔 Vite가 다시 읽는다
  const current = existsSync(output) ? readFileSync(output, 'utf8') : null;
  if (current !== generated) {
    mkdirSync(path.dirname(output), { recursive: true });
    writeFileSync(output, generated);
    console.log(`다시 만들었습니다: frontend/packages/kasl/${target.output}`);
  }
}
