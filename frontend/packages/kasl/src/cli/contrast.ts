#!/usr/bin/env node
import { readFileSync, realpathSync } from 'node:fs';
import {
  type ThemeName,
  checkContrast,
  formatContrastReport,
  parseTokenCss,
} from '../theme/tokens.ts';

const USAGE = `사용법: kasl-contrast [--light-only] [--all] <토큰 CSS 파일>...

토큰 파일의 @contrast 선언대로 글자·배경 대비를 계산합니다.
글자 4.5:1, 큰 글자·초점 표시 3:1에 못 미치면 실패(종료 코드 1)합니다.

  --light-only   밝은 테마만 검사합니다 (공개 다크 모드를 끈 사이트)
  --all          통과한 조합도 모두 표시합니다`;

/**
 * 토큰 대비 검사 명령. 빌드와 CI에서 부른다.
 *
 * @returns 종료 코드 (0: 통과, 1: 미달 또는 오류, 2: 사용법 오류)
 */
export function main(argv: readonly string[], print: (text: string) => void): number {
  const files = argv.filter((arg) => !arg.startsWith('--'));
  const flags = argv.filter((arg) => arg.startsWith('--'));
  const unknown = flags.filter((flag) => flag !== '--light-only' && flag !== '--all');
  if (files.length === 0 || unknown.length > 0) {
    print(USAGE);
    return 2;
  }
  const all = flags.includes('--all');
  const themes: ThemeName[] = flags.includes('--light-only') ? ['light'] : ['light', 'dark'];

  let ok = true;
  for (const file of files) {
    try {
      const report = checkContrast(parseTokenCss(readFileSync(file, 'utf8'), file), themes);
      print(formatContrastReport(report, file, all));
      ok &&= report.ok;
    } catch (error) {
      print(
        `대비 검사: ${file}\n  오류  ${error instanceof Error ? error.message : String(error)}`,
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
