import path from 'node:path';

/**
 * ESLint가 주는 파일 경로를 규칙이 `path.posix`로 다룰 수 있는 슬래시 경로로 바꾼다.
 *
 * Windows의 경로(`C:\site\src\a.ts`)는 구분자를 슬래시로 바꾸고 앞에 `/`를 붙인다(`/C:/site/src/a.ts`).
 * 그대로(`C:/site/src/a.ts`) 두면 `path.posix.resolve`가 상대 경로로 보고 작업 폴더를 앞에 붙여, 가져오는 파일의 경로와
 * 가져오는 대상의 경로가 서로 다른 모양이 된다(같은 폴더 안의 상대 가져오기를 밖에서 들어온 것으로 잘못 본다).
 *
 * @param {string} file 파일 경로
 * @param {string} [sep] 이 OS의 경로 구분자(테스트에서 Windows를 흉내 낼 때 준다)
 */
export function slashPath(file, sep = path.sep) {
  const slashed = sep === '/' ? file : file.split(sep).join('/');
  return /^[A-Za-z]:\//.test(slashed) ? `/${slashed}` : slashed;
}
