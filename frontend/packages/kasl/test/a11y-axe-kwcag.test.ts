import { readFileSync } from 'node:fs';
import path from 'node:path';
import axe from 'axe-core';
import { describe, expect, it } from 'vitest';

/**
 * 공개 대응표 `docs/a11y-axe-kwcag.md`가 설치된 axe-core의 규칙 목록과 맞는지 본다.
 * axe 버전을 올려 규칙이 늘거나 줄면 여기서 실패한다: 표의 행과 "확인한 axe-core 버전"을 새 버전에 맞춘다.
 */
const TABLE = path.resolve(import.meta.dirname, '../../../../docs/a11y-axe-kwcag.md');
const doc = readFileSync(TABLE, 'utf8');

/** KWCAG 2.2(KS X OT0003:2022)의 33개 검사항목 번호 */
const KWCAG_ITEMS = new Set(
  [
    '5.1.1 5.2.1 5.3.1 5.3.2 5.3.3 5.4.1 5.4.2 5.4.3 5.4.4',
    '6.1.1 6.1.2 6.1.3 6.1.4 6.2.1 6.2.2 6.3.1 6.4.1 6.4.2 6.4.3 6.4.4 6.5.1 6.5.2 6.5.3 6.5.4',
    '7.1.1 7.2.1 7.2.2 7.3.1 7.3.2 7.3.3 7.3.4',
    '8.1.1 8.2.1',
  ]
    .join(' ')
    .split(' '),
);

/** "## axe 규칙" 절의 표에서 첫 칸(`규칙 id`)을 읽는다 */
function tableRuleIds(markdown: string): string[] {
  const start = markdown.indexOf('\n## axe 규칙\n');
  if (start < 0) throw new Error('"## axe 규칙" 절이 없습니다');
  const section = markdown.slice(start).split('\n## ')[1] ?? '';
  return section
    .split('\n')
    .map((line) => /^\| `([a-z0-9-]+)` \|/.exec(line)?.[1])
    .filter((id): id is string => id !== undefined);
}

/** 표의 한 행의 칸들 */
function rowCells(markdown: string, ruleId: string): string[] {
  const line = markdown.split('\n').find((candidate) => candidate.startsWith(`| \`${ruleId}\` |`));
  if (line === undefined) throw new Error(`${ruleId} 행이 없습니다`);
  return line
    .slice(1, -1)
    .split(' | ')
    .map((cell) => cell.trim());
}

describe('axe 규칙 → KWCAG 대응표 (docs/a11y-axe-kwcag.md)', () => {
  const installed = axe.getRules().map((rule) => rule.ruleId);
  const listed = tableRuleIds(doc);

  it('설치된 axe-core의 규칙이 모두 표에 있다', () => {
    expect(installed.length).toBeGreaterThan(0);
    expect(installed.filter((id) => !listed.includes(id))).toEqual([]);
  });

  it('표에는 설치된 axe-core에 없는 규칙이 없고, 같은 규칙을 두 번 적지 않는다', () => {
    expect(listed.filter((id) => !installed.includes(id))).toEqual([]);
    expect(listed.filter((id, index) => listed.indexOf(id) !== index)).toEqual([]);
  });

  it('머리의 "확인한 axe-core 버전"이 설치된 버전과 같다', () => {
    expect(doc).toContain(`| 확인한 axe-core 버전 | **${axe.version}**`);
  });

  it('행마다 KWCAG 칸이 비어 있지 않고, 33개 항목 번호나 정해진 말만 쓴다', () => {
    const wcagOnly = /^WCAG 추가 [1-4]\.\d+\.\d+$/;
    const wrong = listed.filter((id) => {
      const kwcag = rowCells(doc, id)[3] ?? '';
      if (kwcag === '해당 없음(권고)') return false;
      return !kwcag.split(', ').every((part) => KWCAG_ITEMS.has(part) || wcagOnly.test(part));
    });
    expect(wrong).toEqual([]);
  });
});
