// @vitest-environment jsdom
/**
 * 공개 처리방침의 자동 목차를 가짜 서버가 백엔드와 같게 만드는지. 사례 표 `fixtures/policy-contents.json`은
 * 백엔드의 `PolicyContentsTest`(kasl-core, `PolicyContents.withContents`)도 읽는다: 규칙을 바꾸면 두 쪽을 함께 고친다.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { contentsIdOf, withContents } from '../styleguide/fake-policy-contents.ts';

interface ContentsCase {
  readonly name: string;
  readonly html: string;
  readonly toc: readonly { id: string; text: string; depth: number }[] | null;
  readonly headingIds: readonly (string | null)[];
  readonly navIndex: number | null;
}

const { label, cases } = JSON.parse(
  readFileSync(path.join(import.meta.dirname, 'fixtures/policy-contents.json'), 'utf8'),
) as { label: string; cases: readonly ContentsCase[] };

function parse(html: string): HTMLElement {
  const root = document.createElement('div');
  root.innerHTML = html;
  return root;
}

describe('withContents: 공유 사례 표', () => {
  it.each(cases.map((c) => [c.name, c] as const))('%s', (_, c) => {
    const html = withContents(c.html, label);
    const root = parse(html);

    const toc = [...root.querySelectorAll('nav[data-kasl-toc] a')].map((link) => {
      let depth = 0;
      for (
        let node = link.parentElement;
        node !== null && node !== root;
        node = node.parentElement
      ) {
        if (node.tagName === 'OL') depth++;
      }
      return { id: (link.getAttribute('href') ?? '').slice(1), text: link.textContent, depth };
    });
    expect(toc).toEqual(c.toc ?? []);
    expect(
      [...root.querySelectorAll('h2, h3')].map((heading) => heading.getAttribute('id')),
    ).toEqual(c.headingIds);
    if (c.navIndex === null) {
      expect(html).toBe(c.html);
    } else {
      const nav = root.children[c.navIndex];
      expect(nav?.tagName).toBe('NAV');
      expect(nav?.getAttribute('aria-labelledby')).toBe('kasl-toc-label');
      expect(nav?.querySelector('details[open] > summary#kasl-toc-label')?.textContent).toBe(label);
    }
  });
});

describe('contentsIdOf', () => {
  it('자른 자리에서 서로게이트 쌍이 갈리지 않는다(코드 포인트로 센다)', () => {
    const slug = contentsIdOf('𝐀'.repeat(45), 1).slice('sec-'.length);
    expect(Array.from(slug)).toHaveLength(40);
  });
});
