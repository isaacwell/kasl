import {
  type CSSProperties,
  type FocusEvent,
  type KeyboardEvent,
  type ReactNode,
  type Ref,
  type RefObject,
  useCallback,
  useId,
  useImperativeHandle,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useActiveDescendant } from './a11y/active-descendant.ts';
import { listMoveOf, moveListIndex, useTypeahead } from './a11y/keys.ts';
import { type ListOption, type OptionClassNames, OptionList } from './a11y/options.tsx';
import { type PopupSide, useAnchoredPosition, useDismiss } from './a11y/popup.ts';
import { useControllableState } from './state.ts';

export interface SelectComboboxOptions {
  options: readonly ListOption[];
  /** 지금 고른 값. 선택지에 없으면(null 등) 고른 것이 없다 */
  value: string | null;
  /** 선택지를 골랐을 때. 같은 값을 다시 골라도 부른다(부르는 쪽이 비교한다) */
  onSelect: (value: string) => void;
  /** 초점을 받는 칸(`role="combobox"`). 목록은 이 요소 아래에 이 요소의 폭 이상으로 놓인다 */
  comboboxRef: RefObject<HTMLElement | null>;
  /** 칸과 목록을 함께 품는 요소. 이 밖을 누르거나 초점이 이 밖으로 나가면 고르지 않고 닫는다 */
  rootRef: RefObject<HTMLElement | null>;
  /** 쓸 수 없는 칸: 초점은 받지만 열리지 않는다 */
  disabled?: boolean;
  /**
   * Tab으로 떠날 때 활성 항목을 고를지. 기본 true(APG). 고르면 초점을 다른 곳으로 옮기는 칸(편집기 도구 모음의
   * "문단 모양"은 편집 영역으로 돌아간다)은 false로 두어 Tab이 다음 칸으로 가게 한다
   */
  selectOnTab?: boolean;
}

/** 칸에 펼쳐 넣는 ARIA 속성. 칸에는 `role="combobox"`를 따로 적는다(린트가 역할을 볼 수 있게) */
export interface SelectComboboxAria {
  'aria-haspopup': 'listbox';
  'aria-expanded': boolean;
  'aria-controls': string;
  'aria-activedescendant': string | undefined;
}

/** 떠 있는 목록(`role="listbox"`)에 펼쳐 넣는 속성. 이름(`aria-labelledby`·`aria-label`)은 부르는 쪽이 준다 */
export interface SelectComboboxListboxProps {
  ref: RefObject<HTMLDivElement | null>;
  id: string;
  role: 'listbox';
  /** -1: 초점은 늘 칸에 있다. Firefox는 스크롤되는 상자를 Tab 자리로 넣으므로 빼 둔다 */
  tabIndex: -1;
  hidden: boolean;
  style: CSSProperties;
  'data-side': PopupSide;
}

export interface SelectComboboxState {
  /** 목록이 열려 있는지 */
  expanded: boolean;
  comboboxAria: SelectComboboxAria;
  /**
   * 칸의 키 처리기. 처리한 키면 true(부르는 쪽은 더 처리하지 않는다). 닫힌 상태의 좌·우 화살표는 처리하지 않으므로
   * 도구 모음 안의 칸은 그 키로 도구 사이를 옮길 수 있다
   */
  onKeyDown: (event: KeyboardEvent<HTMLElement>) => boolean;
  /** 칸을 눌렀을 때: 열려 있으면 닫고 닫혀 있으면 연다 */
  toggle: () => void;
  close: () => void;
  /** 칸의 blur 처리기: 초점이 칸과 목록 밖으로 나가면 고르지 않고 닫는다 */
  onBlur: (event: FocusEvent<HTMLElement>) => void;
  listboxProps: SelectComboboxListboxProps;
  /** 목록 안의 선택지를 그린다 */
  renderOptions: (look: { indicator?: ReactNode; classNames?: OptionClassNames }) => ReactNode;
}

