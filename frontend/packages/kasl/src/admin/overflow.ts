import { type RefObject, useEffect, useState } from 'react';

/*
 * 스크롤 상자(넓은 표, 곁 패널의 내용)의 키보드 접근 (WCAG 2.1.1): 넘칠 때만 상자가 초점을 받고(`tabIndex=0`) 이름을 갖는다.
 * 넘치지 않을 때 초점을 받으면 쓸모없는 Tab 자리가 된다.
 */

/** 상자가 가로로 넘치는지(크기가 바뀔 때마다 다시 잰다). 재지 못하는 환경에서는 false */
export function useHorizontalOverflow(ref: RefObject<HTMLElement | null>): boolean {
  return useOverflow(ref, 'x');
}

/** 상자가 세로로 넘치는지(상자나 첫 자식의 크기가 바뀔 때마다 다시 잰다). 재지 못하는 환경에서는 false */
export function useVerticalOverflow(ref: RefObject<HTMLElement | null>): boolean {
  return useOverflow(ref, 'y');
}

function useOverflow(ref: RefObject<HTMLElement | null>, axis: 'x' | 'y'): boolean {
  const [overflowing, setOverflowing] = useState(false);
  useEffect(() => {
    const element = ref.current;
    if (element === null || typeof ResizeObserver === 'undefined') return undefined;
    const measure = () => {
      setOverflowing(
        axis === 'x'
          ? element.scrollWidth > element.clientWidth + 1
          : element.scrollHeight > element.clientHeight + 1,
      );
    };
    const observer = new ResizeObserver(measure);
    observer.observe(element);
    if (element.firstElementChild !== null) observer.observe(element.firstElementChild);
    measure();
    return () => {
      observer.disconnect();
    };
  }, [ref, axis]);
  return overflowing;
}

/**
 * 세로 스크롤 상자에 아직 보지 않은 아래쪽이 남았는지 (관리자 메뉴의 [메뉴 더 보기]). 스크롤할 때와 상자나 첫 자식의 크기가
 * 바뀔 때(묶음을 펴고 접을 때) 다시 잰다. 끝까지 내려가면 false다. 재지 못하는 환경에서는 false
 */
export function useMoreBelow(ref: RefObject<HTMLElement | null>): boolean {
  const [more, setMore] = useState(false);
  useEffect(() => {
    const element = ref.current;
    if (element === null || typeof ResizeObserver === 'undefined') return undefined;
    const measure = () => {
      setMore(element.scrollHeight - element.scrollTop - element.clientHeight > 1);
    };
    const observer = new ResizeObserver(measure);
    observer.observe(element);
    if (element.firstElementChild !== null) observer.observe(element.firstElementChild);
    element.addEventListener('scroll', measure, { passive: true });
    measure();
    return () => {
      observer.disconnect();
      element.removeEventListener('scroll', measure);
    };
  }, [ref]);
  return more;
}

/** 붙는 상자와 창 아래 끝 사이의 여백(px). 레이아웃의 여백(0.75rem)과 같다 */
function bottomGap(): number {
  return 0.75 * (Number.parseFloat(getComputedStyle(document.documentElement).fontSize) || 16);
}

/**
 * 넓은 화면에서 창 위쪽에 붙는(sticky) 상자(곁 패널, 관리자 메뉴)의 높이: 상자의 위 끝부터 창 아래 여백까지.
 * 머리글이 고정되지 않았거나 머리글 아래에 안내가 있으면 페이지 맨 위에서 상자가 붙는 자리보다 아래에서 시작하므로 창 높이만큼 두면 아래 끝(곁 패널의 질문 칸, 메뉴의 [메뉴 더 보기])이 창 밖으로
 * 나가 본문을 스크롤해야 보인다. 스크롤해 상자가 붙으면 다시 넓어진다. 위의 머리글·안내가 늘고 줄 때도 다시 잰다.
 * 재지 못하면 null(스타일시트의 높이)
 */
export function useViewportFitHeight(
  ref: RefObject<HTMLElement | null>,
  enabled: boolean,
): number | null {
  const [height, setHeight] = useState<number | null>(null);
  useEffect(() => {
    const element = ref.current;
    if (!enabled || element === null) {
      setHeight(null);
      return undefined;
    }
    let frame = 0;
    const measure = () => {
      frame = 0;
      const pinnedAt = Number.parseFloat(getComputedStyle(element).top) || 0;
      const top = Math.max(element.getBoundingClientRect().top, pinnedAt);
      setHeight(Math.max(0, Math.round(window.innerHeight - top - bottomGap())));
    };
    const schedule = () => {
      if (frame === 0) frame = requestAnimationFrame(measure);
    };
    measure();
    window.addEventListener('scroll', schedule, { passive: true });
    window.addEventListener('resize', schedule);
    // 위의 머리글·안내의 높이가 바뀌면 스크롤 없이도 상자의 위 끝이 옮겨진다
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(schedule);
    observer?.observe(document.body);
    return () => {
      observer?.disconnect();
      if (frame !== 0) cancelAnimationFrame(frame);
      window.removeEventListener('scroll', schedule);
      window.removeEventListener('resize', schedule);
    };
  }, [ref, enabled]);
  return height;
}
