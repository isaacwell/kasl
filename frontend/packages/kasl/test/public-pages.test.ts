import { describe, expect, it } from 'vitest';
import { publicPageMismatches } from '../src/testing/public-pages.ts';

/* 사이트의 기본 테스트가 쓰는 비교. 백엔드의 `RouteTable.routed`·`mismatches`와 같은 결과여야 한다 */

const server = (pattern: string) => ({ pattern, render: 'server' });
const site = (...patterns: string[]) => ({ patterns, routeRequired: true });
const core = (...patterns: string[]) => ({ patterns, routeRequired: false });

describe('publicPageMismatches: 프론트의 라우트와 백엔드가 맡는 공개 주소', () => {
  it('같으면 어긋난 점이 없다. 프리렌더 라우트에는 제공자가 있어도 없어도 된다', () => {
    const routes = [
      server('/notices'),
      server('/notices/:id'),
      { pattern: '/about', render: 'prerender' },
      { pattern: '/event', render: 'prerender' },
    ];
    expect(
      publicPageMismatches(routes, [site('/notices', '/notices/:id'), site('/event')]),
    ).toEqual([]);
  });

  it('글자가 다른 주소는 양쪽을 모두 알린다', () => {
    const problems = publicPageMismatches(
      [server('/members/notes/:id')],
      [site('/members/notes/:noteId')],
    );
    expect(problems).toHaveLength(2);
    expect(problems[0]).toContain("render: 'server' 라우트 /members/notes/:id");
    expect(problems[1]).toContain('PublicPageProvider의 주소 /members/notes/:noteId');
  });

  it('같은 라우트가 언어마다 있어도 한 번만 알린다', () => {
    expect(publicPageMismatches([server('/notices'), server('/notices')], [])).toHaveLength(1);
  });

  it('꼭 있지 않아도 되는 제공자는 라우트가 하나도 없을 때만 넘어간다', () => {
    const pages = [core('/terms', '/terms/:version')];
    expect(publicPageMismatches([], pages)).toEqual([]);
    expect(publicPageMismatches([server('/terms')], pages)).toEqual([
      '백엔드 PublicPageProvider의 주소 /terms/:version: 프론트의 라우트에 없습니다',
    ]);
  });
});
