import { type ReactNode, useCallback, useId, useRef, useState } from 'react';
import { useRovingTabIndex } from './a11y/focus.tsx';

export interface TabItem {
  id: string;
  label: ReactNode;
  panel: ReactNode;
  disabled?: boolean;
}

export interface TabsClassNames {
  root?: string;
  list?: string;
  tab?: string;
  panel?: string;
}

export interface TabsProps {
  /** 탭 묶음의 이름 */
  label: string;
  items: readonly TabItem[];
  /**
   * 고른 탭의 id. 주면 밖에서 상태를 쥔다. `onChange`에서 바로 바꿔야 한다: 늦게 바뀌면 그 사이 초점이 간 탭이
   * tabindex=-1이라 Tab이 패널이 아니라 이전 탭으로 간다. 주소에 묶으면 `setSearchParams(…, { flushSync: true })`로 바꾼다
   */
  value?: string;
  defaultValue?: string;
  onChange?: (id: string) => void;
  /**
   * `auto`: 화살표로 옮기면 바로 그 탭이 열린다(내용이 바로 뜰 때). `manual`: Enter·Space로 연다(내용을 불러와야 할 때).
   * 기본 `auto`
   */
  activation?: 'auto' | 'manual';
  orientation?: 'horizontal' | 'vertical';
  classNames?: TabsClassNames;
}

/**
 * 탭 (APG Tabs).
 *
 * - Tab은 고른 탭에 한 번만 멈추고, 좌·우(세로면 위·아래) 화살표와 Home·End로 탭 사이를 옮긴다.
 * - `aria-selected`, `aria-controls`, 패널의 `aria-labelledby`를 연결한다. 고른 탭에는 `data-selected`가 붙는다.
 *   고른 상태를 색만으로 보이지 않게 모양을 입힌다 (KWCAG 5.4.1).
 * - 탭을 바꿔도 초점은 탭에 남는다(같은 페이지 안의 변화).
 */
export function Tabs({
  label,
  items,
  value,
  defaultValue,
  onChange,
  activation = 'auto',
  orientation = 'horizontal',
  classNames = {},
}: TabsProps) {
  const listRef = useRef<HTMLDivElement>(null);
  const baseId = useId();
  const [inner, setInner] = useState(defaultValue ?? items.find((item) => !item.disabled)?.id);
  const selected = value ?? inner;
  const selectedIndex = Math.max(
    items.findIndex((item) => item.id === selected),
    0,
  );

  const select = useCallback(
    (index: number) => {
      const item = items[index];
      if (item === undefined || item.disabled === true) return;
      setInner(item.id);
      onChange?.(item.id);
    },
    [items, onChange],
  );

  const roving = useRovingTabIndex(listRef, {
    count: items.length,
    orientation,
    initialIndex: selectedIndex,
    isDisabled: (index) => items[index]?.disabled === true,
    ...(activation === 'auto' ? { onMove: select } : {}),
  });

  return (
    <div className={classNames.root}>
      <div
        ref={listRef}
        role="tablist"
        aria-label={label}
        aria-orientation={orientation}
        className={classNames.list}
      >
        {items.map((item, index) => {
          const isSelected = index === selectedIndex;
          const rovingProps = roving.itemProps(index);
          return (
            <button
              key={item.id}
              type="button"
              role="tab"
              id={`${baseId}-tab-${item.id}`}
              aria-selected={isSelected}
              aria-controls={`${baseId}-panel-${item.id}`}
              aria-disabled={item.disabled === true ? true : undefined}
              data-selected={isSelected ? '' : undefined}
              className={classNames.tab}
              {...rovingProps}
              // Tab은 화살표로 옮겨 다닌 자리가 아니라 고른 탭에 멈춘다
              tabIndex={isSelected ? 0 : -1}
              onClick={() => {
                select(index);
              }}
            >
              {item.label}
            </button>
          );
        })}
      </div>
      {items.map((item, index) => (
        <div
          key={item.id}
          role="tabpanel"
          id={`${baseId}-panel-${item.id}`}
          aria-labelledby={`${baseId}-tab-${item.id}`}
          hidden={index !== selectedIndex}
          // 패널에 조작 요소가 없어도 Tab으로 내용에 닿게 한다 (APG)
          // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
          tabIndex={0}
          className={classNames.panel}
        >
          {item.panel}
        </div>
      ))}
    </div>
  );
}