/**
 * 고르기만 하는 콤보 상자의 동작 (APG "Select-Only Combobox",
 * https://www.w3.org/WAI/ARIA/apg/patterns/combobox/examples/combobox-select-only/).
 * 칸 모양을 직접 그려야 하는 곳(편집기 도구 모음)은 이 훅을, 폼의 선택 칸은 `SelectCombobox`를 쓴다.
 *
 * - 초점은 늘 칸에 있고 목록의 활성 항목은 `aria-activedescendant`로 가리킨다. 열면 고른 선택지(없으면 첫 선택지)가 활성이다.
 * - 닫힌 상태: ↓·↑·Alt+↓·Enter·Space는 열고, Home·End는 열고 처음·끝으로, 글자는 열고 그 글자로 시작하는 선택지로
 *   (type-ahead, 한글 첫소리 포함, 같은 글자를 거듭 치면 다음 선택지). 좌·우 화살표는 처리하지 않는다.
 * - 열린 상태: ↑↓·Home·End·PageUp·PageDown으로 옮기고(끝에서 이어지지 않는다), Enter·Space·Alt+↑는 고르고 닫는다.
 *   Esc는 고르지 않고 닫는다(문서에서 먼저 받아 대화상자로 퍼지지 않는다). Tab은 활성 항목을 고르고 닫은 뒤 다음 칸으로 간다.
 * - 쓸 수 없는 선택지는 활성 항목은 되지만 고를 수 없다(Enter·Space·누름이 듣지 않고 목록은 열린 채다).
 * - 포인터를 올린 선택지가 활성 항목이 된다(고르지는 않는다, 터치는 옮기지 않는다). 바깥을 누르면 고르지 않고 닫는다.
 * - 한글 입력기가 조합하는 동안의 키는 가로채지 않는다.
 */
