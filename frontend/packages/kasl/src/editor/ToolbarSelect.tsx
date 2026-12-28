import { type KeyboardEvent, useRef } from 'react';
import { useSelectCombobox } from '../headless/SelectCombobox.tsx';
import type { useRovingTabIndex } from '../headless/a11y/focus.tsx';
import type { ListOption } from '../headless/a11y/options.tsx';
import { Tooltip } from '../ui/Tooltip.tsx';
import { CheckIcon, ChevronDownIcon } from '../ui/icons.tsx';
import {
  LISTBOX_INDICATOR_CLASS,
  LISTBOX_OPTION_CLASS,
  POPUP_LISTBOX_CLASS,
} from '../ui/options.ts';

/** 도구 모음 안의 콤보박스 하나 (문단 모양) */
export interface ToolSelect {
  kind: 'select';
  id: string;
  /** 접근 가능한 이름("문단 모양"). 목록 상자의 이름도 이것이다 */
  label: string;
  /** 툴팁 글이자 설명(`aria-describedby`): 선택지의 뜻과 단축키 */
  help: string;
  options: readonly ListOption[];
  /** 고른 값. 선택지 가운데 하나가 아니면(여러 모양이 섞인 선택 등) null이고 `emptyText`를 보인다 */
  value: string | null;
  emptyText: string;
  /** 보일 수 있는 모든 글. 가장 긴 글에 맞춰 폭을 잡아 값이 바뀌어도 도구 모음이 밀리지 않는다 */
  sizes: readonly string[];
  /** `aria-keyshortcuts` 값(여럿이면 공백으로 나눈다) */
  shortcut?: string;
  onSelect: (value: string) => void;
}

type RovingProps = ReturnType<ReturnType<typeof useRovingTabIndex>['itemProps']>;

/*
 * 모양: 입력칸과 같은 테두리(`line-input`, 바탕과 3:1)의 선택 칸에 지금 값과 ⌄. 높이는 아이콘 도구와 같다.
 * 목록은 선택 칸(`SelectField`)·콤보 상자의 목록과 같다(굵은 글자 + 바탕 + 끝의 ✓, 활성 항목은 세로 막대).
 */
export const TOOL_SELECT_CLASS =
  'rounded-control border-line-input bg-surface text-text hover:bg-surface-raised inline-flex min-h-9 cursor-pointer items-center gap-1 border ps-2 pe-1 text-sm font-medium';

/** 콤보박스의 글: 보일 수 있는 글을 모두 같은 칸에 겹쳐 두어(보이지 않게) 가장 긴 글의 폭을 잡는다 */
export function SelectFace({ text, sizes }: { text: string; sizes: readonly string[] }) {
  return (
    <span className="grid">
      {sizes.map((size) => (
        <span key={size} aria-hidden="true" className="invisible col-start-1 row-start-1">
          {size}
        </span>
      ))}
      <span data-kasl-select-value="" className="col-start-1 row-start-1">
        {text}
      </span>
    </span>
  );
}

/**
 * 도구 모음 안의 선택 전용 콤보박스 (APG "Select-Only Combobox"). 동작은 헤드리스 `useSelectCombobox`로 선택 칸(`SelectField`)과
 * 같고, 도구 모음 안이라 다음만 다르다:
 *
 * - 도구 모음의 롤링 탭인덱스 안에서 한 칸이다. 닫혀 있을 때 화살표·Home·End는 도구 모음을 옮긴다(위·아래는 줄을 옮긴다).
 *   Alt+F10으로 처음 닿는 도구가 이 칸이라, 위·아래로 목록을 열면 줄을 옮길 수 없는 것처럼 보인다. 목록은 Enter·Space·
 *   Alt+위·아래 화살표나 글자로 열고, 여는 키는 도움말에 적는다. 열린 동안 좌우 화살표는 도구 모음을 옮기지 않는다.
 * - 적용하면 `onSelect`가 부르는 쪽 일을 한다(편집 영역으로 돌아감). 그래서 Tab은 고르지 않고 닫기만 한다(다음 도구로 간다).
 * - Esc는 목록만 닫고 초점은 콤보박스에 남는다(도구 모음의 "Esc로 편집 영역에 돌아가기"로 퍼지지 않는다).
 * - 누름의 기본 동작은 막아 편집 영역의 선택이 풀리지 않게 하고 초점은 직접 옮긴다.
 * - 툴팁(이름이 아닌 도움말)은 목록이 열린 동안 띄우지 않는다.
 */
export function ToolbarSelect({ tool, roving }: { tool: ToolSelect; roving: RovingProps }) {
  const rootRef = useRef<HTMLSpanElement>(null);
  const comboRef = useRef<HTMLElement | null>(null);
  const { options } = tool;
  const select = useSelectCombobox({
    options,
    value: tool.value,
    onSelect: tool.onSelect,
    comboboxRef: comboRef,
    rootRef,
    selectOnTab: false,
  });

  const onKeyDown = (event: KeyboardEvent<HTMLElement>) => {
    const toolbarKey =
      ['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key) ||
      (['ArrowUp', 'ArrowDown'].includes(event.key) && !event.altKey);
    if (!select.expanded && toolbarKey) {
      roving.onKeyDown(event);
      return;
    }
    if (select.onKeyDown(event)) return;
    if (select.expanded) {
      // 열린 동안 좌우 화살표는 도구 모음을 옮기지 않는다
      if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') event.preventDefault();
      return;
    }
    roving.onKeyDown(event);
  };

  const text = options.find((option) => option.value === tool.value)?.label ?? tool.emptyText;
  return (
    <span ref={rootRef} className="inline-flex">
      <Tooltip content={tool.help} side="bottom" passEscape disabled={select.expanded}>
        {(tip) => (
          <span
            role="combobox"
            aria-haspopup="listbox"
            aria-expanded={select.comboboxAria['aria-expanded']}
            aria-controls={select.comboboxAria['aria-controls']}
            aria-activedescendant={select.comboboxAria['aria-activedescendant']}
            ref={(element) => {
              comboRef.current = element;
              tip.ref(element);
            }}
            data-tool={tool.id}
            tabIndex={roving.tabIndex === 0 ? 0 : -1}
            data-roving-index={roving['data-roving-index']}
            aria-label={tool.label}
            aria-describedby={tip['aria-describedby']}
            aria-keyshortcuts={tool.shortcut}
            className={TOOL_SELECT_CLASS}
            onFocus={() => {
              roving.onFocus();
              tip.onFocus();
            }}
            onBlur={(event) => {
              tip.onBlur();
              select.onBlur(event);
            }}
            onPointerEnter={tip.onPointerEnter}
            onPointerLeave={tip.onPointerLeave}
            onKeyDown={onKeyDown}
            // 편집 영역의 선택이 풀리지 않게 누름의 기본 동작은 막고 초점은 직접 옮긴다
            onMouseDown={(event) => {
              event.preventDefault();
            }}
            onClick={() => {
              comboRef.current?.focus();
              select.toggle();
            }}
          >
            <SelectFace text={text} sizes={tool.sizes} />
            <ChevronDownIcon className="size-4 shrink-0" />
          </span>
        )}
      </Tooltip>
      <div {...select.listboxProps} aria-label={tool.label} className={POPUP_LISTBOX_CLASS}>
        {select.renderOptions({
          indicator: <CheckIcon />,
          classNames: { option: LISTBOX_OPTION_CLASS, indicator: LISTBOX_INDICATOR_CLASS },
        })}
      </div>
    </span>
  );
}
