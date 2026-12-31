#!/usr/bin/env node
// kasl-gen-api: 백엔드의 OpenAPI 명세에서 사이트 API의 타입을 만든다 (KASL `docs/recipes/checks.md` "API 타입").
// 사이트의 package.json이 `"gen:api": "kasl-gen-api"`로 부르고, 사이트의 Gradle 빌드(frontendGenApi)가 그 스크립트를 부른다.
// 사이트 프론트 폴더(npm이 스크립트를 도는 곳)를 기준으로 한다.
//
// `./kasl build`가 백엔드 테스트(명세를 backend/build/openapi/site.json에 쓴다) 뒤에 이것으로 src/generated/site-api.ts를
// 다시 만든다. 내용이 같으면 쓰지 않고, 다시 썼으면 한 줄 알린다. 커밋된 파일과 다르면 `./kasl check all`(CI)이 실패한다.
// 다른 자리의 명세를 쓰려면 경로를 인자로 준다: kasl-gen-api <openapi.json>
// 명세에는 코어 API와 사이트 API가 함께 들어 있다. 기능의 `types.ts`는 여기서 필요한 타입에 이름을 붙여 다시 내보낸다:
//   import type { components } from '../../generated/site-api.ts';
//   export type NoticeDetail = components['schemas']['NoticeDetail'];
// 타입 뒤에는 백엔드의 `PublicPageProvider`가 맡는 공개 주소(`publicPages`)를 적는다. 기본 테스트가 프론트의 라우트와 비교한다.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { apiTypes, publicPagesSource } from './api-types.js';

const frontendDir = process.cwd();
const defaultSpec = path.resolve(frontendDir, '../backend/build/openapi/site.json');
const output = path.join(frontendDir, 'src/generated/site-api.ts');

const args = process.argv.slice(2);
const unknown = args.filter((arg) => arg.startsWith('-'));
if (unknown.length > 0 || args.length > 1) {
  console.error(`알 수 없는 인자입니다: ${args.join(' ')}`);
  console.error('사용법: kasl-gen-api [<openapi.json>]');
  process.exit(2);
}
const specArg = args[0];
// npm은 스크립트를 패키지 폴더에서 돌리므로, 상대 경로는 명령을 친 자리(INIT_CWD) 기준으로 푼다
const spec = specArg ? path.resolve(process.env.INIT_CWD ?? process.cwd(), specArg) : defaultSpec;

if (!existsSync(spec)) {
  console.error(`API 명세가 없습니다: ${spec}`);
  console.error(
    './kasl build가 명세와 API 타입을 함께 만듭니다(KASL 저장소는 ./kasl-repo build backend).',
  );
  process.exit(2);
}

const generated =
  (await apiTypes(pathToFileURL(spec), '@isaacwell/kasl/api')) +
  publicPagesSource(JSON.parse(readFileSync(spec, 'utf8')));

// 내용이 같으면 쓰지 않는다: 수정 시각이 바뀌면 켜 둔 Vite가 다시 읽는다
const current = existsSync(output) ? readFileSync(output, 'utf8') : null;
if (current !== generated) {
  mkdirSync(path.dirname(output), { recursive: true });
  writeFileSync(output, generated);
  // 사이트 저장소의 루트(프론트 폴더의 부모) 기준으로 알린다
  const shown = path.relative(path.dirname(frontendDir), output).split(path.sep).join('/');
  console.log(`다시 만들었습니다: ${shown}`);
}
