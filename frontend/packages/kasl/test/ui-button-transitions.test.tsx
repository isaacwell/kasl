// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import {
  primaryButtonClass as siteButtonClass,
  dangerButtonClass as siteDangerButtonClass,
  subtleButtonClass as siteSubtleButtonClass,
} from '../src/site-ui/parts.tsx';
import { buttonClass, IconButton } from '../src/ui/Button.tsx';

/*
 * 색 전환은 보조 버튼에만 둔다. 주·위험 버튼과 테두리 없는 아이콘 버튼에 두면 쓸 수 있게 바뀌는 순간과
 * 누름이 켜지고 꺼지는 순간에 글자색과 바탕색이 섞여 대비가 1:1 가까이 떨어진다.
 */

afterEach(cleanup);

/** `transition`으로 시작하는 토큰(변형 앞붙이 `aria-disabled:` 등을 뗀 뒤) 가운데 `transition-none`이 아닌 것 */
function colorTransitions(classes: string): string[] {
  return classes.split(/\s+/).filter((token) => {
    const utility = token.slice(token.lastIndexOf(':') + 1);
    return utility.startsWith('transition') && utility !== 'transition-none';
  });
}

describe('버튼의 색 전환', () => {
  it.each(['primary', 'danger'] as const)('%s 버튼에는 색 전환이 없다', (variant) => {
    expect(colorTransitions(buttonClass(variant))).toEqual([]);
    expect(colorTransitions(buttonClass(variant, 'sm'))).toEqual([]);
  });

  it('보조 버튼에만 transition-colors가 있다', () => {
    expect(colorTransitions(buttonClass('secondary'))).toEqual(['transition-colors']);
    expect(colorTransitions(buttonClass('secondary', 'sm'))).toEqual(['transition-colors']);
  });

  it('테두리 없는 아이콘 버튼에는 색 전환이 없다(누름이 켜지고 꺼질 때도)', () => {
    render(
      <IconButton label="굵게" aria-pressed>
        <span aria-hidden="true">B</span>
      </IconButton>,
    );
    const button = screen.getByRole('button', { name: '굵게' });
    expect(colorTransitions(button.className)).toEqual([]);
  });

  it('테두리 있는 아이콘 버튼은 그 종류의 버튼과 같다', () => {
    render(
      <>
        <IconButton label="추가" variant="primary">
          <span aria-hidden="true">+</span>
        </IconButton>
        <IconButton label="닫기" variant="secondary">
          <span aria-hidden="true">×</span>
        </IconButton>
      </>,
    );
    expect(colorTransitions(screen.getByRole('button', { name: '추가' }).className)).toEqual([]);
    expect(colorTransitions(screen.getByRole('button', { name: '닫기' }).className)).toEqual([
      'transition-colors',
    ]);
  });

  it('공개 화면의 버튼도 같은 클래스를 쓴다', () => {
    expect(colorTransitions(siteButtonClass)).toEqual([]);
    expect(colorTransitions(siteDangerButtonClass)).toEqual([]);
    expect(colorTransitions(siteSubtleButtonClass)).toEqual(['transition-colors']);
  });
});
