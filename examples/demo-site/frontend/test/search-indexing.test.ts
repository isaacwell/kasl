import { expect, it } from 'vitest';
import site from '../src/site.ts';

// 고정 페이지는 적지 않으면 검색에 나온다. 새 페이지를 더하면 검색에 내놓을지 정해 여기에 적는다
it('사이트의 고정 페이지는 검색에 내놓을지 정해져 있다', () => {
  const fixed = (site.routes ?? []).filter((route) => route.render === 'prerender');
  const paths = (noindex: boolean) =>
    fixed.filter((route) => (route.noindex === true) === noindex).map((route) => route.path);

  expect(paths(false)).toEqual(['/', '/about', '/history', '/contact', '/seminar']);
  expect(paths(true)).toEqual(['/assistant']);
});
