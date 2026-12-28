// Playwright 보고기: 테스트마다 id·프로젝트·결과를 KASL_E2E_OUTCOMES_FILE(JSON)에 적는다.
// 실패한 테스트만 기록을 켜고 다시 돌릴 때 첫 실행과 다시 돌린 실행 모두에 붙여, 처음 실패한 테스트(.last-run.json의 id)가
// setup인지, 첫 실행에서 돌기는 했는지(ran), 다시 돌려 통과했는지를 id로 맞춰 본다.
// 내장 JSON 보고기는 여러 프로젝트의 같은 테스트를 한 항목으로 합치며 첫 프로젝트의 id만 남겨 이 일에 쓸 수 없다.
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, relative } from 'node:path';

/** @implements {import('@playwright/test/reporter').Reporter} */
export default class KaslOutcomesReporter {
  /** @type {import('@playwright/test/reporter').Suite | undefined} */
  suite;
  /** @type {string} */
  rootDir = '';

  /**
   * @param {import('@playwright/test/reporter').FullConfig} config
   * @param {import('@playwright/test/reporter').Suite} suite
   */
  onBegin(config, suite) {
    this.rootDir = config.rootDir;
    this.suite = suite;
  }

  onEnd() {
    const file = process.env['KASL_E2E_OUTCOMES_FILE'];
    if (file === undefined || file === '') {
      throw new Error('환경 변수 KASL_E2E_OUTCOMES_FILE이 없습니다.');
    }
    const tests = (this.suite?.allTests() ?? []).map((test) => ({
      id: test.id,
      project: test.parent.project()?.name ?? '',
      outcome: test.outcome(),
      // 돌지 않은 테스트(앞의 setup이 실패해 시작하지 않음 등)는 결과가 없다. outcome은 skipped로 나온다
      ran: test.results.length > 0,
      title: test.titlePath().slice(3).join(' › '),
      file: relative(this.rootDir, test.location.file).replaceAll('\\', '/'),
      line: test.location.line,
    }));
    mkdirSync(dirname(file), { recursive: true });
    writeFileSync(file, JSON.stringify({ tests }, null, 2));
  }

  printsToStdio() {
    return false;
  }
}
