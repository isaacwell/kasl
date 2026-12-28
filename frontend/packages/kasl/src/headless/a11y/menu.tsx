import {
  type KeyboardEvent,
  type ReactNode,
  type RefObject,
  useCallback,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
} from 'react';
import { focusByCode } from './focus.tsx';
import { moveListIndex, useTypeahead } from './keys.ts';
import { movesActive, usePointerPresence } from './pointer.ts';
import { type PopupAlign, type PopupSide, useAnchoredPosition } from './popup.ts';

/** 명령을 실행하는 항목 (`menuitem`) */
export interface MenuAction {
  kind?: 'action';
  id: string;
  label: string;
  onSelect: () => void;
  /** 쓸 수 없는 항목. 초점은 받고(이유를 읽을 수 있게) 실행만 되지 않는다 */
  disabled?: boolean;
}

/** 켜고 끄는 항목 (`menuitemcheckbox`) */
export interface MenuCheckboxItem {
  kind: 'checkbox';
  id: string;
  label: string;
  checked: boolean;
  onCheckedChange: (checked: boolean) => void;
  disabled?: boolean;
}

/** 여럿 중 하나를 고르는 항목 묶음 (`group` 안의 `menuitemradio`) */
export interface MenuRadioGroup {
  kind: 'radio';
  id: string;
  /** 묶음의 이름 (화면 낭독기가 읽는다) */
  label: string;
  value: string;
  onValueChange: (value: string) => void;
  options: readonly { value: string; label: string; disabled?: boolean }[];
}

/** 하위 메뉴를 여는 항목 */
export interface MenuSubmenu {
  kind: 'submenu';
  id: string;
  label: string;
  items: readonly MenuItem[];
  disabled?: boolean;
}

/** 항목 사이의 구분선 (`separator`) */
export interface MenuSeparator {
  kind: 'separator';
  id: string;
}

export type MenuItem = MenuAction | MenuCheckboxItem | MenuRadioGroup | MenuSubmenu | MenuSeparator;

export interface MenuClassNames {
  menu?: string | undefined;
  item?: string | undefined;
  group?: string | undefined;
  separator?: string | undefined;
  /** 체크 표시 자리(켠 항목·고른 항목에만 `icons.check`가 들어간다) */
  indicator?: string | undefined;
  /** 하위 메뉴 화살표 자리 */
  submenuIcon?: string | undefined;
}

export interface MenuIcons {
  check?: ReactNode;
  submenu?: ReactNode;
}

/**
 * 메뉴를 떠나는 까닭. 메뉴를 연 쪽(메뉴 버튼, 메뉴 막대, 상위 메뉴)이 받아 처리한다.
 * - `escape`: Esc. 이 메뉴만 닫고 연 항목으로 초점을 돌린다
 * - `collapse`: 하위 메뉴에서 왼쪽 화살표. 하위 메뉴만 닫는다
 * - `select`: 항목을 실행했다. 모든 메뉴를 닫고 처음 연 요소로 초점을 돌린다
 * - `tab`: Tab. 모든 메뉴를 닫는다(초점은 Tab이 옮긴다)
 * - `next`·`previous`: 하위 메뉴가 없는 항목에서 오른쪽, 첫 단 메뉴에서 왼쪽 화살표. 메뉴 막대가 옆 메뉴로 옮긴다
 */
export type MenuExitReason = 'escape' | 'collapse' | 'select' | 'tab' | 'next' | 'previous';

/** 초점을 받는 항목 하나 (라디오 묶음은 선택지마다 하나) */
interface Entry {
  key: string;
  label: string;
  disabled: boolean;
  item: Exclude<MenuItem, MenuSeparator>;
  option?: MenuRadioGroup['options'][number];
}

function entriesOf(items: readonly MenuItem[]): Entry[] {
  return items.flatMap((item): Entry[] => {
    if (item.kind === 'separator') return [];
    if (item.kind === 'radio') {
      return item.options.map((option) => ({
        key: `${item.id}:${option.value}`,
        label: option.label,
        disabled: option.disabled === true,
        item,
        option,
      }));
    }
    return [{ key: item.id, label: item.label, disabled: item.disabled === true, item }];
  });
}

export interface MenuPopupProps {
  items: readonly MenuItem[];
  id: string;
  /** 메뉴의 이름이 되는 요소(연 버튼, 메뉴 막대 항목, 상위 메뉴 항목)의 id */
  labelledBy: string;
  anchorRef: RefObject<HTMLElement | null>;
  side?: PopupSide;
  align?: PopupAlign;
  /** 열릴 때 초점을 줄 항목 */
  initialFocus: 'first' | 'last';
  onExit: (reason: MenuExitReason) => void;
  classNames: MenuClassNames;
  icons: MenuIcons;
  /** 메뉴의 단계. 0은 메뉴 버튼·메뉴 막대가 연 첫 단 */
  level?: number;
}

