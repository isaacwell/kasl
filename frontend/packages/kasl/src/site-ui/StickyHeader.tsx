import { type ReactNode, useLayoutEffect, useRef } from 'react';

/** 머리글이 창 높이의 이 비율보다 높으면 고정하지 않는다: 메뉴가 여러 줄이 되거나 글자를 키운 화면에서 본문이 볼 자리를 잃지 않게 한다 */
const MAX_SHARE = 0.25;

/** 머리글의 높이를 스타일에 알리는 변수. `styles/public.css`가 초점과 `#주소` 이동의 여백에 쓴다 */
const HEIGHT_VARIABLE = '--site-header-height';

export interface StickyHeaderProps {
  children: ReactNode;
  className?: string;
  /** 스크롤해도 창 위에 남길지. 기본 참 */
  sticky?: boolean;
}

/**
 * 공개 화면의 머리글(`<header>`). 넓고 높은 창에서는 스크롤해도 위에 남는다. 좁거나 낮은 창(확대한 화면 포함)과 인쇄에서는 고정하지 않는다.
 * 고정하는 동안에는 키보드 초점과 `#주소` 이동이 머리글에 가리지 않게 그 높이만큼 여백을 둔다 (WCAG 2.4.11).
 * 창 크기의 조건과 여백은 `styles/public.css`의 `site-header-sticky`에 있다.
 */
export function StickyHeader({ children, className = '', sticky = true }: StickyHeaderProps) {
  const ref = useRef<HTMLElement>(null);
  useLayoutEffect(() => {
    const header = ref.current;
    if (header === null || !sticky) return undefined;
    const root = document.documentElement;
    const measure = () => {
      const height = header.offsetHeight;
      root.style.setProperty(HEIGHT_VARIABLE, `${height}px`);
      header.toggleAttribute('data-tall', height > window.innerHeight * MAX_SHARE);
    };
    measure();
    window.addEventListener('resize', measure);
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure);
    observer?.observe(header);
    return () => {
      window.removeEventListener('resize', measure);
      observer?.disconnect();
      root.style.removeProperty(HEIGHT_VARIABLE);
    };
  }, [sticky]);
  return (
    <header ref={ref} className={sticky ? `site-header-sticky ${className}` : className}>
      {children}
    </header>
  );
}
