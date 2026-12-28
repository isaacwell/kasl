// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MenuButton } from '../../src/headless/MenuButton.tsx';
import {
  Toolbar as HeadlessToolbar,
  ToolbarRadioGroup as HeadlessToolbarRadioGroup,
} from '../../src/headless/Toolbar.tsx';
import { Toolbar, ToolbarRadioGroup } from '../../src/ui/Toolbar.tsx';

/*
 * APG Toolbar (https://www.w3.org/WAI/ARIA/apg/patterns/toolbar/)의 키보드 표와 역할·속성 표를 그대로 옮긴 테스트다.
 * 도구 모음 안의 라디오 묶음은 APG Toolbar 예제의 "글 정렬"을 따른다. 실제 키 입력은 E2E(`e2e/components/toolbar.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const button = (name: string) => screen.getByRole('button', { name });
const radio = (name: string) => screen.getByRole('radio', { name });

describe.each([
  ['headless', HeadlessToolbar, HeadlessToolbarRadioGroup],
  ['ui', Toolbar, ToolbarRadioGroup],
] as const)('%s Toolbar', (_, Bar, RadioGroup) => {
  function Sample({ vertical = false }: { vertical?: boolean }) {
    const [bold, setBold] = useState(false);
    return (
      <Bar label="Format" orientation={vertical ? 'vertical' : 'horizontal'}>
        <button
          type="button"
          aria-pressed={bold}
          onClick={() => {
            setBold(!bold);
          }}
        >
          Bold
        </button>
        <button type="button">Italic</button>
        <RadioGroup
          label="Align"
          options={[
            { value: 'left', label: 'Left' },
            { value: 'center', label: 'Center' },
            { value: 'right', label: 'Right' },
          ]}
        />
        <button type="button" disabled>
          Undo
        </button>
        <MenuButton items={[{ id: 'small', label: 'Small', onSelect: vi.fn() }]}>Size</MenuButton>
      </Bar>
    );
  }

  it('좁아서 여러 줄로 보이면 위·아래 화살표로 줄을 옮긴다. 라디오와 메뉴 버튼은 그 키를 스스로 쓴다', () => {
    render(<Sample />);
    const place = (element: HTMLElement, left: number, top: number) =>
      vi.spyOn(element, 'getBoundingClientRect').mockReturnValue(new DOMRect(left, top, 40, 40));
    // 첫 줄 Bold·Italic, 둘째 줄 Left·Center·Right, 셋째 줄 Undo(쓸 수 없음)·Size
    place(button('Bold'), 0, 0);
    place(button('Italic'), 50, 0);
    place(radio('Left'), 0, 50);
    place(radio('Center'), 50, 50);
    place(radio('Right'), 100, 50);
    place(button('Undo'), 50, 100);
    place(button('Size'), 100, 100);

    button('Italic').focus();
    fireEvent.keyDown(button('Italic'), { key: 'ArrowDown' });
    expect(document.activeElement).toBe(radio('Center'));
    // 라디오에서는 묶음 안에서 고른다
    fireEvent.keyDown(radio('Center'), { key: 'ArrowDown' });
    expect(document.activeElement).toBe(radio('Right'));
    expect(radio('Right').getAttribute('aria-checked')).toBe('true');
    // 메뉴 버튼에서는 메뉴를 연다
    button('Size').focus();
    fireEvent.keyDown(button('Size'), { key: 'ArrowDown' });
    expect(button('Size').getAttribute('aria-expanded')).toBe('true');
  });

  describe('역할·속성', () => {
    it('묶음은 이름이 있는 toolbar다. 가로가 기본이라 aria-orientation을 두지 않고, 세로면 vertical이다', () => {
      const { unmount } = render(<Sample />);
      const toolbar = screen.getByRole('toolbar', { name: 'Format' });
      expect(toolbar.hasAttribute('aria-orientation')).toBe(false);
      unmount();

      render(<Sample vertical />);
      expect(screen.getByRole('toolbar').getAttribute('aria-orientation')).toBe('vertical');
    });

    it('보이는 제목이 있으면 aria-labelledby로 이름을 짓는다', () => {
      render(
        <>
          <h3 id="tools">Tools</h3>
          <Bar labelledBy="tools">
            <button type="button">One</button>
          </Bar>
        </>,
      );
      expect(screen.getByRole('toolbar', { name: 'Tools' })).toBeTruthy();
    });

    it('라디오 묶음은 이름이 있는 radiogroup이고 고른 항목만 aria-checked=true다', () => {
      render(<Sample />);
      expect(screen.getByRole('radiogroup', { name: 'Align' })).toBeTruthy();
      expect(radio('Left').getAttribute('aria-checked')).toBe('true');
      expect(radio('Center').getAttribute('aria-checked')).toBe('false');
    });

    it('토글 버튼은 aria-pressed로 상태를 알린다', () => {
      render(<Sample />);
      fireEvent.click(button('Bold'));
      expect(button('Bold').getAttribute('aria-pressed')).toBe('true');
    });
  });

  describe('키보드', () => {
    it('Tab은 한 번만 멈춘다: 처음에는 첫 항목만 tabIndex 0이다', () => {
      render(<Sample />);
      expect(button('Bold').tabIndex).toBe(0);
      expect(button('Italic').tabIndex).toBe(-1);
      expect(radio('Left').tabIndex).toBe(-1);
      expect(button('Size').tabIndex).toBe(-1);
    });

    it('오른쪽·왼쪽 화살표는 항목 사이를 옮기고 끝에서 이어진다. 쓸 수 없는 항목은 건너뛴다', () => {
      render(<Sample />);
      button('Bold').focus();
      fireEvent.keyDown(button('Bold'), { key: 'ArrowRight' });
      expect(document.activeElement).toBe(button('Italic'));
      fireEvent.keyDown(button('Italic'), { key: 'ArrowRight' });
      expect(document.activeElement).toBe(radio('Left'));
      fireEvent.keyDown(radio('Left'), { key: 'ArrowRight' });
      expect(document.activeElement).toBe(radio('Center'));
      fireEvent.keyDown(radio('Center'), { key: 'ArrowRight' });
      fireEvent.keyDown(radio('Right'), { key: 'ArrowRight' });
      // Undo는 disabled라 건너뛴다
      expect(document.activeElement).toBe(button('Size'));
      fireEvent.keyDown(button('Size'), { key: 'ArrowRight' });
      expect(document.activeElement).toBe(button('Bold'));
      fireEvent.keyDown(button('Bold'), { key: 'ArrowLeft' });
      expect(document.activeElement).toBe(button('Size'));
    });

    it('Home·End는 첫 항목과 마지막 항목으로 간다', () => {
      render(<Sample />);
      button('Bold').focus();
      fireEvent.keyDown(button('Bold'), { key: 'End' });
      expect(document.activeElement).toBe(button('Size'));
      fireEvent.keyDown(button('Size'), { key: 'Home' });
      expect(document.activeElement).toBe(button('Bold'));
    });

    it('다시 들어오면 마지막으로 머문 항목에 Tab이 멈춘다', () => {
      render(<Sample />);
      button('Bold').focus();
      fireEvent.keyDown(button('Bold'), { key: 'ArrowRight' });
      expect(button('Italic').tabIndex).toBe(0);
      expect(button('Bold').tabIndex).toBe(-1);
    });

    it('세로 도구 모음은 위·아래 화살표로 옮기고 좌·우는 쓰지 않는다', () => {
      render(<Sample vertical />);
      button('Bold').focus();
      fireEvent.keyDown(button('Bold'), { key: 'ArrowRight' });
      expect(document.activeElement).toBe(button('Bold'));
      fireEvent.keyDown(button('Bold'), { key: 'ArrowDown' });
      expect(document.activeElement).toBe(button('Italic'));
    });

    it('라디오 묶음: 위·아래 화살표는 묶음 안에서 옮기며 고르고 끝에서 이어진다. 누르면 고른다', () => {
      render(<Sample />);
      radio('Left').focus();
      fireEvent.keyDown(radio('Left'), { key: 'ArrowDown' });
      expect(document.activeElement).toBe(radio('Center'));
      expect(radio('Center').getAttribute('aria-checked')).toBe('true');
      fireEvent.keyDown(radio('Center'), { key: 'ArrowUp' });
      fireEvent.keyDown(radio('Left'), { key: 'ArrowUp' });
      expect(document.activeElement).toBe(radio('Right'));
      expect(radio('Right').getAttribute('aria-checked')).toBe('true');
      fireEvent.click(radio('Left'));
      expect(radio('Left').getAttribute('aria-checked')).toBe('true');
    });

    it('메뉴 버튼은 도구 모음의 항목이고 아래 화살표로 메뉴를 연다. 메뉴의 항목은 도구 모음 항목이 아니다', () => {
      render(<Sample />);
      button('Size').focus();
      fireEvent.keyDown(button('Size'), { key: 'ArrowDown' });
      const item = screen.getByRole('menuitem', { name: 'Small' });
      expect(document.activeElement).toBe(item);
      expect(item.hasAttribute('data-roving-index')).toBe(false);
      fireEvent.keyDown(item, { key: 'ArrowRight' });
      expect(document.activeElement).toBe(item);
    });

    it('입력기 조합 중인 키는 가로채지 않는다', () => {
      render(<Sample />);
      button('Bold').focus();
      fireEvent.keyDown(button('Bold'), { key: 'ArrowRight', isComposing: true });
      expect(document.activeElement).toBe(button('Bold'));
    });
  });

  it('라디오 묶음의 value를 주면 밖에서 상태를 쥐고 onChange로 알린다', () => {
    const onChange = vi.fn();
    function Controlled() {
      const [value, setValue] = useState('b');
      return (
        <Bar label="Pick">
          <RadioGroup
            label="Letters"
            value={value}
            onChange={(next) => {
              onChange(next);
              setValue(next);
            }}
            options={[
              { value: 'a', label: 'A' },
              { value: 'b', label: 'B' },
            ]}
          />
          <button type="button">X</button>
          <button type="button">Y</button>
        </Bar>
      );
    }
    render(<Controlled />);
    expect(radio('B').getAttribute('aria-checked')).toBe('true');
    fireEvent.click(radio('A'));
    expect(onChange).toHaveBeenLastCalledWith('a');
    expect(radio('A').getAttribute('aria-checked')).toBe('true');
  });
});

describe('ui Toolbar의 모양', () => {
  it('고른 라디오는 색만이 아니라 굵은 글자로도 보인다 (KWCAG 5.4.1)', () => {
    render(
      <Toolbar label="Format">
        <ToolbarRadioGroup label="Align" options={[{ value: 'a', label: 'A' }]} />
      </Toolbar>,
    );
    expect(radio('A').className).toContain('aria-checked:font-bold');
    expect(radio('A').className).toContain('min-h-10');
  });
});
