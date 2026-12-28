import {
  type KeyboardEvent,
  type ReactNode,
  useCallback,
  useId,
  useMemo,
  useRef,
  useState,
} from 'react';
import { focusByCode, useRovingTabIndex } from './a11y/focus.tsx';
import { moveListIndex, useTypeahead } from './a11y/keys.ts';
import {
  type MenuAction,
  type MenuClassNames,
  type MenuExitReason,
  type MenuIcons,
  type MenuSubmenu,
  MenuPopup,
} from './a11y/menu.tsx';
import { useDismiss } from './a11y/popup.ts';

/** 메뉴 막대의 항목: 메뉴를 여는 항목이나 바로 실행하는 항목 */
export type MenubarItem = MenuSubmenu | MenuAction;

export interface MenubarClassNames extends MenuClassNames {
  root?: string;
  /** 메뉴 막대의 항목(버튼) */
  barItem?: string;
}

/** 메뉴 막대의 이름: 보이는 제목이 있으면 그 id(`labelledBy`), 없으면 `label` */
export type MenubarLabelProps =
  { label: string; labelledBy?: undefined } | { labelledBy: string; label?: undefined };

export type MenubarProps = MenubarLabelProps & {
  items: readonly MenubarItem[];
  classNames?: MenubarClassNames;
  /** 체크 표시, 하위 메뉴 화살표. `barSubmenu`는 메뉴 막대 항목 옆의 아래 화살표 */
  icons?: MenuIcons & { barSubmenu?: ReactNode };
};

/**
 * 메뉴 막대 (APG Menu and Menubar): 웹 응용 화면의 명령 메뉴(파일·편집·보기처럼). 메뉴마다 실행 항목, 체크 항목(`menuitemcheckbox`),
 * 라디오 항목(`menuitemradio`), 하위 메뉴를 둔다.
 *
 * **사이트의 주 메뉴(페이지 이동)에는 쓰지 않는다.** 메뉴 역할은 화면 낭독기가 응용 프로그램 메뉴로 다뤄 링크 목록·가상 커서 탐색이
 * 달라진다. 주 메뉴는 디스클로저 내비게이션 `NavMenu`를 쓴다.
 *
 * - 메뉴 막대: Tab은 한 번만 멈춘다(roving tabindex). 좌·우 화살표(끝에서 이어짐), Home·End, 글자(type-ahead)로 옮긴다.
 *   아래 화살표·Enter·Space는 메뉴를 열고 첫 항목으로, 위 화살표는 마지막 항목으로 간다.
 * - 메뉴: 위·아래 화살표, Home·End, 글자, Enter(실행하고 닫는다), Space(체크·라디오는 연 채로 바꾼다), Esc(닫고 막대 항목으로),
 *   오른쪽 화살표(하위 메뉴를 열거나, 하위 메뉴가 없으면 다음 막대 항목의 메뉴로), 왼쪽 화살표(하위 메뉴를 닫거나 이전 막대 항목의 메뉴로).
 *   Tab은 메뉴를 모두 닫고 메뉴 막대 다음 요소로 간다. 바깥을 누르면 닫힌다.
 * - 메뉴는 포인터를 올리는 것만으로 열리지 않는다(누르거나 키로 연다). 저절로 닫히지 않는다.
 *
 * 사람 확인(국내 화면 낭독기): "메뉴 막대"와 이름이 읽히는지, 막대 항목의 펼침 상태, 메뉴 항목의 "n/m"과 체크 상태,
 * 하위 메뉴가 있다는 것이 읽히는지, 메뉴를 닫으면 막대 항목으로 돌아온 것이 읽히는지.
 */
