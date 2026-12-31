#!/usr/bin/env node
import { readFileSync, realpathSync } from 'node:fs';
import {
  type ThemeName,
  type TokenSheet,
  checkContrast,
  formatContrastReport,
  parseTokenCss,
} from '../theme/tokens.ts';

const USAGE = `사용법: kasl-contrast [--merge] [--light-only] [--all] <토큰 CSS 파일>...

토큰 파일의 @contrast 선언대로 글자·배경 대비를 계산합니다.
글자 4.5:1, 큰 글자·초점 표시 3:1에 못 미치면 실패(종료 코드 1)합니다.

  --merge        여러 파일을 적은 순서대로 합쳐 한 번에 검사합니다. 뒤 파일의 값이 앞 파일의 값을 대신합니다.
                 기본 토큰을 다른 파일에서 변경하는 사이트에 사용합니다: 스타일이 적용되는 순서로 작성합니다.
                 @contrast 선언은 한 파일에만 있어도 됩니다
  --light-only   밝은 테마만 검사합니다 (공개 다크 모드를 끈 사이트)
  --all          통과한 조합도 모두 표시합니다`;

const FLAGS = ['--merge', '--light-only', '--all'];

/**
 * 토큰 파일들을 적용 순서대로 합친다. 글을 이어 붙이지 않고 파일마다 읽어 합치므로 잘못된 선언의 오류가 그 파일의 이름과 줄을 가리킨다.
 */
function mergeSheets(sheets: readonly TokenSheet[]): TokenSheet {
  return {
    tokens: new Map(sheets.flatMap((sheet) => [...sheet.tokens])),
    moreContrast: new Map(sheets.flatMap((sheet) => [...sheet.moreContrast])),
    pairs: sheets.flatMap((sheet) => sheet.pairs),
  };
}

/**
 * 토큰 대비 검사 명령. 빌드와 CI에서 부른다.
 *
 * @returns 종료 코드 (0: 통과, 1: 미달 또는 오류, 2: 사용법 오류)
 */
export function main(argv: readonly string[], print: (text: string) => void): number {
  const files = argv.filter((arg) => !arg.startsWith('--'));
  const flags = argv.filter((arg) => arg.startsWith('--'));
  const unknown = flags.filter((flag) => !FLAGS.includes(flag));
  if (files.length === 0 || unknown.length > 0) {
    print(USAGE);
    return 2;
  }
  const all = flags.includes('--all');
  const themes: ThemeName[] = flags.includes('--light-only') ? ['light'] : ['light', 'dark'];

  // 검사 한 번에 함께 읽을 파일들. 합치지 않으면 파일마다 따로 검사한다
  const groups = flags.includes('--merge') ? [files] : files.map((file) => [file]);

  let ok = true;
  for (const group of groups) {
    const label = group.join(' + ');
    try {
      const sheets = group.map((file) => parseTokenCss(readFileSync(file, 'utf8'), file));
      const report = checkContrast(mergeSheets(sheets), themes);
      print(formatContrastReport(report, label, all));
      ok &&= report.ok;
    } catch (error) {
      print(
        `대비 검사: ${label}\n  오류  ${error instanceof Error ? error.message : String(error)}`,
      );
      ok = false;
    }
  }
  return ok ? 0 : 1;
}

// 명령으로 실행했을 때만 돈다 (테스트는 main을 직접 부른다).
// node_modules/.bin의 링크로 실행되므로 실제 경로로 비교한다.
if (process.argv[1] !== undefined && import.meta.filename === realpathSync(process.argv[1])) {
  process.exitCode = main(process.argv.slice(2), (text) => {
    console.error(text);
  });
}