/**
 * 떠 있는 메뉴 하나 (APG Menu). 메뉴 버튼(`MenuButton`)과 메뉴 막대(`Menubar`)가 함께 쓰는 내부 부품이다.
 * 항목은 실제 초점을 받는다(`tabIndex=-1`, 화살표로 옮긴다). 하위 메뉴는 항목을 감싼 `role="none"` 안에 그려
 * 바깥 누름 판단(문서 안의 포함 관계)이 한 번으로 끝나게 한다.
 *
 * - 위·아래 화살표(끝에서 이어짐), Home·End, 글자(type-ahead, 한글 첫소리 포함)로 옮긴다.
 * - Enter: 항목을 실행하고 메뉴를 닫는다(하위 메뉴 항목은 하위 메뉴를 연다).
 *   Space: 체크·라디오 항목은 메뉴를 연 채로 바꾸고, 나머지는 Enter와 같다.
 * - 오른쪽 화살표: 하위 메뉴를 연다. 왼쪽 화살표·Esc: 하위 메뉴를 닫고 상위 항목으로 돌아간다.
 * - 포인터를 올린 항목이 초점을 받는다. 하위 메뉴는 올리기만으로 열거나 닫지 않는다(누르거나 오른쪽 화살표):
 *   하위 메뉴로 비스듬히 옮기는 길에 다른 항목을 지나도 닫히지 않게. 포인터가 메뉴 위에 있는 동안 메뉴에 `data-pointer`가 붙는다
 *   (키를 누르면 포인터가 다시 움직일 때까지 떨어진다). 모양은 "키보드 초점이거나 `data-pointer` 안의 초점"에 활성 표시를 그린다.
 */
