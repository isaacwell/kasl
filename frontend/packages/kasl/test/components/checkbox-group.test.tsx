// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { CheckboxGroup } from '../../src/ui/CheckboxGroup.tsx';

/*
 * APG Checkbox (Mixed-State) (https://www.w3.org/WAI/ARIA/apg/patterns/checkbox/examples/checkbox-mixed/)의
 * 키보드 표와 역할·속성 표. 기본 요소 체크박스라 Space는 브라우저가 누름으로 바꾼다(여기서는 누름, 실제 키는 E2E).
 * 기본 요소로 만든 부품이라 headless가 없다.
 */

afterEach(() => {
  cleanup();
});

const options = [
  { value: 'lettuce', label: 'Lettuce' },
  { value: 'tomato', label: 'Tomato' },
  { value: 'mustard', label: 'Mustard' },
];

const parent = () => screen.getByRole<HTMLInputElement>('checkbox', { name: 'All condiments' });
const child = (name: string) => screen.getByRole<HTMLInputElement>('checkbox', { name });
const checked = () =>
  ['Lettuce', 'Tomato', 'Mustard'].filter((name) => child(name).checked).join(',');

describe('CheckboxGroup', () => {
  describe('역할·속성', () => {
    it('묶음은 보이는 제목을 이름으로 한 group이고, 부모와 자식은 모두 기본 체크박스다', () => {
      render(<CheckboxGroup label="Condiments" allLabel="All condiments" options={options} />);

      const group = screen.getByRole('group', { name: 'Condiments' });
      expect(group.querySelectorAll('input[type="checkbox"]')).toHaveLength(4);
    });

    it('부모는 aria-controls로 자식들을 가리킨다', () => {
      render(<CheckboxGroup label="Condiments" allLabel="All condiments" options={options} />);

      const ids = parent().getAttribute('aria-controls')!.split(' ');
      expect(ids.map((id) => document.getElementById(id))).toEqual([
        child('Lettuce'),
        child('Tomato'),
        child('Mustard'),
      ]);
    });

    it('자식이 일부만 골라지면 부모는 indeterminate(mixed), 모두면 checked, 없으면 둘 다 아니다', () => {
      render(
        <CheckboxGroup
          label="Condiments"
          allLabel="All condiments"
          options={options}
          defaultValue={['tomato']}
        />,
      );
      expect(parent().indeterminate).toBe(true);
      expect(parent().checked).toBe(false);

      fireEvent.click(child('Lettuce'));
      fireEvent.click(child('Mustard'));
      expect(parent().indeterminate).toBe(false);
      expect(parent().checked).toBe(true);

      for (const name of ['Lettuce', 'Tomato', 'Mustard']) fireEvent.click(child(name));
      expect(parent().indeterminate).toBe(false);
      expect(parent().checked).toBe(false);
    });

    it('도움말은 묶음의 설명이고 오류는 초점을 받는 부모 체크박스에서만 읽히며, 필수는 글자로 보인다', () => {
      render(
        <CheckboxGroup
          label="Condiments"
          allLabel="All condiments"
          options={options}
          required
          help="Pick any."
          error="Pick at least one."
        />,
      );

      const group = screen.getByRole('group', { name: /^Condiments/ });
      expect(document.getElementById(group.getAttribute('aria-labelledby')!)?.textContent).toBe(
        'Condiments (필수)',
      );
      const described = group
        .getAttribute('aria-describedby')!
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent);
      expect(described).toEqual(['Pick any.']);
      expect(group.hasAttribute('aria-invalid')).toBe(false);

      const [all, ...children] = screen.getAllByRole('checkbox');
      expect(all!.getAttribute('aria-invalid')).toBe('true');
      expect(document.getElementById(all!.getAttribute('aria-describedby')!)?.textContent).toBe(
        'Pick at least one.',
      );
      // 나머지는 모양만 오류다: 항목마다 같은 오류를 되풀이해 읽지 않는다
      expect(children).toHaveLength(3);
      for (const checkbox of children) {
        expect(checkbox.hasAttribute('aria-invalid')).toBe(false);
        expect(checkbox.hasAttribute('aria-describedby')).toBe(false);
        expect(checkbox.hasAttribute('data-invalid')).toBe(true);
      }
    });
  });

  describe('키보드 (Space = 누름)', () => {
    it('부모: 일부 → 모두 → 없음 → 전에 고른 일부로 돈다', () => {
      render(
        <CheckboxGroup
          label="Condiments"
          allLabel="All condiments"
          options={options}
          defaultValue={['tomato']}
        />,
      );

      fireEvent.click(parent());
      expect(checked()).toBe('Lettuce,Tomato,Mustard');
      fireEvent.click(parent());
      expect(checked()).toBe('');
      fireEvent.click(parent());
      expect(checked()).toBe('Tomato');
      expect(parent().indeterminate).toBe(true);
    });

    it('전에 고른 일부가 없으면 부모는 모두 ↔ 없음이다', () => {
      render(<CheckboxGroup label="Condiments" allLabel="All condiments" options={options} />);

      fireEvent.click(parent());
      expect(checked()).toBe('Lettuce,Tomato,Mustard');
      fireEvent.click(parent());
      expect(checked()).toBe('');
      fireEvent.click(parent());
      expect(checked()).toBe('Lettuce,Tomato,Mustard');
    });

    it('자식: 누를 때마다 그 체크박스만 바꾼다', () => {
      render(<CheckboxGroup label="Condiments" allLabel="All condiments" options={options} />);

      fireEvent.click(child('Tomato'));
      expect(checked()).toBe('Tomato');
      fireEvent.click(child('Tomato'));
      expect(checked()).toBe('');
    });
  });

  describe('상태', () => {
    it('쓸 수 없는 자식은 부모가 바꾸지 않는다', () => {
      render(
        <CheckboxGroup
          label="Condiments"
          allLabel="All condiments"
          options={[...options.slice(0, 2), { value: 'mustard', label: 'Mustard', disabled: true }]}
        />,
      );

      fireEvent.click(parent());
      expect(checked()).toBe('Lettuce,Tomato');
      expect(parent().checked).toBe(true);
    });

    it('value를 주면 밖에서 상태를 쥐고 onChange로 바뀔 값을 알린다', () => {
      const onChange = vi.fn();
      function Controlled() {
        const [value, setValue] = useState<readonly string[]>(['lettuce']);
        return (
          <CheckboxGroup
            label="Condiments"
            allLabel="All condiments"
            options={options}
            value={value}
            onChange={(next) => {
              onChange(next);
              setValue(next);
            }}
          />
        );
      }
      render(<Controlled />);

      fireEvent.click(child('Mustard'));
      expect(onChange).toHaveBeenLastCalledWith(['lettuce', 'mustard']);
      fireEvent.click(parent());
      expect(onChange).toHaveBeenLastCalledWith(['lettuce', 'tomato', 'mustard']);
    });
  });
});
