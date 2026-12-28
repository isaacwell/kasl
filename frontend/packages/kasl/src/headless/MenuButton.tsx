import {
  type KeyboardEvent,
  type ReactNode,
  useCallback,
  useId,
  useMemo,
  useRef,
  useState,
} from 'react';
import { focusByCode } from './a11y/focus.tsx';
import {
  type MenuClassNames,
  type MenuExitReason,
  type MenuIcons,
  type MenuItem,
  MenuPopup,
} from './a11y/menu.tsx';
import { type PopupAlign, type PopupSide, useDismiss } from './a11y/popup.ts';

export type {
  MenuAction,
  MenuCheckboxItem,
  MenuClassNames,
  MenuIcons,
  MenuItem,
  MenuRadioGroup,
  MenuSeparator,
  MenuSubmenu,
} from './a11y/menu.tsx';

export interface MenuButtonProps {
  /** 버튼 안에 보이는 것 */
  children: ReactNode;
  /** 버튼에 보이는 글자가 없을 때(아이콘 버튼)의 이름 */
  'aria-label'?: string;
  /** 메뉴 항목. 실행 항목(`MenuAction`) 말고도 체크·라디오 항목, 하위 메뉴, 구분선을 넣을 수 있다 */
  items: readonly MenuItem[];
  /** 메뉴를 버튼의 어느 쪽에 놓을지. 기본 `bottom`(자리가 없으면 위) */
  side?: PopupSide;
  /** 버튼과 메뉴의 어느 끝을 맞출지. 기본 `start` */
  align?: PopupAlign;
  className?: string;
  buttonClassName?: string;
  menuClassName?: string;
  itemClassName?: string;
  /** 메뉴 안의 나머지 요소(구분선, 체크 표시 등)의 클래스 */
  menuClassNames?: Omit<MenuClassNames, 'menu' | 'item'>;
  /** 체크 표시와 하위 메뉴 화살표 */
  icons?: MenuIcons;
}

/**
 * 동작 메뉴 버튼 (APG Menu Button). 표의 행 동작처럼 "명령"을 고르는 데 쓴다.
 * 페이지를 옮기는 내비게이션에는 `NavMenu`를 쓴다(역할이 다르다).
 *
 * - 버튼: Enter·Space·누름·아래 화살표로 열고 첫 항목으로, 위 화살표는 마지막 항목으로.
 * - 메뉴: 위·아래 화살표(끝에서 이어짐), Home·End, 글자(type-ahead), Enter·누름으로 실행하고 닫은 뒤 버튼으로,
 *   Esc로 닫고 버튼으로. Tab은 메뉴를 닫고 다음 요소로 간다. 바깥을 누르면 닫힌다.
 *   체크·라디오 항목은 Space로 메뉴를 연 채 바꾼다. 하위 메뉴는 오른쪽 화살표로 열고 왼쪽 화살표·Esc로 닫는다.
 * - 메뉴는 `position: fixed`로 버튼 옆에 놓인다(표의 스크롤 상자에 잘리지 않고, 자리가 없으면 뒤집힌다).
 *
 * 사람 확인(국내 화면 낭독기): 버튼이 "메뉴 버튼"·펼침 상태와 함께 읽히는지, 열면 첫 항목과 "n/m"이 읽히는지,
 * 체크 항목의 상태가 읽히는지, 쓸 수 없는 항목이 "사용 불가"로 읽히는지, 닫으면 버튼으로 돌아온 것이 읽히는지.
 */
export function MenuButton({
  children,
  items,
  side,
  align,
  className,
  buttonClassName,
  menuClassName,
  itemClassName,
  menuClassNames = {},
  icons = {},
  'aria-label': ariaLabel,
}: MenuButtonProps) {
  const [open, setOpen] = useState<'first' | 'last' | null>(null);
  const rootRef = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const menuId = useId();
  const buttonId = useId();

  const close = useCallback(() => {
    setOpen(null);
  }, []);
  const refs = useMemo(() => [rootRef], []);
  // Esc는 메뉴가 직접 받는다(하위 메뉴부터 하나씩 닫아야 한다). 여기서는 바깥 누름만
  useDismiss(refs, { enabled: open !== null, onDismiss: close, escape: false });

  const onExit = (reason: MenuExitReason) => {
    if (reason === 'next' || reason === 'previous' || reason === 'collapse') return;
    // Tab이어도 버튼으로 먼저 옮긴다: 지워지는 메뉴 항목에서 초점을 잃지 않고 버튼 다음 요소로 이어진다
    if (buttonRef.current !== null) focusByCode(buttonRef.current);
    setOpen(null);
  };

  const onButtonKeyDown = (event: KeyboardEvent) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      setOpen('first');
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      setOpen('last');
    }
  };

  return (
    <div ref={rootRef} className={className} data-open={open !== null ? '' : undefined}>
      <button
        ref={buttonRef}
        id={buttonId}
        type="button"
        aria-haspopup="menu"
        aria-expanded={open !== null}
        aria-controls={open !== null ? menuId : undefined}
        aria-label={ariaLabel}
        className={buttonClassName}
        onClick={() => {
          setOpen(open !== null ? null : 'first');
        }}
        onKeyDown={onButtonKeyDown}
      >
        {children}
      </button>
      {open !== null && (
        <MenuPopup
          items={items}
          id={menuId}
          labelledBy={buttonId}
          anchorRef={buttonRef}
          {...(side === undefined ? {} : { side })}
          {...(align === undefined ? {} : { align })}
          initialFocus={open}
          onExit={onExit}
          classNames={{ ...menuClassNames, menu: menuClassName, item: itemClassName }}
          icons={icons}
        />
      )}
    </div>
  );
}
