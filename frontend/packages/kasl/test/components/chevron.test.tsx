// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { Accordion } from '../../src/ui/Accordion.tsx';
import { expandChevronClass, GROUP_EXPAND_CHEVRON } from '../../src/ui/chevron.ts';
import { Disclosure } from '../../src/ui/Disclosure.tsx';
import { TreeView } from '../../src/ui/TreeView.tsx';
import { Treegrid } from '../../src/ui/Treegrid.tsx';

/*
 * 접고 펴는 화살표의 방향. 닫힘 ›(RTL ‹), 열림 ⌄.
 * `scale`(좌우 뒤집기)은 `rotate`보다 먼저 그려지므로 RTL의 열림을 +90°로 돌리면 ⌃(위)가 된다. RTL의 열림은 -90°여야 한다.
 * jsdom은 CSS를 그리지 않으므로 클래스를 본다. 실제 방향은 E2E(`e2e/components/*.spec.ts`의 RTL)가 아니라 이 규칙으로 지킨다.
 */

afterEach(() => {
  cleanup();
});

const classesOf = (element: Element | null | undefined) =>
  (element?.getAttribute('class') ?? '').split(/\s+/);

/** 열린 화살표의 회전: LTR은 +90°, RTL은 -90°. 방향을 가리지 않는 +90°(`rotate-90`, `group-aria-expanded:rotate-90`)는 없어야 한다 */
function expectOpenRotation(classes: readonly string[], prefix: '' | 'group-aria-expanded:') {
  expect(classes).toContain('rtl:-scale-x-100');
  expect(classes).toContain(`ltr:${prefix}rotate-90`);
  expect(classes).toContain(`rtl:${prefix}-rotate-90`);
  expect(classes).not.toContain(`${prefix}rotate-90`);
}

describe('펼침 화살표의 RTL 방향', () => {
  it('정해 둔 클래스: 아코디언·디스클로저는 버튼의 aria-expanded로, 트리는 상태로 돌린다', () => {
    expectOpenRotation(GROUP_EXPAND_CHEVRON.split(' '), 'group-aria-expanded:');
    expectOpenRotation(expandChevronClass(true).split(' '), '');
    expect(expandChevronClass(false)).not.toContain('rotate');
  });

  it('Accordion·Disclosure: 열리면 RTL에서도 아래를 가리키는 클래스를 쓴다', () => {
    render(
      <>
        <Accordion
          headingLevel={3}
          items={[{ id: 'q1', title: 'Question 1', content: 'Answer 1' }]}
        />
        <Disclosure summary="Details">Body</Disclosure>
      </>,
    );
    for (const name of ['Question 1', 'Details']) {
      const svg = screen.getByRole('button', { name }).querySelector('svg');
      expectOpenRotation(classesOf(svg), 'group-aria-expanded:');
    }
  });

  it('TreeView·Treegrid: 펼친 노드의 화살표는 LTR +90°, RTL -90°, 접힌 노드는 돌리지 않는다', () => {
    render(
      <>
        <TreeView
          label="Food"
          nodes={[
            { id: 'fruits', label: 'Fruits', children: [{ id: 'apple', label: 'Apple' }] },
            { id: 'veg', label: 'Vegetables', children: [{ id: 'carrot', label: 'Carrot' }] },
          ]}
          defaultExpanded={['fruits']}
        />
        <Treegrid
          label="Mail"
          columns={[{ id: 'subject', header: 'Subject' }]}
          rows={[
            { id: 'm1', cells: ['Meeting'], children: [{ id: 'm1-r1', cells: ['Re: Meeting'] }] },
            { id: 'm2', cells: ['Budget'], children: [{ id: 'm2-r1', cells: ['Re: Budget'] }] },
          ]}
          defaultExpanded={['m1']}
        />
      </>,
    );
    const treeItems = screen.getAllByRole('treeitem');
    const fruits = treeItems.find((element) => element.firstElementChild?.textContent === 'Fruits');
    const veg = treeItems.find(
      (element) => element.firstElementChild?.textContent === 'Vegetables',
    );
    expectOpenRotation(classesOf(fruits?.firstElementChild?.querySelector('svg')), '');
    expect(classesOf(veg?.firstElementChild?.querySelector('svg')).join(' ')).not.toContain(
      'rotate',
    );
    expectOpenRotation(
      classesOf(screen.getByRole('gridcell', { name: 'Meeting' }).querySelector('svg')),
      '',
    );
    expect(
      classesOf(screen.getByRole('gridcell', { name: 'Budget' }).querySelector('svg')).join(' '),
    ).not.toContain('rotate');
  });
});
