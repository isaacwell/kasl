import type { MouseEvent, ReactNode } from 'react';
import { movesActive } from './pointer.ts';

/** 목록 상자(Listbox)와 자동 완성 목록(Combobox)의 선택지 하나 */
export interface ListOption {
  value: string;
  /** 보이는 글. 글자로 찾기(type-ahead)와 입력란에 넣는 값도 이것이다 */
  label: string;
  /** 쓸 수 없는 선택지. 활성 항목은 될 수 있고(이유를 읽을 수 있게) 고를 수만 없다 */
  disabled?: boolean;
}

export interface OptionClassNames {
  option?: string;
  /** 고른 표시(체크 표시)를 감싸는 요소 */
  indicator?: string;
}

interface OptionListProps {
  options: readonly ListOption[];
  idOf: (index: number) => string;
  activeIndex: number;
  /** 활성 항목의 모양(`data-active`)을 그릴지. 초점이 묶음 밖에 있으면 그리지 않는다 */
  showActive: boolean;
  isSelected: (option: ListOption) => boolean;
  /** 다중 선택이면 모든 선택지에 `aria-selected`를 true/false로 둔다 */
  multiple: boolean;
  onPick: (index: number, event: MouseEvent) => void;
  /**
   * 포인터가 활성 항목이 아닌 선택지 위에서 움직였을 때. 부르는 쪽이 그 선택지를 활성 항목으로 삼는다(스크롤하지 않고,
   * 고르지는 않는다)
   */
  onPoint?: (index: number) => void;
  /**
   * 마우스를 올린 선택지의 요소 `id` (늘 떠 있는 목록 상자). 그 선택지에 `data-hover`를 붙인다.
   * 떠 있는 목록(콤보 상자·선택 칸)은 주지 않고 `onPoint`로 활성 항목을 옮긴다
   */
  hoveredId?: string | null;
  /** 고른 표시. 장식이라 `aria-hidden`으로 감싼다. 모양(고르지 않은 항목에서 숨기기)은 부르는 쪽이 정한다 */
  indicator?: ReactNode;
  classNames: OptionClassNames;
}

/**
 * `role="option"` 항목들을 그린다. `Listbox`, `Combobox`와 `SelectCombobox`의 떠 있는 목록이 함께 쓴다(내부 도우미).
 * 항목의 `data-value`는 선택지의 값이다(테스트가 값으로 항목을 찾는다).
 * 초점은 묶음(listbox나 입력란)에 있고 활성 항목은 `aria-activedescendant`가 가리키므로 항목은 초점을 받지 않는다.
 * 누를 때 `mousedown`의 기본 동작을 막아 초점이 입력란·목록 상자에서 빠지지 않게 한다.
 * 떠 있는 목록은 포인터를 올린 선택지가 활성 항목이 되고(`onPoint`), 따로 놓인 목록 상자는 마우스 표시만 그린다(`hoveredId`).
 */
export function OptionList({
  options,
  idOf,
  activeIndex,
  showActive,
  isSelected,
  multiple,
  onPick,
  onPoint,
  hoveredId = null,
  indicator,
  classNames,
}: OptionListProps) {
  return options.map((option, index) => {
    const selected = isSelected(option);
    const id = idOf(index);
    return (
      // 키보드는 목록을 쥔 요소(listbox, 입력란)가 aria-activedescendant로 받는다. 선택지는 누름만 받는다
      // eslint-disable-next-line jsx-a11y/click-events-have-key-events, jsx-a11y/interactive-supports-focus
      <div
        key={option.value}
        id={id}
        role="option"
        aria-selected={multiple || selected ? selected : undefined}
        aria-disabled={option.disabled === true ? true : undefined}
        data-active={showActive && index === activeIndex ? '' : undefined}
        data-hover={hoveredId !== null && hoveredId === id ? '' : undefined}
        data-selected={selected ? '' : undefined}
        data-value={option.value}
        className={classNames.option}
        onMouseDown={(event) => {
          event.preventDefault();
        }}
        onPointerMove={(event) => {
          if (index !== activeIndex && movesActive(event)) onPoint?.(index);
        }}
        onClick={(event) => {
          onPick(index, event);
        }}
      >
        {indicator !== undefined && (
          <span aria-hidden="true" className={classNames.indicator}>
            {indicator}
          </span>
        )}
        <span>{option.label}</span>
      </div>
    );
  });
}