export function useSelectCombobox({
  options,
  value,
  onSelect,
  comboboxRef,
  rootRef,
  disabled = false,
  selectOnTab = true,
}: SelectComboboxOptions): SelectComboboxState {
  const listId = useId();
  const [open, setOpen] = useState(false);
  const listRef = useRef<HTMLDivElement>(null);
  const count = options.length;
  const expanded = open && count > 0;
  const selectedIndex = options.findIndex((option) => option.value === value);
  const active = useActiveDescendant({ count });
  const { activeIndex, setActiveIndex, idOf } = active;
  const position = useAnchoredPosition(comboboxRef, listRef, { open: expanded, matchWidth: true });
  const labels = useCallback(() => options.map((option) => option.label), [options]);
  const typeahead = useTypeahead(labels);

  const close = useCallback(() => {
    setOpen(false);
    setActiveIndex(-1);
  }, [setActiveIndex]);
  const dismissRefs = useMemo(() => [rootRef], [rootRef]);
  useDismiss(dismissRefs, { enabled: expanded, onDismiss: close });

  // 목록이 자리를 잡은 뒤(높이 제한이 걸린 뒤) 활성 항목이 목록 안에서 보이게 한다. 페이지는 스크롤하지 않는다
  const maxHeight = position.style.maxHeight;
  useLayoutEffect(() => {
    const list = listRef.current;
    if (!expanded || list === null || activeIndex < 0) return;
    const item = document.getElementById(idOf(activeIndex));
    if (item === null || !list.contains(item)) return;
    const top = item.offsetTop - list.clientTop;
    if (top < list.scrollTop) list.scrollTop = top;
    else if (top + item.offsetHeight > list.scrollTop + list.clientHeight) {
      list.scrollTop = top + item.offsetHeight - list.clientHeight;
    }
    // 활성 항목이 바뀔 때의 스크롤은 useActiveDescendant가 맡는다. 여기서는 열 때와 높이가 정해질 때만
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [expanded, maxHeight]);

  const openAt = (index: number) => {
    setOpen(true);
    // 열 때의 스크롤은 위의 효과가 목록이 자리를 잡은 뒤에 맡는다(자리를 잡기 전에 스크롤하면 페이지가 움직일 수 있다)
    setActiveIndex(index, { scroll: false });
  };
  const openIndex = () => (selectedIndex >= 0 ? selectedIndex : count > 0 ? 0 : -1);

  /** 고를 수 있으면 고르고 닫는다. 쓸 수 없는 선택지면 false */
  const pick = (index: number): boolean => {
    const option = options[index];
    if (option === undefined || option.disabled === true) return false;
    close();
    onSelect(option.value);
    return true;
  };

  const onKeyDown = (event: KeyboardEvent<HTMLElement>): boolean => {
    if (disabled || event.nativeEvent.isComposing) return false;
    const stop = () => {
      event.preventDefault();
      return true;
    };
    if (!expanded) {
      if (event.key === ' ') {
        // Space 앞에 친 글자가 있으면(type-ahead 중) 글자 찾기로 넘긴다
        const typed = typeahead(event, selectedIndex);
        openAt(typed !== null && typed >= 0 ? typed : openIndex());
        return stop();
      }
      switch (event.key) {
        case 'ArrowDown':
        case 'ArrowUp':
        case 'Enter':
          openAt(openIndex());
          return stop();
        case 'Home':
          openAt(count > 0 ? 0 : -1);
          return stop();
        case 'End':
          openAt(count - 1);
          return stop();
        default: {
          const typed = typeahead(event, selectedIndex);
          if (typed === null) return false;
          openAt(typed >= 0 ? typed : openIndex());
          return stop();
        }
      }
    }
    if (event.key === ' ') {
      const typed = typeahead(event, activeIndex);
      if (typed !== null) setActiveIndex(typed);
      else pick(activeIndex);
      return stop();
    }
    if (event.key === 'Enter') {
      pick(activeIndex);
      return stop();
    }
    if (event.key === 'ArrowUp' && event.altKey) {
      if (!pick(activeIndex)) close();
      return stop();
    }
    if (event.key === 'Tab') {
      // 기본 동작(다음 칸으로)은 막지 않는다
      if (!selectOnTab || !pick(activeIndex)) close();
      return true;
    }
    const move = event.altKey ? null : listMoveOf(event.key, 'vertical', { paging: true });
    if (move !== null) {
      const next = moveListIndex(activeIndex, move, { count });
      if (next >= 0 && next !== activeIndex) setActiveIndex(next);
      return stop();
    }
    if (event.key === 'ArrowDown') return stop();
    const typed = typeahead(event, activeIndex);
    if (typed === null) return false;
    setActiveIndex(typed);
    return stop();
  };

  return {
    expanded,
    comboboxAria: {
      'aria-haspopup': 'listbox',
      'aria-expanded': expanded,
      'aria-controls': listId,
      'aria-activedescendant': expanded ? active.activeId : undefined,
    },
    onKeyDown,
    toggle: () => {
      if (expanded) close();
      else if (!disabled) openAt(openIndex());
    },
    close,
    onBlur: (event) => {
      const next = event.relatedTarget;
      if (!(next instanceof Node && rootRef.current?.contains(next) === true)) close();
    },
    listboxProps: {
      ref: listRef,
      id: listId,
      role: 'listbox',
      tabIndex: -1,
      hidden: !expanded,
      style: position.style,
      'data-side': position.side,
    },
    renderOptions: ({ indicator, classNames = {} }) => (
      <OptionList
        options={options}
        idOf={idOf}
        activeIndex={activeIndex}
        showActive={expanded}
        multiple={false}
        isSelected={(option) => option.value === value}
        indicator={indicator}
        classNames={classNames}
        onPick={(index) => {
          if (options[index]?.disabled === true) return;
          comboboxRef.current?.focus();
          pick(index);
        }}
        onPoint={(index) => {
          setActiveIndex(index, { scroll: false });
        }}
      />
    ),
  };
}

export interface SelectComboboxClassNames {
  root?: string | undefined;
  label?: string | undefined;
  /** `labelAside`가 있을 때 레이블과 그것을 함께 담는 줄 */
  labelRow?: string | undefined;
  /** 칸(`role="combobox"`). 값이 없어 안내 글자를 보이는 동안 `data-empty`가 붙는다 */
  combobox?: string | undefined;
  /** 칸 안의 값 글자 */
  value?: string | undefined;
  /** 칸 안쪽 끝의 꺾쇠(장식) */
  chevron?: string | undefined;
  listbox?: string | undefined;
  option?: string | undefined;
  /** 고른 표시(체크 표시)를 감싸는 요소 */
  indicator?: string | undefined;
}

/** 칸에 넘기는 연결 속성 (필수, 오류, 도움말·오류 문구) */
export interface SelectComboboxFieldProps {
  'aria-required'?: boolean | undefined;
  'aria-invalid'?: boolean | undefined;
  'aria-describedby'?: string | undefined;
}

export interface SelectComboboxProps {
  /** 보이는 레이블. 칸과 목록의 이름이 된다(`aria-labelledby`, KWCAG 7.3.2) */
  label: ReactNode;
  /**
   * 레이블 옆(같은 줄)에 둘 것: 보조 도움말을 여는 버튼 등. 레이블 요소 밖에 두므로 칸의 이름에 섞이지 않는다.
   * 주면 레이블과 함께 `classNames.labelRow` 줄로 감싼다
   */
  labelAside?: ReactNode;
  /** 레이블 아래, 칸 위에 둘 것: 입력 전에 읽어야 하는 도움말(공개 폼 항목의 도움말 등). 칸의 `aria-describedby`로 이어 준다 */
  beforeControl?: ReactNode;
  options: readonly ListOption[];
  /** 고른 값. 없으면 null(또는 선택지에 없는 값). 주면 밖에서 상태를 쥔다 */
  value?: string | null;
  defaultValue?: string | null;
  onChange?: (value: string) => void;
  /**
   * 고른 것이 없을 때 칸에 보이는 안내 글자("고르세요"). 레이블을 대신하지 않는다(레이블은 늘 따로 보인다, 7.3.2).
   * 고른 것을 비울 수 있어야 하는 칸은 빈 값(`''`)의 선택지를 따로 둔다
   */
  emptyText?: string;
  /** 칸의 id. 없으면 만든다 */
  id?: string;
  /** 주면 같은 이름의 숨은 입력으로 값을 폼 전송에 싣는다 */
  name?: string;
  disabled?: boolean;
  fieldProps?: SelectComboboxFieldProps;
  /** 칸 요소. 오류가 났을 때 초점을 옮길 자리다 */
  comboboxRef?: Ref<HTMLElement | null>;
  /** 꺾쇠 그림. 기본은 ⌄ 선(currentColor) */
  chevron?: ReactNode;
  /** 고른 선택지에 그릴 표시 (KWCAG 5.4.1). 기본은 ✓ 선(currentColor) */
  indicator?: ReactNode;
  classNames?: SelectComboboxClassNames;
  /** 칸 아래(바깥 상자 안)에 둘 것: 도움말·오류 문구 */
  children?: ReactNode;
}

const LINE_ICON = {
  viewBox: '0 0 24 24',
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 2,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  width: '1em',
  height: '1em',
  focusable: 'false',
  'aria-hidden': true,
} as const;

/** 기본 꺾쇠(⌄)와 고른 표시(✓). 크기는 글자 크기(`1em`)를 따르고 부르는 쪽 클래스(`size-5` 등)가 바꾼다 */
export const SELECT_CHEVRON = (
  <svg {...LINE_ICON}>
    <path d="M6 9l6 6 6-6" />
  </svg>
);
export const SELECT_CHECK = (
  <svg {...LINE_ICON}>
    <path d="M5 12.5l4.5 4.5L19 7.5" />
  </svg>
);

/**
 * 고르기만 하는 콤보 상자 (APG Select-Only Combobox): 글자를 치지 않고 목록에서 하나를 고르는 칸.
 * 브라우저 기본 `<select>` 대신 직접 그려 목록 모양을 콤보 상자·목록 상자와 같게 하고 브라우저마다 다르지 않게 한다.
 * 휴대폰에서도 운영체제의 선택 창이 아니라 화면 안의 목록이 뜬다.
 * 키보드와 포인터 규칙은 `useSelectCombobox`에 적었다.
 *
 * - 레이블은 칸과 목록의 이름이다(`aria-labelledby`). 레이블을 누르면 칸으로 초점이 간다.
 * - 칸 안에 고른 선택지의 글(없으면 `emptyText`)이 보이고 화면 낭독기는 그것을 값으로 읽는다.
 * - 필수·오류·도움말은 `fieldProps`로 칸에 잇는다(`aria-required`, `aria-invalid`, `aria-describedby`).
 * - 쓸 수 없는 칸은 `aria-disabled`이고 초점은 받는다(이유를 읽을 수 있게).
 * - 고르는 것만으로 페이지를 옮기지 않는다. 옮겨야 하면 [이동] 버튼을 따로 둔다 (KWCAG 7.2.1).
 *
 * 사람 확인(국내 화면 낭독기): 센스리더·NVDA가 레이블·"콤보 상자"·값·펼침 상태를 읽는지, 화살표로 옮길 때 선택지 이름을
 * 읽는지(가상 초점), 고른 뒤 새 값을 읽는지. 휴대폰 화면 낭독기(VoiceOver·TalkBack)로 열고 고를 수 있는지.
 */
export function SelectCombobox({
  label,
  labelAside,
  beforeControl,
  options,
  value,
  defaultValue = null,
  onChange,
  emptyText,
  id,
  name,
  disabled = false,
  fieldProps = {},
  comboboxRef,
  chevron = SELECT_CHEVRON,
  indicator = SELECT_CHECK,
  classNames = {},
  children,
}: SelectComboboxProps) {
  const baseId = useId();
  const comboboxId = id ?? `${baseId}-combobox`;
  const labelId = `${comboboxId}-label`;
  const [selected, setSelected] = useControllableState<string | null>(
    value,
    defaultValue,
    onChange as ((next: string | null) => void) | undefined,
  );
  const rootRef = useRef<HTMLDivElement>(null);
  const boxRef = useRef<HTMLDivElement | null>(null);
  useImperativeHandle<HTMLElement | null, HTMLElement | null>(
    comboboxRef,
    () => boxRef.current,
    [],
  );
  const select = useSelectCombobox({
    options,
    value: selected,
    onSelect: (next) => {
      if (next === selected) return;
      setSelected(next);
      // 기본 <select>처럼 입력 이벤트를 낸다: 폼과 대화상자가 "입력한 내용이 있다"를 이 이벤트로 안다
      boxRef.current?.dispatchEvent(new Event('input', { bubbles: true }));
    },
    comboboxRef: boxRef,
    rootRef,
    disabled,
  });
  const selectedLabel = options.find((option) => option.value === selected)?.label;
  const text = selectedLabel ?? emptyText ?? '';
  const labelElement = (
    // 기본 <select>의 레이블처럼 누르면 칸으로 초점이 간다. 키보드는 칸에 바로 온다
    // eslint-disable-next-line jsx-a11y/click-events-have-key-events, jsx-a11y/no-static-element-interactions
    <div
      id={labelId}
      className={classNames.label}
      onClick={() => {
        boxRef.current?.focus();
      }}
    >
      {label}
    </div>
  );

  return (
    <div ref={rootRef} className={classNames.root}>
      {labelAside === undefined || labelAside === null ? (
        labelElement
      ) : (
        <div className={classNames.labelRow}>
          {labelElement}
          {labelAside}
        </div>
      )}
      {beforeControl}
      <div
        ref={boxRef}
        role="combobox"
        aria-haspopup="listbox"
        aria-expanded={select.comboboxAria['aria-expanded']}
        aria-controls={select.comboboxAria['aria-controls']}
        aria-activedescendant={select.comboboxAria['aria-activedescendant']}
        id={comboboxId}
        tabIndex={0}
        aria-labelledby={labelId}
        aria-required={fieldProps['aria-required']}
        aria-invalid={fieldProps['aria-invalid']}
        aria-describedby={fieldProps['aria-describedby']}
        aria-disabled={disabled ? true : undefined}
        data-empty={selectedLabel === undefined ? '' : undefined}
        className={classNames.combobox}
        onKeyDown={(event) => {
          select.onKeyDown(event);
        }}
        onClick={select.toggle}
        onBlur={select.onBlur}
      >
        <span className={classNames.value}>{text}</span>
        <span aria-hidden="true" className={classNames.chevron}>
          {chevron}
        </span>
      </div>
      {/* 목록의 이름은 열려 있을 때만 잇는다: 닫힌 목록은 접근성 트리에 없고, 레이블로 칸을 찾을 때 칸 하나만 맞게 한다 */}
      <div
        {...select.listboxProps}
        aria-labelledby={select.expanded ? labelId : undefined}
        className={classNames.listbox}
      >
        {select.renderOptions({
          indicator,
          classNames: {
            ...(classNames.option === undefined ? {} : { option: classNames.option }),
            ...(classNames.indicator === undefined ? {} : { indicator: classNames.indicator }),
          },
        })}
      </div>
      {name !== undefined && <input type="hidden" name={name} value={selected ?? ''} />}
      {children}
    </div>
  );
}
