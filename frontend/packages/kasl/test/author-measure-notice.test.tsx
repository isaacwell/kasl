// @vitest-environment jsdom
import { cleanup, render } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { type AuthorMeasure, AuthorMeasureNotice } from '../src/moderation/index.ts';

afterEach(cleanup);

function shown(measure: AuthorMeasure): string {
  return render(<AuthorMeasureNotice measure={measure} />).container.textContent;
}

describe('게시자에게 표시하는 조치 안내', () => {
  it('임시조치는 끝나는 때를 "까지"와 함께 글자로 적는다', () => {
    expect(
      shown({ state: 'TEMPORARY_BLOCK', until: '2026-04-13T00:00:00Z', factOnly: false }),
    ).toContain('2026. 4. 13. 오전 9:00까지 다른 사람에게 표시되지 않습니다');
  });

  it('사실만 알리는 조치이면 응답에 기한과 근거가 있어도 숨김 처리된 사실만 적는다', () => {
    const text = shown({
      state: 'TEMPORARY_BLOCK',
      startedAt: '2026-04-06T00:00:00Z',
      until: '2026-04-13T00:00:00Z',
      factOnly: true,
      legalBasis: 'KCC_ORDER',
    });
    expect(text).toBe('이 게시물은 2026. 4. 6.에 숨김 처리되어 다른 사람에게 표시되지 않습니다.');
  });

  it('법적 요청이면 근거별 안내를 적는다', () => {
    expect(shown({ state: 'BLOCK', factOnly: false, legalBasis: 'KCC_ORDER' })).toContain(
      '방송미디어통신위원회의 명령으로 숨김 처리된 게시물입니다',
    );
  });

  it('삭제와 해제는 처리한 날을 적는다', () => {
    const endedAt = '2026-04-07T00:00:00Z';
    expect(shown({ state: 'REMOVED', endedAt, factOnly: false })).toContain(
      '2026. 4. 7.에 사이트 운영자가 삭제했습니다',
    );
    cleanup();
    expect(shown({ state: 'RELEASED', endedAt, factOnly: false })).toContain(
      '2026. 4. 7.에 해제되었습니다',
    );
  });
});
