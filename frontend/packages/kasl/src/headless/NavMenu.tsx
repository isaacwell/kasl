import {
  type FocusEvent,
  type KeyboardEvent,
  type ReactNode,
  useCallback,
  useEffect,
  useId,
  useRef,
  useState,
} from 'react';
import { focusByCode } from './a11y/focus.tsx';
import { EARLY_PRESS } from './early-press.ts';

/** 메뉴 항목 하나. `children`이 있으면 펼침 버튼이 되고, 없으면 링크다. */
export interface NavMenuItem {
  id: string;
  label: string;
  /** 링크 주소. 하위 메뉴가 있는 1단계 항목에는 쓰지 않는다(버튼이 된다) */
  href?: string;
  /** 지금 페이지인지. `aria-current="page"`가 붙는다 */
  current?: boolean;
  children?: readonly NavMenuItem[];
}

/** 링크를 그리는 함수에 넘기는 값. 그대로 `<a>`나 라우터 링크에 펼쳐 넣는다 */
export interface NavMenuLinkProps {
  href: string;
  'aria-current': 'page' | undefined;
  className: string | undefined;
  'data-kasl-nav-item': '';
  children: string;
}

export interface NavMenuClassNames {
  nav?: string;
  list?: string;
  item?: string;
  button?: string;
  link?: string;
  submenu?: string;
}

export interface NavMenuProps {
  /** 내비게이션의 이름. 한 화면에 `nav`가 여럿이면 서로 달라야 한다 */
  label: string;
  items: readonly NavMenuItem[];
  /** 라우터 링크를 쓰려면 넘긴다. 기본은 `<a>` */
  renderLink?: (props: NavMenuLinkProps, item: NavMenuItem) => ReactNode;
  /** 펼침 버튼의 이름 뒤에 둘 표시(화살표 등). 장식이라 `aria-hidden`인 것을 준다: 펼친 상태는 `aria-expanded`가 알린다 */
  buttonIcon?: ReactNode;
  classNames?: NavMenuClassNames;
}

/**
 * 디스클로저 내비게이션 메뉴 (APG Disclosure Navigation Menu).
 * 사이트 메뉴는 `role="menu"`가 아니라 링크 목록이다. 화면 낭독기의 링크·목록 탐색이 그대로 동작한다.
 *
 * - 2단계 이상은 `ul > li > ul` 계층 마크업으로 그린다 (KWCAG 5.3.2, 심사 오류 4-2).
 * - 하위 메뉴가 있는 1단계 항목은 `aria-expanded` 버튼이다. 하나를 펼치면 다른 것은 접힌다.
 * - 키보드: Tab은 순서대로, 1단계에서 좌·우 화살표와 Home·End, 펼친 하위 메뉴에서 위·아래 화살표,
 *   Esc는 접고 그 버튼으로 돌아간다. 초점이나 누름이 메뉴 밖으로 나가면 접힌다.
 * - 지금 위치는 `aria-current="page"`로, 지금 위치가 든 묶음의 버튼은 `aria-current="true"`(와 `data-current`)로 알린다. 모양(굵기·밑줄)은 사이트가 이 속성에 입힌다 (5.4.1).
 */
