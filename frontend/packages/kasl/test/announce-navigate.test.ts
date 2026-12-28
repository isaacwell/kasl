/// <reference types="vite/client" />
import { describe, expect, it } from 'vitest';
import { announceThenNavigate } from '../src/testing/source-checks.ts';

/**
 * 화면 낭독기에만 결과를 알리고 다른 화면으로 옮기는 곳이 없는지 본다.
 * 사이트 코드는 기본 테스트(`kaslSuites`)가 같은 검사를 한다.
 */
const sources = import.meta.glob<string>('../src/**/*.{ts,tsx}', {
  eager: true,
  query: '?raw',
  import: 'default',
});

/** 둘을 함께 써도 되는 곳: 옮기면서 알리는 도구 자신 */
const ALLOWED = new Set(['../src/site/navigation-notice.tsx']);

describe('낭독기 알림 뒤 이동', () => {
  it('같은 블록의 announce와 navigate를 잡는다', () => {
    const source = [
      'const leave = (message: string) => {',
      '  setHint(false);',
      '  announce(message);',
      "  void navigate(to('/'));",
      '};',
    ].join('\n');
    expect(announceThenNavigate(source)).toEqual([3]);
  });

  it('이동하고 나서 알리는 순서도 잡는다', () => {
    const source = "async () => {\n  await navigate('/list');\n  announce('지웠습니다');\n}";
    expect(announceThenNavigate(source)).toEqual([3]);
  });

  it('다른 블록의 이동, 주석, 옮기면서 알리는 도구는 잡지 않는다', () => {
    const source = [
      'const saved = (message: string) => {',
      '  setStatus(message);',
      '  announce(message);',
      '};',
      'const leave = (message: string) => {',
      "  void navigateWithNotice(to('/'), message);",
      "  // announce(message); navigate('/') 대신",
      '};',
      'const go = () => {',
      "  void navigate('/');",
      '};',
      'const relogin = (me: Me) => {',
      '  if (me.id !== previous) {',
      "    void navigate('/');",
      '    return;',
      '  }',
      "  announce('다시 로그인했습니다');",
      '};',
    ].join('\n');
    expect(announceThenNavigate(source)).toEqual([]);
  });

  it('KASL 화면 코드에 없다', () => {
    expect(Object.keys(sources).length).toBeGreaterThan(100);
    const found = Object.entries(sources)
      .filter(([file]) => !ALLOWED.has(file))
      .flatMap(([file, source]) => announceThenNavigate(source).map((line) => `${file}:${line}`));
    expect(found).toEqual([]);
  });
});
