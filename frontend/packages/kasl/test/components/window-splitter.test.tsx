// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { WindowSplitter as HeadlessWindowSplitter } from '../../src/headless/WindowSplitter.tsx';
import { WindowSplitter } from '../../src/ui/WindowSplitter.tsx';

/*
 * APG Window Splitter (https://www.w3.org/WAI/ARIA/apg/patterns/windowsplitter/)의 키보드 표와 역할·속성 표를 옮긴 테스트다.
 * 실제 키 입력과 끌기는 E2E(`e2e/components/window-splitter.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const separator = () => screen.getByRole('separator');
const value = () => separator().getAttribute('aria-valuenow');
const press = (key: string, init: Record<string, unknown> = {}) => {
  fireEvent.keyDown(separator(), { key, ...init });
};

describe.each([
  ['headless', HeadlessWindowSplitter],
  ['ui', WindowSplitter],
] as const)('%s WindowSplitter', (_, Component) => {
  describe('역할·속성', () => {
    it('막대는 초점을 받는 separator이고 이름, 값, 범위, 조절하는 창(aria-controls)을 갖는다', () => {
      render(<Component label="List" primary="Primary" secondary="Secondary" />);

      const bar = screen.getByRole('separator', { name: 'List' });
      expect(bar.tabIndex).toBe(0);
      expect(value()).toBe('50');
      expect(bar.getAttribute('aria-valuemin')).toBe('0');
      expect(bar.getAttribute('aria-valuemax')).toBe('100');
      expect(bar.getAttribute('aria-orientation')).toBe('vertical');
      expect(document.getElementById(bar.getAttribute('aria-controls') ?? '')?.textContent).toBe(
        'Primary',
      );
    });

    it('첫째 창에 보이는 제목이 있으면 aria-labelledby로 이름을 짓는다', () => {
      render(
        <Component
          labelledBy="pane-title"
          primary={<h3 id="pane-title">Files</h3>}
          secondary="Secondary"
        />,
      );
      expect(screen.getByRole('separator', { name: 'Files' })).toBeTruthy();
    });
  });

  describe('키보드', () => {
    it('세로 막대: 오른쪽·왼쪽 화살표가 한 칸씩 옮기고, 위·아래 화살표는 쓰지 않는다', () => {
      render(<Component label="List" step={10} primary="P" secondary="S" />);
      press('ArrowRight');
      expect(value()).toBe('60');
      press('ArrowLeft');
      press('ArrowLeft');
      expect(value()).toBe('40');
      press('ArrowUp');
      press('ArrowDown');
      expect(value()).toBe('40');
    });

    it('가로 막대: 아래 화살표는 막대를 내려 첫째(위) 창을 키우고, 위 화살표는 줄인다. 좌·우는 쓰지 않는다', () => {
      render(
        <Component label="List" orientation="horizontal" step={10} primary="P" secondary="S" />,
      );
      expect(separator().getAttribute('aria-orientation')).toBe('horizontal');
      press('ArrowDown');
      expect(value()).toBe('60');
      press('ArrowUp');
      press('ArrowUp');
      expect(value()).toBe('40');
      press('ArrowRight');
      expect(value()).toBe('40');
    });

    it('Home·End는 가장 작게·크게, PageUp·PageDown은 큰 칸이다. 범위 밖으로 나가지 않는다', () => {
      render(<Component label="List" min={10} max={90} step={5} primary="P" secondary="S" />);
      press('PageUp');
      expect(value()).toBe('70');
      press('PageUp');
      press('PageUp');
      expect(value()).toBe('90');
      press('Home');
      expect(value()).toBe('10');
      press('End');
      expect(value()).toBe('90');
      press('PageDown');
      expect(value()).toBe('70');
    });

    it('Enter는 첫째 창을 접고(가장 작게), 접혀 있으면 접기 전 자리로 되돌린다. 접힌 창은 숨긴다', () => {
      render(<Component label="List" defaultValue={35} primary="Primary" secondary="S" />);
      press('Enter');
      expect(value()).toBe('0');
      expect(screen.getByText('Primary').closest('[hidden]')).not.toBeNull();
      expect(separator().hasAttribute('data-collapsed')).toBe(true);
      press('Enter');
      expect(value()).toBe('35');
      expect(screen.getByText('Primary').closest('[hidden]')).toBeNull();
    });

    it('Home으로 접은 뒤 Enter는 Home 전의 자리로 되돌린다', () => {
      render(<Component label="List" defaultValue={45} primary="P" secondary="S" />);
      press('Home');
      expect(value()).toBe('0');
      press('Enter');
      expect(value()).toBe('45');
    });

    it('입력기 조합 중인 키는 쓰지 않는다', () => {
      render(<Component label="List" primary="P" secondary="S" />);
      press('ArrowRight', { isComposing: true });
      expect(value()).toBe('50');
    });
  });

  it('value를 주면 밖에서 상태를 쥐고 onChange로 알린다', () => {
    const onChange = vi.fn();
    function Controlled() {
      const [size, setSize] = useState(30);
      return (
        <Component
          label="List"
          value={size}
          onChange={(next) => {
            onChange(next);
            setSize(next);
          }}
          primary="P"
          secondary="S"
        />
      );
    }
    render(<Controlled />);
    expect(value()).toBe('30');
    press('ArrowRight');
    expect(onChange).toHaveBeenLastCalledWith(35);
    expect(value()).toBe('35');
  });
});

describe('ui WindowSplitter의 모양', () => {
  it('막대는 24px 폭이고 구분선과 손잡이는 kasl-splitter가 그린다 (2.5.8, 1.4.11)', () => {
    render(<WindowSplitter label="List" primary="P" secondary="S" />);
    expect(separator().className).toContain('w-6');
    expect(separator().className).toContain('kasl-splitter kasl-splitter-col');
  });
});
