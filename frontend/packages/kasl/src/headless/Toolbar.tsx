import {
  type FocusEvent,
  type KeyboardEvent,
  type ReactNode,
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { useRovingTabIndex } from './a11y/focus.tsx';
import { useControllableState } from './state.ts';

/**
 * 도구 모음의 항목으로 보는 조작 요소. 메뉴·목록 상자·대화상자처럼 도구 모음 안에 떠 있는 요소의 항목은 뺀다.
 * 항목이 이 선택자에 맞지 않으면(사이트가 직접 만든 요소) `data-kasl-toolbar-item`을 붙인다.
 */
const ITEM = [
  'button',
  'a[href]',
  'input:not([type="hidden"])',
  'select',
  '[role="button"]',
  '[role="checkbox"]',
  '[role="radio"]',
  '[role="switch"]',
  '[role="spinbutton"]',
  '[role="combobox"]',
  '[data-kasl-toolbar-item]',
].join(', ');
/** 위·아래 화살표를 스스로 쓰는 항목(목록·메뉴 열기, 값 바꾸기, 묶음 안에서 고르기). 줄 이동으로 쓰지 않는다 */
const OWN_VERTICAL =
  'input, select, [role="combobox"], [role="spinbutton"], [role="radio"], [aria-haspopup="menu"], [aria-haspopup="true"], [aria-haspopup="listbox"]';
const POPUP = '[role="menu"], [role="listbox"], [role="dialog"], [role="tooltip"], [role="grid"]';
/** 화살표·Home·End를 글자 이동에 쓰는 입력 요소. 여기서는 도구 모음 이동으로 쓰지 않는다 */
const TEXT_ENTRY =
  'input:not([type="checkbox"]):not([type="radio"]):not([type="button"]), textarea';

function toolbarItems(root: HTMLElement | null): HTMLElement[] {
  if (root === null) return [];
  return [...root.querySelectorAll<HTMLElement>(ITEM)].filter(
    (element) => element.closest(POPUP) === null && element.closest('[hidden]') === null,
  );
}

const disabledElement = (element: HTMLElement | undefined) =>
  element === undefined || element.matches(':disabled');

/** 도구 모음 이름: 보이는 제목이 있으면 그 `id`(`labelledBy`), 없으면 `label` */
export type ToolbarName =
  { label: string; labelledBy?: never } | { labelledBy: string; label?: never };

export type ToolbarProps = ToolbarName & {
  /** 기본 `horizontal`(좌·우 화살표). `vertical`이면 위·아래 화살표 */
  orientation?: 'horizontal' | 'vertical';
  children: ReactNode;
  className?: string;
};

/**
 * 도구 모음 (APG Toolbar): 토글 버튼, 메뉴 버튼, 라디오 묶음 같은 조작 요소를 한 묶음으로 둔다.
 * 본문 편집기의 도구 모음은 편집기 전용이다(이 부품을 쓰지 않는다).
 *
 * - Tab은 도구 모음에 한 번만 멈춘다(처음에는 첫 항목, 다시 오면 마지막으로 머문 항목). 안에서는 좌·우 화살표
 *   (세로면 위·아래, 끝에서 이어짐)와 Home·End로 옮긴다 (`useRovingTabIndex`). 쓸 수 없는(`disabled`) 항목은 건너뛴다.
 * - 항목은 자식 중 조작 요소를 찾아 쓴다. 메뉴 버튼처럼 안쪽 `<button>`에 props를 줄 수 없는 부품도 항목이 되도록
 *   `tabIndex`와 `data-roving-index`를 DOM에 직접 매긴다. 떠 있는 메뉴의 항목은 도구 모음 항목이 아니다.
 * - 가로 도구 모음이 좁은 화면에서 여러 줄로 보이면 위·아래 화살표는 화면에 보이는 윗줄·아랫줄의 가장 가까운 항목으로
 *   옮긴다. 메뉴 버튼(아래 화살표로 열기)과 라디오 묶음(`ToolbarRadioGroup`, 위·아래로 고르기)처럼 그 키를 스스로 쓰는
 *   항목에서는 옮기지 않는다(좌·우로 나간다). 글 입력란 안의 좌·우·Home·End는 글자 이동에 남긴다.
 * - 항목이 3개 미만이면 도구 모음으로 묶지 않는다 (APG).
 *
 * 사람 확인(국내 화면 낭독기): 도구 모음 이름과 "도구 모음"이 읽히는지, 화살표로 옮길 때 항목 이름과
 * 누름 상태(`aria-pressed`)·메뉴 있음·라디오 선택 상태가 읽히는지, 가상 커서로 모든 항목에 닿는지.
 */
export function Toolbar(props: ToolbarProps) {
  const { orientation = 'horizontal', children, className } = props;
  const rootRef = useRef<HTMLDivElement>(null);
  const [count, setCount] = useState(0);
  const roving = useRovingTabIndex(rootRef, {
    count,
    orientation,
    rows: true,
    isDisabled: (index) => disabledElement(toolbarItems(rootRef.current)[index]),
  });
  const { activeIndex, itemProps, setActiveIndex } = roving;

  // 항목에 tabIndex·data-roving-index를 매긴다. 자식이 바뀌면(메뉴가 열리고 닫히는 등) 다시 센다
  const sync = useCallback(() => {
    const items = toolbarItems(rootRef.current);
    if (items.length !== count) setCount(items.length);
    // Tab이 멈출 항목이 쓸 수 없게 되면 쓸 수 있는 첫 항목으로 (그대로 두면 도구 모음에 Tab이 닿지 않는다)
    if (disabledElement(items[activeIndex])) {
      const usable = items.findIndex((item) => !disabledElement(item));
      if (usable >= 0 && usable !== activeIndex) setActiveIndex(usable);
    }
    items.forEach((item, index) => {
      item.setAttribute('data-roving-index', String(index));
      item.tabIndex = index === activeIndex ? 0 : -1;
    });
  }, [activeIndex, count, setActiveIndex]);

  useLayoutEffect(sync);
  useEffect(() => {
    const root = rootRef.current;
    if (root === null) return undefined;
    const observer = new MutationObserver(sync);
    observer.observe(root, { childList: true, subtree: true, attributeFilter: ['disabled'] });
    return () => {
      observer.disconnect();
    };
  }, [sync]);

  const indexOf = (target: EventTarget) =>
    target instanceof HTMLElement ? toolbarItems(rootRef.current).indexOf(target) : -1;

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.nativeEvent.isComposing || event.altKey || event.ctrlKey || event.metaKey) return;
    const index = indexOf(event.target);
    if (index < 0) return;
    if (event.target instanceof Element && event.target.matches(TEXT_ENTRY)) return;
    const vertical = event.key === 'ArrowUp' || event.key === 'ArrowDown';
    if (orientation === 'horizontal' && vertical && event.target instanceof Element) {
      if (event.defaultPrevented || event.target.matches(OWN_VERTICAL)) return;
    }
    itemProps(index).onKeyDown(event);
  };

  const onFocus = (event: FocusEvent<HTMLDivElement>) => {
    const index = indexOf(event.target);
    if (index >= 0) itemProps(index).onFocus();
  };

  return (
    <div
      ref={rootRef}
      role="toolbar"
      aria-label={props.label}
      aria-labelledby={props.labelledBy}
      aria-orientation={orientation === 'vertical' ? 'vertical' : undefined}
      className={className}
      onKeyDown={onKeyDown}
      onFocus={onFocus}
    >
      {children}
    </div>
  );
}

