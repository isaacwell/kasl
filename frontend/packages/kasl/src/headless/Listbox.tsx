import { type KeyboardEvent, type ReactNode, useCallback, useRef, useState } from 'react';
import { useActiveDescendant } from './a11y/active-descendant.ts';
import { listMoveOf, moveListIndex, useTypeahead } from './a11y/keys.ts';
import { type ListOption, OptionList } from './a11y/options.tsx';
import { usePointerHover } from './a11y/pointer.ts';
import { useControllableState } from './state.ts';

/** 포인터 아래의 선택지 요소 `id`. 쓸 수 없는 선택지는 마우스에 반응하지 않는다 */
function optionIdOf(target: Element): string | null {
  const option = target.closest('[role="option"]');
  return option === null || option.getAttribute('aria-disabled') === 'true' ? null : option.id;
}

export type { ListOption } from './a11y/options.tsx';

export interface ListboxClassNames {
  root?: string;
  option?: string;
  /** 고른 표시(`indicator`)를 감싸는 요소 */
  indicator?: string;
}

/** 하나만 고르는 목록 상자의 상태 (`value`·`defaultValue`·`onChange`) */
export interface ListboxSingleProps {
  multiple?: false;
  /** 고른 선택지의 값. 없으면 null. 주면 밖에서 상태를 쥔다 */
  value?: string | null;
  defaultValue?: string | null;
  onChange?: (value: string | null) => void;
  /**
   * 화살표·글자로 옮기면 그 선택지가 바로 골라지는지. 기본 true (APG의 단일 선택 목록 상자).
   * 고르는 것이 무거운 일(내용 불러오기)을 부르면 false로 두고 Space로 고르게 한다.
   */
  selectionFollowsFocus?: boolean;
}

/** 여러 개를 고르는 목록 상자의 상태 */
export interface ListboxMultipleProps {
  multiple: true;
  value?: readonly string[];
  defaultValue?: readonly string[];
  onChange?: (value: readonly string[]) => void;
  selectionFollowsFocus?: never;
}

export type ListboxSelectionProps = ListboxSingleProps | ListboxMultipleProps;

/** 묶음의 이름: 보이는 제목이 있으면 그 id(`labelledBy`), 없으면 `label` */
export type ListboxLabelProps =
  { label: string; labelledBy?: undefined } | { labelledBy: string; label?: undefined };

export type ListboxProps = ListboxSelectionProps &
  ListboxLabelProps & {
    options: readonly ListOption[];
    /** 도움말·오류 문구의 id */
    describedBy?: string;
    id?: string;
    /** 고른 선택지에 그릴 표시(체크 아이콘 등). 고른 상태를 색만으로 보이지 않게 한다 (KWCAG 5.4.1) */
    indicator?: ReactNode;
    classNames?: ListboxClassNames;
  };

/** 단일·다중 선택을 같은 배열 상태로 다룬다 */
function useSelection(props: ListboxSelectionProps): [readonly string[], (next: string[]) => void] {
  let controlled: readonly string[] | undefined;
  let initial: readonly string[];
  if (props.multiple === true) {
    controlled = props.value;
    initial = props.defaultValue ?? [];
  } else {
    controlled = props.value === undefined ? undefined : props.value === null ? [] : [props.value];
    initial =
      props.defaultValue === undefined || props.defaultValue === null ? [] : [props.defaultValue];
  }
  const onMultiple = props.multiple === true ? props.onChange : undefined;
  const onSingle = props.multiple === true ? undefined : props.onChange;
  const onArrayChange = useCallback(
    (next: readonly string[]) => {
      onMultiple?.(next);
      onSingle?.(next[0] ?? null);
    },
    [onMultiple, onSingle],
  );
  return useControllableState<readonly string[]>(controlled, initial, onArrayChange);
}

