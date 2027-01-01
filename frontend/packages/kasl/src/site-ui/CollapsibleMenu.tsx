import { type ReactNode, useId, useLayoutEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import { EARLY_PRESS } from '../headless/early-press.ts';
import { focusByCode } from '../headless/index.ts';
import { useSiteMenu } from '../site/context.tsx';
import { MENU_OPEN_ATTRIBUTE, MENU_TOGGLE_ATTRIBUTE } from '../theme/inline-scripts.ts';
import { MenuIcon } from '../ui/icons.tsx';
import { useSiteUiT } from './messages/index.ts';
import { subtleButtonClass } from './parts.tsx';

export interface CollapsibleMenuProps {
  /** 접을 내용. 주 메뉴(`MainMenu`)와 머리글 오른쪽의 버튼·링크를 화면 순서대로 둔다 */
  children: ReactNode;
  /** 좁은 화면에서 접을지. 기본 참 */
  collapse?: boolean;
}

/**
 * 좁은 화면(48rem 미만)에서 머리글의 메뉴와 버튼을 "메뉴" 버튼 하나로 접는다. 넓은 화면에는 버튼이 없고 내용이 머리글의 항목으로 그대로
 * 놓인다(감싼 요소가 배치에 끼어들지 않는다). 내용은 한 번만 그리므로 `id`와 이름이 겹치지 않는다. 메뉴 항목이 없는 사이트는 접지 않는다.
 *
 * - 펼친 내용은 버튼 바로 다음에 있고 본문을 덮지 않는다. 다른 페이지로 옮기면 접히고, Esc로 접으면 초점이 버튼으로 돌아간다.
 * - 스크립트를 쓰지 않는 브라우저에서는 접지 않는다. 화면이 준비되기 전에 누르면(스크립트 파일을 받지 못한 때 포함) `<head>`의 인라인
 *   스크립트가 펼친다. 모양은 `styles/public.css`의 `site-menu-panel`에 있다.
 * - 머리글이 줄바꿈하는 flex여야 한다. 바로 앞의 요소(사이트 이름)는 버튼과 한 줄에 놓이고, 이름이 길면 그 안에서 줄을 바꾼다.
 */
export function CollapsibleMenu({ children, collapse = true }: CollapsibleMenuProps) {
  const hasMenu = useSiteMenu().length > 0;
  return collapse && hasMenu ? <Collapsed>{children}</Collapsed> : children;
}

/** 접는 버튼이 보이는 화면인지. 넓은 화면에서는 버튼이 없다 */
const shown = (button: HTMLElement | null): button is HTMLElement =>
  button !== null && button.offsetParent !== null;

function Collapsed({ children }: { children: ReactNode }) {
  const t = useSiteUiT();
  const { key, pathname } = useLocation();
  // 펼친 화면(방문 기록 항목)을 적어 둔다: 다른 페이지로 옮기면 저절로 접힌 것이 된다
  const [openAt, setOpenAt] = useState<string | null>(null);
  const open = openAt === key;
  const buttonRef = useRef<HTMLButtonElement>(null);
  const panelRef = useRef<HTMLDivElement>(null);
  const panelId = useId();

  // 지금 페이지의 링크를 누르면 경로는 그대로이고 메뉴만 접힌다: 감춘 링크에 있던 초점을 버튼으로 옮긴다.
  // 다른 페이지로 옮길 때는 앱이 새 페이지의 제목으로 옮긴다
  const last = useRef({ key, pathname });
  useLayoutEffect(() => {
    const before = last.current;
    last.current = { key, pathname };
    if (before.key === key || before.pathname !== pathname) return;
    if (panelRef.current?.contains(document.activeElement) === true && shown(buttonRef.current)) {
      focusByCode(buttonRef.current);
    }
  }, [key, pathname]);

  return (
    <>
      <button
        ref={buttonRef}
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        className={`${subtleButtonClass} shrink-0 md:hidden print:hidden noscript:hidden`}
        {...{ [MENU_TOGGLE_ATTRIBUTE]: '' }}
        {...EARLY_PRESS}
        onClick={() => {
          setOpenAt(open ? null : key);
        }}
      >
        <MenuIcon />
        {t('kasl.shell.nav.toggle')}
      </button>
      {/* eslint-disable-next-line jsx-a11y/no-static-element-interactions -- 안의 링크·버튼에서 올라온 Esc만 처리한다 */}
      <div
        ref={panelRef}
        id={panelId}
        className="site-menu-panel"
        {...{ [MENU_OPEN_ATTRIBUTE]: open ? '' : undefined }}
        onKeyDown={(event) => {
          // 펼친 묶음과 화면 모드 메뉴는 자신이 먼저 접는다
          if (event.key !== 'Escape' || event.defaultPrevented || !open) return;
          if (!shown(buttonRef.current)) return;
          event.preventDefault();
          setOpenAt(null);
          focusByCode(buttonRef.current);
        }}
      >
        {children}
      </div>
    </>
  );
}
