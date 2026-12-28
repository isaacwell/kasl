// npm 스크립트가 부르는 명령과 같은 이름의 실행 가능한 파일이 패키지 폴더 바로 아래에 없는지 본다.
// `npm run test:scripts`로 돈다.
//
// Windows의 npm은 스크립트를 cmd로 돌린다. cmd는 경로 없는 명령을 PATH보다 먼저 현재 폴더(npm이 스크립트를 돌리는
// 패키지 폴더)에서 찾고, 확장자가 없으면 PATHEXT의 확장자(기본값에 .JS가 있다)를 붙여 찾는다. 그래서 패키지 폴더의
// `vitest.js`가 `vitest run`의 `vitest`로 골라져 Windows Script Host·파일 연결로 열린다("이 .js 파일을 열 프로그램 선택"
// 창). 리눅스·macOS에서는 드러나지 않으므로 여기서 막는다. 공유 설정 파일은 `config/` 같은 하위 폴더에 둔다.
import assert from 'node:assert/strict';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, it } from 'node:test';

const frontend = path.resolve(import.meta.dirname, '..');
const repo = path.resolve(frontend, '..');

/** Windows의 PATHEXT 기본값 */
const PATHEXT = [
  '.com',
  '.exe',
  '.bat',
  '.cmd',
  '.vbs',
  '.vbe',
  '.js',
  '.jse',
  '.wsf',
  '.wsh',
  '.msc',
];

/** 스크립트가 있는 package.json: 프론트 작업 공간과 그 패키지, 데모 사이트, 새 사이트 템플릿 */
const manifests = [
  path.join(frontend, 'package.json'),
  ...readdirSync(path.join(frontend, 'packages'), { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => path.join(frontend, 'packages', entry.name, 'package.json')),
  path.join(repo, 'examples/demo-site/frontend/package.json'),
  path.join(repo, 'tools/kasl-new-site/src/main/site-template/frontend/package.json.tmpl'),
];

/**
 * 스크립트 한 줄이 부르는 명령 이름. `&&`·`||`·`|`·`;`로 나눈 조각마다 맨 앞 낱말(앞의 `이름=값`은 건너뛴다).
 *
 * @param {string} script
 * @returns {string[]}
 */
function commandNames(script) {
  return script
    .split(/&&|\|\||[|;]/)
    .map((part) => part.trim().split(/\s+/))
    .map((words) => words.find((word) => !/^[A-Za-z_][A-Za-z0-9_]*=/.test(word)) ?? '')
    .filter((word) => word !== '' && !word.includes('/') && !word.includes('\\'));
}

describe('npm 스크립트의 명령 이름', () => {
  it('조각마다 맨 앞 낱말을 고른다', () => {
    assert.deepEqual(commandNames('eslint . && prettier --check . || X=1 vitest run; a | b'), [
      'eslint',
      'prettier',
      'vitest',
      'a',
      'b',
    ]);
    assert.deepEqual(commandNames('../../../kasl-repo test'), []);
  });

  for (const manifest of manifests) {
    const folder = path.dirname(manifest);
    it(`${path.relative(repo, folder)}: 스크립트 명령과 같은 이름의 실행 가능한 파일이 폴더 바로 아래에 없다`, () => {
      assert.ok(existsSync(manifest), `${manifest}이 없습니다. 이 테스트의 목록을 고치세요`);
      const { scripts = {} } = JSON.parse(readFileSync(manifest, 'utf8'));
      const commands = new Set(
        Object.values(scripts).flatMap((script) =>
          commandNames(script).map((name) => name.toLowerCase()),
        ),
      );
      const clashes = readdirSync(folder).filter((file) => {
        const extension = path.extname(file).toLowerCase();
        return (
          PATHEXT.includes(extension) &&
          commands.has(path.basename(file, path.extname(file)).toLowerCase())
        );
      });
      assert.deepEqual(
        clashes,
        [],
        `Windows의 cmd는 이 파일을 같은 이름의 명령으로 고릅니다. 하위 폴더(예: config/)로 옮기세요`,
      );
    });
  }
});