/**
 * 목록 상자 (APG Listbox): 선택지 목록에서 하나나 여러 개를 고른다. 초점은 목록 상자 하나에 있고
 * 활성 선택지는 `aria-activedescendant`로 가리킨다(Tab은 한 번만 멈춘다).
 *
 * 펼쳐 둘 필요가 없는 단일 선택은 `SelectField`(고르기만 하는 콤보 상자), 몇 개 안 되는 다중 선택은 체크박스 묶음이 낫다.
 * 목록 상자는 선택지를 펼쳐 둔 채 고르고, 선택지가 많아 type-ahead와 범위 선택이 필요할 때 쓴다.
 *
 * - 키보드: 위·아래 화살표, Home·End, PageUp·PageDown(10칸), 글자(type-ahead, 한글 첫소리 포함).
 *   단일 선택은 옮기면 골라지고(`selectionFollowsFocus`), 다중 선택은 Space로 고른다.
 *   다중 선택: Shift+위·아래(옮기며 고르기), Shift+Space(마지막으로 고른 것부터 여기까지), Ctrl+Shift+Home·End(여기부터 끝까지),
 *   Ctrl+A(모두 고르기, 모두 골랐으면 모두 풀기).
 * - 처음 초점을 받으면 고른 선택지(없으면 첫 선택지)가 활성 항목이 된다. 초점만으로 고르지는 않는다.
 * - 쓸 수 없는 선택지는 활성 항목은 되지만 고를 수 없다(`aria-disabled`).
 * - 마우스는 올린 선택지에 마우스 표시(`data-hover`, 쓸 수 없는 선택지는 없음)만 그린다. 활성 항목과 Tab으로 들어올 자리는
 *   누름과 키보드로만 바뀐다(늘 떠 있는 목록. 콤보 상자·선택 칸의 떠 있는 목록은 마우스를 올린 선택지가 활성이다).
 *   선택지를 누르면 그 선택지가 활성이 되고 마우스 표시를 지운다(포인터가 다시 움직이면 다시 그린다).
 * - 모양: 목록 상자에 초점이 있으면 활성 항목에 `data-active`가 붙는다. 마우스가 다른 선택지 위에 있는 동안만 떼어 둔다
 *   (표시는 늘 하나). 고른 항목에는 `data-selected`·`aria-selected`가 붙는다. 마우스로 쓰는 동안 목록 상자에
 *   `data-pointer`가 붙는다(목록 안에서 키를 누르거나, 누르거나, Tab으로 들어오면 떨어진다. 마우스가 떠나도 남는다).
 *
 * 사람 확인(국내 화면 낭독기): 목록 상자의 이름과 "다중 선택 가능"이 읽히는지, 화살표로 옮길 때 선택지 이름과
 * 선택됨 여부, 몇 번째인지(n/m)가 읽히는지, 다중 선택에서 Space로 고를 때 상태 변화가 읽히는지, 가상 커서로 선택지에 닿는지.
 */
