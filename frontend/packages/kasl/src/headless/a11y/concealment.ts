import {
  type CSSProperties,
  type ReactNode,
  type RefObject,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { focusByCode } from './focus.tsx';

/*
 * 앞서 로그인한 회원이 쓰던 폼을, 지금 로그인한 회원이 같은 사람인지 확인할 때까지 가린다. 지우지 않으므로 같은 사람이면 글과 초점이 돌아온다.
 */

/** 가리는 동안의 상태. 가리지 않으면 `null`을 쓴다 */
export interface Concealment {
  /**
   * 쓴 글 대신 보일 안내. 확인이 막 시작되었으면 아직 없다(`null`): 그동안에는 자리를 그대로 두고 글만 보이지 않게 해, 바로 확인되는
   * 보통의 경우에 안내가 번쩍이거나 화면이 밀리지 않는다
   */
  notice: ReactNode;
}

/** 안내 없이 가려 두는 시간(ms). 확인이 이보다 늦으면 안내를 보인다 */
const NOTICE_DELAY = 500;

/** 가리기 시작한 지 오래되어 안내를 보일 때가 되었는지 */
export function useConcealmentNotice(concealing: boolean): boolean {
  const [late, setLate] = useState(false);
  if (!concealing && late) setLate(false);
  useEffect(() => {
    if (!concealing) return undefined;
    const timer = setTimeout(() => {
      setLate(true);
    }, NOTICE_DELAY);
    return () => {
      clearTimeout(timer);
    };
  }, [concealing]);
  return concealing && late;
}

/** 안내를 감싼 요소에 줄 속성. 초점이 안내에 있었는지를 이것으로 안다 */
export const CONCEALED_NOTICE = { 'data-kasl-concealed-notice': '' } as const;

const UNSEEN: CSSProperties = { visibility: 'hidden' };

/** 가릴 요소에 줄 속성. 안내가 없는 동안에는 자리만 남기고, 안내가 나오면 자리도 없앤다 */
export function concealedProps(concealed: Concealment | null): {
  hidden: boolean;
  style: CSSProperties | undefined;
} {
  return {
    hidden: concealed !== null && concealed.notice !== null,
    style: concealed === null ? undefined : UNSEEN,
  };
}

/**
 * 가릴 때 그 안에 있던 초점을 빼고, 다시 보일 때 돌려준다. 가려진 칸에 초점을 남겨 두면 어떤 브라우저는 보이지 않는 칸에 입력을 받는다.
 * 그사이 사용자가 다른 곳으로 옮겼으면 그대로 둔다. 안내의 버튼을 누르다 다시 보이게 되었으면 첫 입력란으로 간다.
 *
 * @param park 초점을 잠시 둘 곳(대화상자). 없으면 문서로 돌아간다
 */
export function useConcealedFocus(
  content: RefObject<HTMLElement | null>,
  concealed: boolean,
  park?: () => HTMLElement | null,
): void {
  const held = useRef<HTMLElement | null>(null);
  const noticeFocused = useRef(false);
  const parkRef = useRef(park);
  useLayoutEffect(() => {
    parkRef.current = park;
  });
  // 돌려주는 일도 정리 함수가 아니라 여기서 한다: React는 그리기를 마칠 때 그 전의 초점을 되살려, 그 안에서 옮긴 초점을 되돌린다
  useLayoutEffect(() => {
    const area = content.current;
    const active = document.activeElement;
    const parked = parkRef.current?.() ?? null;
    if (concealed) {
      if (area !== null && active instanceof HTMLElement && area.contains(active)) {
        held.current = active;
        if (parked === null) active.blur();
        else focusByCode(parked, { preventScroll: true });
      }
      return;
    }
    const target =
      held.current ??
      (noticeFocused.current
        ? (area?.querySelector<HTMLElement>('textarea, input') ?? null)
        : null);
    held.current = null;
    noticeFocused.current = false;
    if (target?.isConnected !== true) return;
    if (active === null || active === document.body || active === parked) {
      focusByCode(target, { preventScroll: true });
    }
  }, [concealed, content]);
  useEffect(() => {
    if (!concealed) return undefined;
    const watch = (event: FocusEvent) => {
      noticeFocused.current =
        event.target instanceof Element &&
        event.target.closest('[data-kasl-concealed-notice]') !== null;
    };
    document.addEventListener('focusin', watch);
    return () => {
      document.removeEventListener('focusin', watch);
    };
  }, [concealed]);
}