export function Menubar({ label, labelledBy, items, classNames = {}, icons = {} }: MenubarProps) {
  const rootRef = useRef<HTMLDivElement>(null);
  // 메뉴를 놓을 기준이 되는 막대 항목들. 같은 객체를 계속 써야 자리 계산이 렌더마다 다시 돌지 않는다
  const itemRefs = useMemo(
    () => items.map((): { current: HTMLButtonElement | null } => ({ current: null })),
    [items],
  );
  const baseId = useId();
  const [open, setOpen] = useState<{ index: number; focus: 'first' | 'last' } | null>(null);
  const roving = useRovingTabIndex(rootRef, { count: items.length, orientation: 'horizontal' });
  const labels = useCallback(() => items.map((item) => item.label), [items]);
  const typeahead = useTypeahead(labels);
  const { barItem, root, ...menuClassNames } = classNames;
  const { barSubmenu, ...menuIcons } = icons;

  const close = useCallback(() => {
    setOpen(null);
  }, []);
  const refs = useMemo(() => [rootRef], []);
  useDismiss(refs, { enabled: open !== null, onDismiss: close, escape: false });

  const focusItem = (index: number) => {
    const element = itemRefs[index]?.current;
    if (element !== null && element !== undefined) focusByCode(element);
  };

  const openMenu = (index: number, focus: 'first' | 'last') => {
    const item = items[index];
    if (item?.kind !== 'submenu' || item.disabled === true) return;
    setOpen({ index, focus });
  };

  const onExit = (index: number) => (reason: MenuExitReason) => {
    if (reason === 'next' || reason === 'previous') {
      const target = moveListIndex(index, reason, { count: items.length, loop: true });
      focusItem(target);
      const item = items[target];
      if (item?.kind === 'submenu' && item.disabled !== true)
        setOpen({ index: target, focus: 'first' });
      else setOpen(null);
      return;
    }
    // Tab이어도 막대 항목으로 먼저 옮긴다: 다음 Tab이 메뉴 막대 다음 요소로 간다
    focusItem(index);
    setOpen(null);
  };

  const onItemKeyDown = (index: number) => (event: KeyboardEvent<HTMLButtonElement>) => {
    if (event.nativeEvent.isComposing) return;
    const item = items[index];
    const submenu = item?.kind === 'submenu';
    if (submenu && (event.key === 'ArrowDown' || event.key === 'Enter' || event.key === ' ')) {
      event.preventDefault();
      openMenu(index, 'first');
      return;
    }
    if (submenu && event.key === 'ArrowUp') {
      event.preventDefault();
      openMenu(index, 'last');
      return;
    }
    if (event.key.length === 1 && event.key !== ' ') {
      const typed = typeahead(event, index);
      if (typed !== null) {
        event.preventDefault();
        focusItem(typed);
        return;
      }
    }
    roving.itemProps(index).onKeyDown(event);
  };

  return (
    <div
      ref={rootRef}
      role="menubar"
      aria-label={label}
      aria-labelledby={labelledBy}
      className={root}
    >
      {items.map((item, index) => {
        const props = roving.itemProps(index);
        const itemId = `${baseId}-${item.id}`;
        const menuId = `${itemId}-menu`;
        const expanded = open?.index === index;
        const submenu = item.kind === 'submenu';
        return (
          <div key={item.id} role="none">
            <button
              ref={(element) => {
                const ref = itemRefs[index];
                if (ref !== undefined) ref.current = element;
              }}
              id={itemId}
              type="button"
              role="menuitem"
              tabIndex={props.tabIndex}
              data-roving-index={props['data-roving-index']}
              aria-haspopup={submenu ? 'menu' : undefined}
              aria-expanded={submenu ? expanded : undefined}
              aria-controls={expanded ? menuId : undefined}
              aria-disabled={item.disabled === true ? true : undefined}
              className={barItem}
              onFocus={props.onFocus}
              onKeyDown={onItemKeyDown(index)}
              onClick={() => {
                if (item.disabled === true) return;
                if (item.kind === 'submenu') {
                  if (expanded) setOpen(null);
                  else openMenu(index, 'first');
                } else {
                  setOpen(null);
                  item.onSelect();
                }
              }}
            >
              <span>{item.label}</span>
              {submenu && barSubmenu !== undefined && (
                <span aria-hidden="true" className={menuClassNames.submenuIcon}>
                  {barSubmenu}
                </span>
              )}
            </button>
            {expanded && item.kind === 'submenu' && (
              <MenuPopup
                items={item.items}
                id={menuId}
                labelledBy={itemId}
                anchorRef={itemRefs[index] ?? { current: null }}
                side="bottom"
                initialFocus={open.focus}
                onExit={onExit(index)}
                classNames={menuClassNames}
                icons={menuIcons}
              />
            )}
          </div>
        );
      })}
    </div>
  );
}