export function Listbox(props: ListboxProps) {
  const {
    options,
    label,
    labelledBy,
    describedBy,
    id,
    indicator,
    classNames = {},
    multiple = false,
  } = props;
  const followsFocus = props.multiple !== true && props.selectionFollowsFocus !== false;
  const [selected, setSelected] = useSelection(props);
  const [focused, setFocused] = useState(false);
  const hover = usePointerHover(optionIdOf);
  const active = useActiveDescendant({ count: options.length });
  const { activeIndex, setActiveIndex } = active;
  /** Shift+Space의 범위 시작: 마지막으로 고르거나 푼 자리 */
  const anchorRef = useRef(-1);
  const labels = useCallback(() => options.map((option) => option.label), [options]);
  const typeahead = useTypeahead(labels);

  const usable = (index: number) => {
    const option = options[index];
    return option !== undefined && option.disabled !== true;
  };

  const selectOnly = (index: number) => {
    const option = options[index];
    if (option === undefined || !usable(index)) return;
    anchorRef.current = index;
    if (selected.length !== 1 || selected[0] !== option.value) setSelected([option.value]);
  };

  const toggle = (index: number) => {
    const option = options[index];
    if (option === undefined || !usable(index)) return;
    anchorRef.current = index;
    setSelected(
      selected.includes(option.value)
        ? selected.filter((value) => value !== option.value)
        : [...selected, option.value],
    );
  };

  /** `from`부터 `to`까지 쓸 수 있는 선택지를 모두 고른다(이미 고른 것은 그대로) */
  const selectRange = (from: number, to: number) => {
    const [start, end] = from <= to ? [from, to] : [to, from];
    const next = new Set(selected);
    for (let index = Math.max(start, 0); index <= end; index += 1) {
      const option = options[index];
      if (option !== undefined && usable(index)) next.add(option.value);
    }
    setSelected(options.map((option) => option.value).filter((value) => next.has(value)));
  };

  const moveTo = (index: number) => {
    if (index < 0 || index === activeIndex) return;
    setActiveIndex(index);
    if (followsFocus) selectOnly(index);
  };

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.nativeEvent.isComposing) return;
    const ctrl = event.ctrlKey || event.metaKey;
    const count = options.length;

    if (multiple && event.shiftKey && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
      event.preventDefault();
      const next = moveListIndex(activeIndex, event.key === 'ArrowDown' ? 'next' : 'previous', {
        count,
      });
      if (next !== activeIndex && next >= 0) {
        setActiveIndex(next);
        toggle(next);
      }
      return;
    }
    if (multiple && ctrl && event.shiftKey && (event.key === 'Home' || event.key === 'End')) {
      event.preventDefault();
      const edge = event.key === 'Home' ? 0 : count - 1;
      selectRange(activeIndex, edge);
      setActiveIndex(edge);
      return;
    }
    if (multiple && ctrl && !event.shiftKey && (event.key === 'a' || event.key === 'A')) {
      event.preventDefault();
      const all = options.filter((option) => option.disabled !== true).map((o) => o.value);
      setSelected(all.every((value) => selected.includes(value)) ? [] : all);
      return;
    }
    if (event.key === ' ' && !ctrl) {
      // Space 뒤에 이어 친 글자가 있으면(type-ahead 중) 글자 찾기로 넘긴다
      const typed = typeahead(event, activeIndex);
      if (typed !== null) {
        event.preventDefault();
        moveTo(typed);
        return;
      }
      event.preventDefault();
      if (activeIndex < 0) return;
      if (!multiple) selectOnly(activeIndex);
      else if (event.shiftKey && anchorRef.current >= 0)
        selectRange(anchorRef.current, activeIndex);
      else toggle(activeIndex);
      return;
    }

    const rtl = getComputedStyle(event.currentTarget).direction === 'rtl';
    const move = listMoveOf(event.key, 'vertical', { rtl, paging: true });
    if (move !== null && !ctrl) {
      event.preventDefault();
      moveTo(moveListIndex(activeIndex, move, { count }));
      return;
    }
    const typed = typeahead(event, activeIndex);
    if (typed !== null) {
      event.preventDefault();
      moveTo(typed);
    }
  };

  return (
    <div
      id={id}
      role="listbox"
      tabIndex={0}
      aria-label={label}
      aria-labelledby={labelledBy}
      aria-describedby={describedBy}
      aria-multiselectable={multiple ? true : undefined}
      aria-activedescendant={focused ? active.activeId : undefined}
      className={classNames.root}
      {...hover.props}
      onFocus={(event) => {
        if (event.target !== event.currentTarget) return;
        hover.onFocus(event);
        setFocused(true);
        if (activeIndex < 0 && options.length > 0) {
          const first = options.findIndex((option) => selected.includes(option.value));
          setActiveIndex(first >= 0 ? first : 0);
        }
      }}
      onBlur={() => {
        setFocused(false);
      }}
      onKeyDown={onKeyDown}
    >
      <OptionList
        options={options}
        idOf={active.idOf}
        activeIndex={activeIndex}
        showActive={focused && !hover.hidesActive(active.activeId)}
        hoveredId={hover.hovered}
        multiple={multiple}
        isSelected={(option) => selected.includes(option.value)}
        indicator={indicator}
        classNames={{
          ...(classNames.option === undefined ? {} : { option: classNames.option }),
          ...(classNames.indicator === undefined ? {} : { indicator: classNames.indicator }),
        }}
        onPick={(index, event) => {
          // 누른 뒤에도 키보드로 이어 갈 수 있게 초점을 목록 상자에 둔다. 초점 처리기가 정한 활성 항목을 아래에서 덮어쓴다
          event.currentTarget.closest<HTMLElement>('[role="listbox"]')?.focus();
          hover.pressed();
          setActiveIndex(index);
          if (!multiple) selectOnly(index);
          else if (event.shiftKey && anchorRef.current >= 0) selectRange(anchorRef.current, index);
          else toggle(index);
        }}
      />
    </div>
  );
}
