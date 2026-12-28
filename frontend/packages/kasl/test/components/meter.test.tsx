// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { Meter } from '../../src/ui/Meter.tsx';

/*
 * APG Meter (https://www.w3.org/WAI/ARIA/apg/patterns/meter/)의 역할·속성 표. 기본 요소 `<meter>`라 키보드 규칙이 없고
 * 초점도 받지 않는다. 기본 요소로 만든 부품이라 headless가 없다.
 */

afterEach(() => {
  cleanup();
});

describe('Meter', () => {
  describe('역할·속성', () => {
    it('보이는 레이블이 이름인 기본 meter이고 값·범위·구간을 갖는다', () => {
      render(<Meter label="Storage" value={7.5} max={10} low={2} high={9} optimum={1} />);

      const meter = screen.getByRole<HTMLMeterElement>('meter', { name: 'Storage' });
      expect(meter.tagName).toBe('METER');
      expect([meter.value, meter.min, meter.max, meter.low, meter.high, meter.optimum]).toEqual([
        7.5, 0, 10, 2, 9, 1,
      ]);
    });

    it('값을 글자로 보이고 같은 글을 aria-valuetext로 읽는다. 기본은 백분율이다', () => {
      const { container, unmount } = render(<Meter label="Storage" value={75} />);
      const meter = screen.getByRole('meter', { name: 'Storage' });
      expect(meter.getAttribute('aria-valuetext')).toBe('75%');
      const shown = container.querySelector('span[aria-hidden="true"]');
      expect(shown?.textContent).toBe('75%');
      unmount();

      render(
        <Meter label="Storage" value={7.5} max={10} valueText={(v) => `${String(v)} of 10 MB`} />,
      );
      expect(screen.getByRole('meter').getAttribute('aria-valuetext')).toBe('7.5 of 10 MB');
    });

    it('meter는 화면에서만 숨기고, 직접 그린 막대는 화면 낭독기에 숨기며 값 비율만큼 채운다', () => {
      const { container } = render(<Meter label="Storage" value={7.5} max={10} />);

      expect(screen.getByRole('meter').classList.contains('sr-only')).toBe(true);
      const track = container.querySelector('.kasl-meter');
      expect(track?.getAttribute('aria-hidden')).toBe('true');
      const fill = container.querySelector<HTMLElement>('.kasl-meter-fill');
      expect(fill?.style.width).toBe('75%');
    });

    it('막대는 범위 밖의 값을 0~100%로 자른다', () => {
      const { container } = render(<Meter label="Storage" value={120} />);

      expect(container.querySelector<HTMLElement>('.kasl-meter-fill')?.style.width).toBe('100%');
    });

    it('초점을 받지 않는다 (바꿀 수 있는 값이 아니다)', () => {
      render(<Meter label="Storage" value={10} />);

      expect(screen.getByRole('meter').tabIndex).toBe(-1);
    });
  });
});
