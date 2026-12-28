// @vitest-environment jsdom
import { act, cleanup, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { useFilterDraft } from '../src/admin/filter-draft.ts';

/*
 * 목록 필터의 입력 중인 조건. 라우터는 주소가 바뀐 화면을 전환으로 그려서, 주소가 바뀐 뒤 그 화면이 그려지기 전에 입력이 먼저 바뀔 수
 * 있다. 여기서는 그 차례(입력 → 새 주소로 그리기)를 그대로 만든다.
 */

afterEach(() => {
  cleanup();
});

type Filter = { action: string; target: string };
const EMPTY: Filter = { action: '', target: '' };
const keyOf = (filter: Filter) => `${filter.action}|${filter.target}`;

function mount(initial: Filter) {
  return renderHook(({ current }: { current: Filter }) => useFilterDraft(current, keyOf(current)), {
    initialProps: { current: initial },
  });
}

describe('useFilterDraft', () => {
  it('주소의 조건이 밖에서 바뀌면(뒤로 가기 등) 입력을 그 조건으로 맞춘다', () => {
    const view = mount({ action: '', target: '글' });
    act(() => {
      view.result.current.setDraft((current) => ({ ...current, action: 'auth.login' }));
    });
    view.rerender({ current: EMPTY });
    expect(view.result.current.draft).toEqual(EMPTY);
  });

  it('[조건 지우기]: 입력을 바로 비우고, 새 주소가 그려지기 전에 고른 것은 남긴다', () => {
    const view = mount({ action: '', target: '글' });
    act(() => {
      view.result.current.willApply(keyOf(EMPTY), EMPTY);
    });
    expect(view.result.current.draft).toEqual(EMPTY);
    // 새 주소의 화면이 그려지기 전에 작업 종류를 고른다
    act(() => {
      view.result.current.setDraft((current) => ({ ...current, action: 'auth.login' }));
    });
    view.rerender({ current: EMPTY });
    expect(view.result.current.draft).toEqual({ action: 'auth.login', target: '' });
  });

  it('[조회]로 바꾼 주소가 그려질 때 그 사이에 쓴 입력을 덮지 않는다. 그 뒤 밖에서 바뀌면 다시 맞춘다', () => {
    const view = mount(EMPTY);
    const applied = { action: 'auth.login', target: '' };
    act(() => {
      view.result.current.setDraft(applied);
    });
    act(() => {
      view.result.current.willApply(keyOf(applied));
    });
    act(() => {
      view.result.current.setDraft((current) => ({ ...current, target: '공지' }));
    });
    view.rerender({ current: applied });
    expect(view.result.current.draft).toEqual({ action: 'auth.login', target: '공지' });

    view.rerender({ current: EMPTY });
    expect(view.result.current.draft).toEqual(EMPTY);
  });
});