export interface ToolbarRadioOption {
  value: string;
  label: ReactNode;
  /** 글자가 없는 항목(아이콘)의 이름 */
  'aria-label'?: string;
}

export interface ToolbarRadioGroupProps {
  /** 라디오 묶음의 이름 */
  label: string;
  options: readonly ToolbarRadioOption[];
  value?: string;
  defaultValue?: string;
  onChange?: (value: string) => void;
  className?: string;
  /** 라디오 하나. 고른 상태는 `aria-checked`로 모양을 입힌다 */
  radioClassName?: string;
}

/**
 * 도구 모음 안의 라디오 묶음 (APG Toolbar 예제의 "글 정렬"). 항목은 도구 모음의 좌·우 화살표 차례에 들어가고,
 * 위·아래 화살표는 묶음 안에서 옮기며 바로 고른다(끝에서 이어짐). Enter·Space와 누름도 고른다.
 * 도구 모음 밖에서는 기본 라디오 묶음(`RadioGroupField`)을 쓴다.
 */
export function ToolbarRadioGroup({
  label,
  options,
  value,
  defaultValue,
  onChange,
  className,
  radioClassName,
}: ToolbarRadioGroupProps) {
  const [checked, setChecked] = useControllableState(
    value,
    defaultValue ?? options[0]?.value ?? '',
    onChange,
  );
  const groupRef = useRef<HTMLDivElement>(null);

  const onKeyDown = (event: KeyboardEvent<HTMLButtonElement>, index: number) => {
    if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
    if (event.nativeEvent.isComposing || event.altKey || event.ctrlKey || event.metaKey) return;
    event.preventDefault();
    const next = (index + (event.key === 'ArrowDown' ? 1 : -1) + options.length) % options.length;
    const option = options[next];
    if (option === undefined) return;
    setChecked(option.value);
    groupRef.current?.querySelectorAll<HTMLElement>('[role="radio"]')[next]?.focus();
  };

  return (
    <div ref={groupRef} role="radiogroup" aria-label={label} className={className}>
      {options.map((option, index) => (
        <button
          key={option.value}
          type="button"
          role="radio"
          aria-checked={option.value === checked}
          aria-label={option['aria-label']}
          className={radioClassName}
          onClick={() => {
            setChecked(option.value);
          }}
          onKeyDown={(event) => {
            onKeyDown(event, index);
          }}
        >
          {option.label}
        </button>
      ))}
    </div>
  );
}
