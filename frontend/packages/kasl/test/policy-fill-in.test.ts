/**
 * 작성할 자리(`[작성 필요: …]`) 세기와 찾기. 사례 표 `fixtures/policy-fill-in.json`은 백엔드의
 * `PolicyDocumentsTest`(kasl-core, `PolicyDocuments.placeholders`)도 읽는다: 규칙을 바꾸면 두 쪽을 함께 고친다.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { Schema } from '@tiptap/pm/model';
import { describe, expect, it } from 'vitest';
import { fillInCount } from '../src/editor/fill-in-count.ts';
import { findFillIns } from '../src/editor/fill-in.ts';

interface FillInCase {
  readonly name: string;
  readonly html: string;
  readonly count: number;
}

const { cases } = JSON.parse(
  readFileSync(path.join(import.meta.dirname, 'fixtures/policy-fill-in.json'), 'utf8'),
) as { cases: readonly FillInCase[] };

describe('fillInCount: 공유 사례 표', () => {
  it.each(cases.map((c) => [c.name, c] as const))('%s', (_, c) => {
    expect(fillInCount(c.html)).toBe(c.count);
  });
});

/** 찾기는 문서 구조와 상관없이 글자 블록만 본다: 문단·굵게·줄 나눔만 있는 작은 구조로 본다 */
const schema = new Schema({
  nodes: {
    doc: { content: 'block+' },
    paragraph: { group: 'block', content: 'inline*' },
    text: { group: 'inline' },
    hardBreak: { group: 'inline', inline: true },
  },
  marks: { strong: {} },
});

describe('findFillIns', () => {
  it('굵게를 넘어 걸친 표시도 닫는 괄호까지 한 자리로 찾고 문서의 자리를 맞게 준다', () => {
    const strong = schema.marks['strong'].create();
    const doc = schema.node('doc', null, [
      schema.node('paragraph', null, [schema.text('처리 목적')]),
      schema.node('paragraph', null, [
        schema.text('책임자: ['),
        schema.text('작성', [strong]),
        schema.text(' 필요: 성명] 끝'),
      ]),
    ]);

    const found = findFillIns(doc);

    expect(found.map((range) => [doc.textBetween(range.from, range.to), range.text])).toEqual([
      ['[작성 필요: 성명]', '[작성 필요: 성명]'],
    ]);
  });

  it('줄 나눔이 끼어도 자리가 어긋나지 않고, 닫는 괄호가 없으면 문단 끝까지다', () => {
    const doc = schema.node('doc', null, [
      schema.node('paragraph', null, [
        schema.text('가'),
        schema.node('hardBreak'),
        schema.text('[작성 필요: 전화] 나 [작성필요'),
      ]),
    ]);

    const found = findFillIns(doc);

    expect(found.map((range) => doc.textBetween(range.from, range.to))).toEqual([
      '[작성 필요: 전화]',
      '[작성필요',
    ]);
  });
});