export function NavMenu({ label, items, renderLink, buttonIcon, classNames = {} }: NavMenuProps) {
  const [openId, setOpenId] = useState<string | null>(null);
  const navRef = useRef<HTMLElement>(null);
  const baseId = useId();

  useEffect(() => {
    if (openId === null) return undefined;
    const onPointerDown = (event: PointerEvent) => {
      if (event.target instanceof Node && navRef.current?.contains(event.target) !== true) {
        setOpenId(null);
      }
    };
    document.addEventListener('pointerdown', onPointerDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown);
    };
  }, [openId]);

  const link = useCallback(
    (item: NavMenuItem) => {
      const props: NavMenuLinkProps = {
        href: item.href ?? '#',
        'aria-current': item.current === true ? 'page' : undefined,
        className: classNames.link,
        'data-kasl-nav-item': '',
        children: item.label,
      };
      return renderLink === undefined ? <a {...props}>{item.label}</a> : renderLink(props, item);
    },
    [classNames.link, renderLink],
  );

  const onBlur = (event: FocusEvent) => {
    if (event.relatedTarget instanceof Node && !event.currentTarget.contains(event.relatedTarget)) {
      setOpenId(null);
    }
  };

  const onKeyDown = (event: KeyboardEvent<HTMLElement>) => {
    const nav = navRef.current;
    const active = document.activeElement;
    if (nav === null || !(active instanceof HTMLElement)) return;

    if (event.key === 'Escape' && openId !== null) {
      event.preventDefault();
      const button = nav.querySelector<HTMLElement>(`[data-kasl-nav-button="${openId}"]`);
      setOpenId(null);
      if (button !== null) focusByCode(button);
      return;
    }

    const submenu = active.closest('[data-kasl-nav-submenu]');
    if (submenu !== null && nav.contains(submenu)) {
      // 펼친 하위 메뉴 안: 위·아래로 옮긴다
      const links = [...submenu.querySelectorAll<HTMLElement>('[data-kasl-nav-item]')];
      const index = links.indexOf(active);
      let target: HTMLElement | undefined;
      if (event.key === 'ArrowDown') target = links[(index + 1) % links.length];
      else if (event.key === 'ArrowUp') target = links[(index - 1 + links.length) % links.length];
      else if (event.key === 'Home') target = links[0];
      else if (event.key === 'End') target = links.at(-1);
      else return;
      event.preventDefault();
      target?.focus();
      return;
    }

    // 1단계
    const top = [
      ...nav.querySelectorAll<HTMLElement>('[data-kasl-nav-item],[data-kasl-nav-button]'),
    ].filter((element) => element.closest('[data-kasl-nav-submenu]') === null);
    const index = top.indexOf(active);
    if (index === -1) return;
    let target: HTMLElement | undefined | null;
    if (event.key === 'ArrowRight') target = top[(index + 1) % top.length];
    else if (event.key === 'ArrowLeft') target = top[(index - 1 + top.length) % top.length];
    else if (event.key === 'Home') target = top[0];
    else if (event.key === 'End') target = top.at(-1);
    else if (event.key === 'ArrowDown' && active.getAttribute('aria-expanded') === 'true') {
      target = active.parentElement?.querySelector<HTMLElement>(
        '[data-kasl-nav-submenu] [data-kasl-nav-item]',
      );
    } else return;
    event.preventDefault();
    target?.focus();
  };

  /** 2단계 이상: 항상 펼쳐진 계층 목록 */
  const renderNested = (children: readonly NavMenuItem[]): ReactNode => (
    <ul className={classNames.submenu}>
      {children.map((child) => (
        <li key={child.id} className={classNames.item}>
          {link(child)}
          {child.children !== undefined && child.children.length > 0
            ? renderNested(child.children)
            : null}
        </li>
      ))}
    </ul>
  );

  return (
    // eslint-disable-next-line jsx-a11y/no-noninteractive-element-interactions -- 안의 버튼·링크에서 올라온 키를 한곳에서 처리한다
    <nav
      ref={navRef}
      aria-label={label}
      className={classNames.nav}
      onKeyDown={onKeyDown}
      onBlur={onBlur}
    >
      <ul className={classNames.list}>
        {items.map((item) => {
          const hasChildren = item.children !== undefined && item.children.length > 0;
          if (!hasChildren) {
            return (
              <li key={item.id} className={classNames.item}>
                {link(item)}
              </li>
            );
          }
          const open = openId === item.id;
          const submenuId = `${baseId}-${item.id}`;
          const inBranch = item.children?.some(isCurrentBranch) === true;
          return (
            <li key={item.id} className={classNames.item}>
              <button
                type="button"
                aria-expanded={open}
                aria-controls={submenuId}
                className={classNames.button}
                data-kasl-nav-button={item.id}
                {...EARLY_PRESS}
                aria-current={inBranch ? 'true' : undefined}
                data-current={inBranch ? '' : undefined}
                onClick={() => {
                  setOpenId(open ? null : item.id);
                }}
              >
                {item.label}
                {buttonIcon}
              </button>
              <div id={submenuId} hidden={!open} data-kasl-nav-submenu="">
                {renderNested(item.children ?? [])}
              </div>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

function isCurrentBranch(item: NavMenuItem): boolean {
  return item.current === true || item.children?.some(isCurrentBranch) === true;
}
