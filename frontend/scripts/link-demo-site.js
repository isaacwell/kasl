// 데모 사이트 프론트(`examples/demo-site/frontend`)가 이 작업 공간의 node_modules를 쓰게 잇는다.
//
// 데모 사이트는 `frontend/` 밖에 있어서 npm workspaces에 넣어도 의존성이 그쪽 폴더에 놓이지 않는다
// (전부 `frontend/node_modules`로 올라가고, 밖의 폴더는 위로 거슬러 올라가도 그곳에 닿지 못한다).
// 그래서 데모 사이트의 `node_modules`가 이 폴더의 것을 가리키게 링크를 만들어, 같은 버전의 도구와 코어 패키지(작업 공간 링크)를 그대로 쓴다.
// 여러 번 돌려도 같다. 링크는 git에 넣지 않는다(데모 사이트의 `.gitignore`).
//
// 링크의 종류: 리눅스·macOS는 상대 경로의 심볼릭 링크다(저장소를 컨테이너에 같은 경로로 붙여도 통한다).
// Windows는 디렉터리 정션(junction)이다. 디렉터리 심볼릭 링크는 관리자 권한이나 개발자 모드가 없으면 EPERM으로
// 실패하지만 정션은 권한이 필요 없다. 정션의 대상은 절대 경로여야 하므로 절대 경로를 준다.
import { existsSync, lstatSync, readlinkSync, symlinkSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

/**
 * 만들 링크.
 *
 * @param {string} frontendDir `frontend/`의 절대 경로
 * @param {string} platform `process.platform`
 * @returns {{ link: string, target: string, type: 'dir' | 'junction' }}
 */
export function linkPlan(frontendDir, platform) {
  const paths = platform === 'win32' ? path.win32 : path.posix;
  const demoDir = paths.resolve(frontendDir, '../examples/demo-site/frontend');
  const modules = paths.join(frontendDir, 'node_modules');
  const link = paths.join(demoDir, 'node_modules');
  if (platform === 'win32') {
    return { link, target: modules, type: 'junction' };
  }
  return { link, target: paths.relative(demoDir, modules), type: 'dir' };
}

/**
 * 이미 있는 링크(`readlinkSync`의 값)가 계획한 대상을 가리키는가. Windows의 정션은 절대 경로를 돌려주고
 * 끝에 구분자가 붙을 수 있으며 대소문자를 가리지 않는다.
 *
 * @param {string} actual 링크가 가리키는 값
 * @param {{ link: string, target: string }} plan `linkPlan`의 결과
 * @param {string} platform `process.platform`
 */
export function pointsTo(actual, plan, platform) {
  if (platform !== 'win32') {
    return actual === plan.target;
  }
  const paths = path.win32;
  const normalize = (/** @type {string} */ value) =>
    paths
      .resolve(paths.dirname(plan.link), value.replace(/^\\\\\?\\/, ''))
      .replace(/[\\/]+$/, '')
      .toLowerCase();
  return normalize(actual) === normalize(plan.target);
}

function main() {
  const frontendDir = path.resolve(import.meta.dirname, '..');
  if (!existsSync(path.join(frontendDir, 'node_modules'))) {
    console.error('frontend/node_modules가 없습니다. 먼저 frontend/에서 `npm ci`를 실행하세요.');
    process.exit(1);
  }
  const plan = linkPlan(frontendDir, process.platform);
  const stat = lstatSync(plan.link, { throwIfNoEntry: false });
  if (stat === undefined) {
    symlinkSync(plan.target, plan.link, plan.type);
    console.log(`연결했습니다: ${path.relative(frontendDir, plan.link)} -> ${plan.target}`);
  } else if (!stat.isSymbolicLink() || !pointsTo(readlinkSync(plan.link), plan, process.platform)) {
    console.error(
      `${plan.link}가 이미 있고 이 작업 공간을 가리키지 않습니다. 지우고 다시 실행하세요.`,
    );
    process.exit(1);
  }
}

if (process.argv[1] !== undefined && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main();
}
