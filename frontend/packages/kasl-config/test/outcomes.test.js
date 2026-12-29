import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import KaslOutcomesReporter from '../config/playwright-outcomes.js';

/** 테스트 결과 보고기. 첫 실패의 오류 문구는 다시 돌리면 다른 곳에 짧게 남지 않으므로 여기서 함께 적는다 */
describe('KaslOutcomesReporter', () => {
  /** @type {string} */
  let dir;

  beforeEach(() => {
    dir = mkdtempSync(path.join(tmpdir(), 'kasl-outcomes-'));
    vi.stubEnv('KASL_E2E_OUTCOMES_FILE', path.join(dir, 'first.json'));
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    rmSync(dir, { recursive: true, force: true });
  });

  /** @param {unknown[]} results */
  function report(results) {
    const test = {
      id: 'a-1',
      parent: { project: () => ({ name: 'firefox' }) },
      outcome: () => 'unexpected',
      results,
      titlePath: () => ['', 'firefox', 'menu.spec.ts', '메뉴', '연다'],
      location: { file: path.join(dir, 'menu.spec.ts'), line: 7, column: 1 },
    };
    const reporter = new KaslOutcomesReporter();
    reporter.onBegin(
      /** @type {any} */ ({ rootDir: dir }),
      /** @type {any} */ ({ allTests: () => [test] }),
    );
    reporter.onEnd();
    return JSON.parse(readFileSync(path.join(dir, 'first.json'), 'utf8')).tests[0];
  }

  it('실패의 문구, 자리, 그 줄의 코드를 색 없이 적는다', () => {
    const error = {
      message: '\u001b[31mError: 보이지 않습니다\u001b[39m\nExpected: visible',
      location: { file: path.join(dir, 'menu.spec.ts'), line: 12, column: 3 },
      snippet: '  11 | a();\n\u001b[31m>\u001b[39m 12 | b();\n     |   ^',
    };
    expect(report([{ errors: [error] }])).toMatchObject({
      title: '메뉴 › 연다',
      ran: true,
      errors: [
        {
          message: 'Error: 보이지 않습니다\nExpected: visible',
          at: 'menu.spec.ts:12',
          code: '> 12 | b();',
        },
      ],
    });
  });

  it('자리를 모르는 오류와 돌지 않은 테스트도 적는다', () => {
    expect(report([{ errors: [{ value: '던진 값' }] }]).errors).toEqual([
      { message: '던진 값', at: '', code: '' },
    ]);
    expect(report([])).toMatchObject({ ran: false, errors: [] });
  });
});