export function MenuPopup({
  items,
  id,
  labelledBy,
  anchorRef,
  side = 'bottom',
  align = 'start',
  initialFocus,
  onExit,
  classNames,
  icons,
  level = 0,
}: MenuPopupProps) {
  const menuRef = useRef<HTMLDivElement>(null);
  const itemRefs = useRef<(HTMLButtonElement | null)[]>([]);
  const baseId = useId();
  const [submenu, setSubmenu] = useState<{ key: string; focus: 'first' | 'last' } | null>(null);
  const entries = entriesOf(items);
  const position = useAnchoredPosition(anchorRef, menuRef, { open: true, side, align });
  const labels = useCallback(() => entriesOf(items).map((entry) => entry.label), [items]);
  const typeahead = useTypeahead(labels);
  const presence = usePointerPresence();

  const focusAt = useCallback((index: number) => {
    const target = itemRefs.current[index];
    if (target !== null && target !== undefined) focusByCode(target);
  }, []);

  // 열리면 첫(또는 마지막) 항목으로 초점을 옮긴다. 자리를 잡기 전(`visibility: hidden`)에는 초점을 받지 못하므로 그 뒤에
  const initial = useRef<'first' | 'last' | null>(initialFocus);
  const placed = position.style.visibility !== 'hidden';
  useEffect(() => {
    if (!placed || initial.current === null) return;
    focusAt(initial.current === 'first' ? 0 : itemRefs.current.length - 1);
    initial.current = null;
  }, [focusAt, placed]);

  const openSubmenu = (entry: Entry, focus: 'first' | 'last') => {
    if (entry.item.kind !== 'submenu' || entry.disabled) return;
    setSubmenu({ key: entry.key, focus });
  };

  const activate = (index: number, via: 'enter' | 'space' | 'click') => {
    const entry = entries[index];
    if (entry === undefined || entry.disabled) return;
    const { item } = entry;
    switch (item.kind) {
      case 'submenu':
        openSubmenu(entry, 'first');
        return;
      case 'checkbox':
        item.onCheckedChange(!item.checked);
        if (via !== 'space') onExit('select');
        return;
      case 'radio':
        if (entry.option !== undefined && entry.option.value !== item.value) {
          item.onValueChange(entry.option.value);
        }
        if (via !== 'space') onExit('select');
        return;
      default:
        // 메뉴를 먼저 닫고 실행한다(실행이 대화상자를 열면 초점이 그쪽으로 가야 한다)
        onExit('select');
        item.onSelect();
    }
  };

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const index = itemRefs.current.indexOf(event.target as HTMLButtonElement);
    // 하위 메뉴에서 올라온 키는 그 메뉴가 처리했다
    if (index < 0 || event.nativeEvent.isComposing) return;
    const entry = entries[index];
    const count = entries.length;
    let handled = true;
    switch (event.key) {
      case 'ArrowDown':
        focusAt(moveListIndex(index, 'next', { count, loop: true }));
        break;
      case 'ArrowUp':
        focusAt(moveListIndex(index, 'previous', { count, loop: true }));
        break;
      case 'Home':
        focusAt(0);
        break;
      case 'End':
        focusAt(count - 1);
        break;
      case 'ArrowRight':
        if (entry?.item.kind === 'submenu' && !entry.disabled) openSubmenu(entry, 'first');
        else onExit('next');
        break;
      case 'ArrowLeft':
        onExit(level > 0 ? 'collapse' : 'previous');
        break;
      case 'Enter':
        activate(index, 'enter');
        break;
      case ' ':
        activate(index, 'space');
        break;
      case 'Escape':
        onExit('escape');
        break;
      case 'Tab':
        // 기본 동작(다음 요소로)은 그대로 둔다
        onExit('tab');
        event.stopPropagation();
        return;
      default: {
        handled = false;
        const typed = typeahead(event, index);
        if (typed !== null) {
          handled = true;
          focusAt(typed);
        }
      }
    }
    if (handled) {
      event.preventDefault();
      event.stopPropagation();
    }
  };

  const onChildExit = (entryIndex: number) => (reason: MenuExitReason) => {
    if (reason === 'escape' || reason === 'collapse') {
      setSubmenu(null);
      focusAt(entryIndex);
    } else {
      onExit(reason);
    }
  };

  const indexOf = new Map(entries.map((entry, index) => [entry.key, index]));
  const entryOf = (key: string): [Entry, number] => {
    const index = indexOf.get(key) ?? -1;
    return [entries[index] as Entry, index];
  };
  itemRefs.current.length = entries.length;

  const button = (
    [entry, index]: [Entry, number],
    role: string,
    extra: { id?: string; open?: boolean } = {},
  ) => {
    const checked =
      entry.item.kind === 'checkbox'
        ? entry.item.checked
        : entry.item.kind === 'radio'
          ? entry.option?.value === entry.item.value
          : undefined;
    const submenuItem = entry.item.kind === 'submenu';
    return (
      <button
        key={entry.key}
        ref={(element) => {
          itemRefs.current[index] = element;
        }}
        id={extra.id}
        type="button"
        role={role}
        tabIndex={-1}
        aria-checked={checked}
        aria-disabled={entry.disabled ? true : undefined}
        aria-haspopup={submenuItem ? 'menu' : undefined}
        aria-expanded={submenuItem ? extra.open === true : undefined}
        className={classNames.item}
        onClick={() => {
          activate(index, 'click');
        }}
        onPointerMove={(event) => {
          // 포인터를 올린 항목이 초점을 받는다. 스크롤하지 않고, 사용자의 활동으로 세지 않는다(포인터 움직임은 활동이 아니다)
          if (!movesActive(event) || document.activeElement === event.currentTarget) return;
          focusByCode(event.currentTarget, { preventScroll: true });
        }}
      >
        {checked !== undefined && (
          <span aria-hidden="true" className={classNames.indicator}>
            {checked ? icons.check : null}
          </span>
        )}
        <span>{entry.label}</span>
        {submenuItem && (
          <span aria-hidden="true" className={classNames.submenuIcon}>
            {icons.submenu}
          </span>
        )}
      </button>
    );
  };

  return (
    <div
      ref={menuRef}
      id={id}
      role="menu"
      aria-labelledby={labelledBy}
      tabIndex={-1}
      style={position.style}
      data-side={position.side}
      className={classNames.menu}
      {...presence.props}
      onKeyDown={onKeyDown}
    >
      {items.map((item) => {
        switch (item.kind) {
          case 'separator':
            return <div key={item.id} role="separator" className={classNames.separator} />;
          case 'radio':
            return (
              <div key={item.id} role="group" aria-label={item.label} className={classNames.group}>
                {item.options.map((option) =>
                  button(entryOf(`${item.id}:${option.value}`), 'menuitemradio'),
                )}
              </div>
            );
          case 'checkbox':
            return button(entryOf(item.id), 'menuitemcheckbox');
          case 'submenu': {
            const [entry, index] = entryOf(item.id);
            const open = submenu?.key === entry.key;
            const itemId = `${baseId}-${item.id}`;
            return (
              <SubmenuSlot
                key={item.id}
                anchorId={itemId}
                popup={
                  open
                    ? {
                        items: item.items,
                        id: `${itemId}-menu`,
                        labelledBy: itemId,
                        initialFocus: submenu.focus,
                        onExit: onChildExit(index),
                        classNames,
                        icons,
                        level: level + 1,
                      }
                    : null
                }
              >
                {button([entry, index], 'menuitem', { id: itemId, open })}
              </SubmenuSlot>
            );
          }
          default:
            return button(entryOf(item.id), 'menuitem');
        }
      })}
    </div>
  );
}

/** 하위 메뉴 항목과 그 하위 메뉴. 하위 메뉴는 항목 옆(오른쪽, 자리가 없으면 왼쪽)에 놓인다 */
function SubmenuSlot({
  anchorId,
  children,
  popup,
}: {
  /** 하위 메뉴 항목의 id. 자리를 계산할 때(효과 안에서) 찾는다 */
  anchorId: string;
  children: ReactNode;
  popup: Omit<MenuPopupProps, 'anchorRef' | 'side' | 'align'> | null;
}) {
  const anchorRef = useMemo(
    () => ({
      get current() {
        return document.getElementById(anchorId);
      },
    }),
    [anchorId],
  );
  return (
    <div role="none">
      {children}
      {popup !== null && <MenuPopup {...popup} anchorRef={anchorRef} side="right" align="start" />}
    </div>
  );
}
