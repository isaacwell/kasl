import {
  Component,
  type ReactNode,
  type RefObject,
  useEffect,
  useLayoutEffect,
  useRef,
} from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';

/*
 * 사이트의 기능이 회원 화면에 더하는 구역(내 정보의 `memberSections`, 관리자 회원 상세의 `memberDetailSections`)의 틀이 함께 쓰는 것.
 */

/**
 * 구역 안에서 누른 버튼이 결과와 함께 사라졌으면, 초점이 문서의 처음으로 돌아가지 않게 구역의 제목으로 옮긴다.
 *
 * @param root 구역
 * @param heading 구역의 제목
 * @param result 결과마다 달라지는 값. 처음의 `null`에서는 옮기지 않는다
 */
export function useFocusAfterResult(
  root: RefObject<HTMLElement | null>,
  heading: RefObject<HTMLElement | null>,
  result: unknown,
): void {
  // 구역 안에서 마지막으로 초점을 받은 요소
  const lastFocused = useRef<Element | null>(null);
  useEffect(() => {
    const element = root.current;
    const remember = (event: FocusEvent) => {
      lastFocused.current = event.target as Element;
    };
    element?.addEventListener('focusin', remember);
    return () => {
      element?.removeEventListener('focusin', remember);
    };
  }, [root]);
  useLayoutEffect(() => {
    if (result === null || lastFocused.current === null || lastFocused.current.isConnected) return;
    lastFocused.current = null;
    const title = heading.current;
    if (document.activeElement !== document.body || title === null) return;
    title.setAttribute('tabindex', '-1');
    focusByCode(title);
  }, [heading, result]);
}

/** 사이트의 구역 하나가 오류를 내거나 코드를 받지 못해도 화면의 나머지는 그대로 쓴다: 회원의 탈퇴나 관리자의 조치가 함께 사라지지 않게. */
export class SectionBoundary extends Component<
  { fallback: ReactNode; children: ReactNode },
  { failed: boolean }
> {
  override state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  override render() {
    return this.state.failed ? this.props.fallback : this.props.children;
  }
}
