import path from 'node:path';
import { ESLint } from 'eslint';
import { beforeAll, describe, expect, it } from 'vitest';
import { kaslEslint } from '../config/eslint.js';

/**
 * 경계 규칙이 실제 파일에서 걸리는지 본다.
 * `fixtures/site`는 작은 가짜 사이트다. 위반 견본에는 저장소 전체 린트가 통과하도록
 * `eslint-disable-next-line`을 붙여 두었고, 여기서는 그 주석을 무시하고(`allowInlineConfig: false`) 린트한다.
 * 규칙이 더는 걸리지 않게 되면 이 테스트와 저장소 린트(쓰이지 않는 disable 주석)가 함께 실패한다.
 */
const SITE = path.join(import.meta.dirname, 'fixtures', 'site');

const BOUNDARY_RULES = [
  'kasl/feature-boundaries',
  'kasl/no-admin-in-public',
  'kasl/no-core-internals',
];

/** 위반 견본과 거기서 나와야 하는 규칙 (나오는 순서대로). 여기 없는 파일은 위반이 없어야 한다 */
const VIOLATIONS = {
  'src/admin/core-admin-internal.ts': ['kasl/no-core-internals'],
  'src/admin/feature-admin-internal.ts': ['kasl/feature-boundaries'],
  'src/app/core-admin.ts': ['kasl/no-admin-in-public'],
  'src/app/core-internals.ts': Array.from({ length: 5 }, () => 'kasl/no-core-internals'),
  'src/app/feature-admin.ts': ['kasl/no-admin-in-public'],
  'src/app/feature-internal.ts': ['kasl/feature-boundaries'],
  'src/features/a/own-admin-leak.ts': ['kasl/no-admin-in-public'],
  'src/features/b/other-feature-internal.ts': ['kasl/feature-boundaries'],
  'src/pages/home/admin-and-internal.ts': ['kasl/feature-boundaries', 'kasl/no-admin-in-public'],
  'src/ui/feature-internal.ts': ['kasl/feature-boundaries'],
};

const CLEAN = [
  'src/admin/entry.ts',
  'src/app/routes.ts',
  'src/features/a/admin/index.ts',
  'src/features/a/index.ts',
  'src/features/a/internal.ts',
  'src/features/b/admin/api.ts',
  'src/features/b/admin/index.ts',
  'src/features/b/index.ts',
  'src/features/b/internal.ts',
  'src/pages/home/home.ts',
  'src/ui/Button.ts',
];

describe('경계 규칙: 견본 사이트를 kaslEslint()로 린트', () => {
  /** @type {Map<string, import('eslint').Linter.LintMessage[]>} */
  const messages = new Map();

  beforeAll(async () => {
    const eslint = new ESLint({
      cwd: SITE,
      overrideConfigFile: true,
      overrideConfig: kaslEslint({ tsconfigRootDir: SITE }),
      allowInlineConfig: false,
    });
    for (const result of await eslint.lintFiles(['src'])) {
      const file = path.relative(SITE, result.filePath).split(path.sep).join('/');
      messages.set(file, result.messages);
    }
  }, 120_000);

  /** @param {string} file */
  const boundaryRules = (file) =>
    (messages.get(file) ?? [])
      .map((message) => message.ruleId)
      .filter((ruleId) => ruleId !== null && BOUNDARY_RULES.includes(ruleId));

  it('견본 파일을 빠짐없이 린트했고 읽지 못한 파일이 없다', () => {
    expect([...messages.keys()].sort()).toEqual([...Object.keys(VIOLATIONS), ...CLEAN].sort());
    const fatal = [...messages].flatMap(([file, list]) =>
      list.filter((message) => message.fatal).map((message) => `${file}: ${message.message}`),
    );
    expect(fatal).toEqual([]);
  });

  it.each(Object.entries(VIOLATIONS))('위반 견본 %s', (file, expected) => {
    expect(boundaryRules(file)).toEqual(expected);
  });

  it.each(CLEAN)('올바른 파일 %s', (file) => {
    expect(boundaryRules(file)).toEqual([]);
  });

  it('위반 견본은 경계 규칙 말고 다른 규칙에는 걸리지 않는다', () => {
    const others = [...messages].flatMap(([file, list]) =>
      list
        .filter((message) => message.ruleId === null || !BOUNDARY_RULES.includes(message.ruleId))
        .map((message) => `${file}: ${message.ruleId ?? ''} ${message.message}`),
    );
    expect(others).toEqual([]);
  });
});
