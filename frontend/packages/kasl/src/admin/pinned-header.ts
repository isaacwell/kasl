import { type RefObject, useLayoutEffect, useState } from 'react';

/*
 * 창 위쪽에 고정하는 관리자 화면의 머리글.
 *
 * 창 전체가 스크롤되고 머리글만 `position: sticky`로 붙는다. 내용 영역만 따로 스크롤하게 하지 않는 것은 브라우저의 스크롤 복원,
 * 인쇄, 키보드 스크롤과 주소의 # 이동이 모두 창을 기준으로 하기 때문이다.
 */

/** 머리글이 창 높이에서 차지해도 되는 비율. 넘으면 고정하지 않는다: 확대해 창이 낮아지면 내용이 보일 자리가 모자란다 */
const MAX_SHARE = 0.15;

/** 고정한 머리글과 초점을 받은 요소 사이의 간격(px). 요소 둘레의 초점 표시도 머리글에 가리지 않게 한다 */
const FOCUS_GAP = 4;

/** 고정한 머리글의 높이. 메뉴·곁 패널의 붙는 자리와 편집기 틀의 높이가 쓴다(`styles/admin.css`, `styles/editor.css`) */
const PINNED_TOP = '--kasl-pinned-top';

/** 머리글에 가리지 않는 자리: 머리글 자신, 머리글 아래에 따로 붙는 메뉴·곁 패널, 화면 위에 뜨는 대화상자 */
const UNCOVERED =
  '[data-kasl-admin-header], [data-kasl-admin-nav], [data-kasl-side-panel], dialog, [role="dialog"], [role="alertdialog"]';

/**
 * 머리글(`ref`: 아래위 여백까지 감싼 상자)을 창 위쪽에 고정할지. 넓은 배치(`wide`)이고 머리글이 창 높이의 15%를 넘지 않을 때만
 * 고정한다: 좁은 화면, 확대해 낮아진 창, 글자를 키워 머리글이 여러 줄이 된 때에는 페이지와 함께 스크롤된다.
 *
 * 고정한 동안에는 그 높이를 문서의 `scroll-padding-top`에 두어 초점과 주소의 # 이동이 머리글에 가리지 않게 한다(WCAG 2.4.11).
 */
export function usePinnedHeader(ref: RefObject<HTMLElement | null>, wide: boolean): boolean {
  const [pinned, setPinned] = useState(false);
  useLayoutEffect(() => {
    const header = ref.current;
    if (header === null || !wide) {
      setPinned(false);
      return undefined;
    }
    const root = document.documentElement;
    const measure = () => {
      const height = Math.ceil(header.getBoundingClientRect().height);
      const pin = height > 0 && height <= window.innerHeight * MAX_SHARE;
      // 문서의 값은 바로 바꾼다: 메뉴·곁 패널이 같은 크기 변경에서 이 값으로 자기 높이를 다시 잰다
      if (pin) {
        root.style.setProperty(PINNED_TOP, `${String(height)}px`);
        root.style.scrollPaddingTop = `${String(height + FOCUS_GAP)}px`;
      } else {
        clear(root);
      }
      setPinned(pin);
    };
    measure();
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(measure);
    observer?.observe(header);
    window.addEventListener('resize', measure);
    return () => {
      observer?.disconnect();
      window.removeEventListener('resize', measure);
      clear(root);
    };
  }, [ref, wide]);

  useLayoutEffect(() => {
    const header = ref.current;
    if (!pinned || header === null) return undefined;
    return keepFocusBelow(header);
  }, [ref, pinned]);
  return pinned;
}

function clear(root: HTMLElement): void {
  root.style.removeProperty(PINNED_TOP);
  root.style.removeProperty('scroll-padding-top');
}

/**
 * 초점을 받은 요소가 머리글에 가리면 그만큼 창을 올린다. 브라우저의 초점 스크롤은 이미 창 안에 있는 요소를 옮기지 않거나(머리글 밑도 창
 * 안이다) `scroll-padding`을 따르지 않을 수 있다. 누르는 중(마우스·터치)에 받은 초점은 두고 본다: 누르는 사이 화면이 움직이면 뗀
 * 자리가 다른 요소가 되어 누름이 사라진다.
 *
 * @returns 그만 보는 함수
 */
function keepFocusBelow(header: HTMLElement): () => void {
  let pressing = false;
  let frame = 0;
  const press = () => {
    pressing = true;
  };
  const release = () => {
    pressing = false;
  };
  const reveal = (target: Element) => {
    const edge = header.getBoundingClientRect().bottom + FOCUS_GAP;
    const { top, bottom, height } = target.getBoundingClientRect();
    if (height === 0 || top >= edge) return;
    // 보이는 자리보다 큰 요소(본문, 긴 편집기)는 처음을 맞추면 보던 곳을 잃는다. 모두 가렸을 때만 옮긴다
    if (height > window.innerHeight - edge && bottom > edge) return;
    window.scrollBy({ top: top - edge, behavior: 'instant' });
  };
  const onFocus = (event: FocusEvent) => {
    const target = event.target;
    if (pressing || !(target instanceof Element) || target.closest(UNCOVERED) !== null) return;
    reveal(target);
    // 브라우저의 초점 스크롤은 이 이벤트 뒤에 올 수 있다: 그 뒤에 한 번 더 본다
    cancelAnimationFrame(frame);
    frame = requestAnimationFrame(() => {
      if (!pressing && document.activeElement === target) reveal(target);
    });
  };
  document.addEventListener('focusin', onFocus);
  document.addEventListener('pointerdown', press, true);
  document.addEventListener('pointerup', release, true);
  document.addEventListener('pointercancel', release, true);
  return () => {
    cancelAnimationFrame(frame);
    document.removeEventListener('focusin', onFocus);
    document.removeEventListener('pointerdown', press, true);
    document.removeEventListener('pointerup', release, true);
    document.removeEventListener('pointercancel', release, true);
  };
}
