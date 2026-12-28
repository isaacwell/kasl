import { type RefObject, useCallback, useLayoutEffect, useMemo, useRef } from 'react';
import { useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { useAskToLeave } from '../site/LeaveDialog.tsx';
import { useCommentT } from './messages/index.ts';

/** 닫으면 사라질 입력이 있는 펼침 폼 하나 */
interface Draft {
  /** 어느 자리의 폼인지. 그 자리만 닫는 일은 다른 자리의 입력을 묻지 않는다 */
  place: string;
  /** 무엇을 닫으면 무엇이 지워지는지 */
  message: string;
  /** 계속 작성하기로 하면 초점을 받을 본문 칸 */
  field: RefObject<HTMLElement | null>;
}

export interface DiscardGuard {
  /**
   * 펼침 폼을 닫는 일을 한다. 쓰던 내용이 있으면 먼저 묻고, 지우기로 하면 그 일이 바로 이어진다.
   * `place`를 주면 그 자리의 폼만 보고, 없으면(목록이 통째로 바뀌는 쪽 이동) 모두 본다.
   */
  confirm: (action: () => void, place?: string) => void;
  /** 쓰던 내용이 있는 폼을 더한다. 돌려받은 함수로 뺀다 */
  add: (draft: Draft) => () => void;
}

/** 폼이 받는 것: 묻는 쪽과 자기 자리 */
export interface DraftPlace {
  guard: DiscardGuard;
  place: string;
}

/**
 * 댓글의 답글·수정 폼은 화면을 떠나지 않고 닫힌다([취소], Esc, 다른 댓글의 폼 열기, 쪽 이동). 그때 쓰던 내용이 있으면 화면을 떠날 때와 같은
 * 대화상자로 묻는다. 계속 작성하면 폼은 그대로 있고 초점이 본문 칸으로 간다(칸이 기억하는 커서 자리도 그대로다).
 *
 * @param fallback 묻는 사이 보낸 글이 등록되어 폼이 사라졌을 때 초점을 받을 곳. 물음도 함께 거둔다
 */
export function useDiscardGuard(fallback: RefObject<HTMLElement | null>): DiscardGuard {
  const t = useCommentT();
  const ask = useAskToLeave();
  const focusAfterRender = useFocusAfterRender();
  const drafts = useRef<Draft[]>([]);
  // 지금 묻고 있으면 그 물음을 거두는 함수
  const retract = useRef<(() => void) | null>(null);

  const add = useCallback(
    (draft: Draft) => {
      drafts.current.push(draft);
      return () => {
        drafts.current = drafts.current.filter((each) => each !== draft);
        if (retract.current === null) return;
        retract.current();
        retract.current = null;
        focusAfterRender(() => draft.field.current ?? fallback.current);
      };
    },
    [fallback, focusAfterRender],
  );
  const confirm = useCallback(
    (action: () => void, place?: string) => {
      const lost = drafts.current.filter((draft) => place === undefined || draft.place === place);
      const [first] = lost;
      if (first === undefined) {
        action();
        return;
      }
      retract.current = ask({
        message: [...new Set(lost.map((draft) => draft.message))].join(' '),
        leaveLabel: t('kasl.comment.discard.confirm'),
        onLeave: () => {
          retract.current = null;
          action();
        },
        onStay: () => {
          retract.current = null;
          focusAfterRender(first.field);
        },
      });
    },
    [ask, focusAfterRender, t],
  );
  return useMemo(() => ({ confirm, add }), [confirm, add]);
}

/** 이 폼에 닫으면 사라질 입력이 있는지를 알린다. 폼이 사라지면 저절로 거둔다 */
export function useDraft(
  draft: DraftPlace | undefined,
  unsaved: boolean,
  message: string,
  field: RefObject<HTMLElement | null>,
): void {
  const guard = draft?.guard;
  const place = draft?.place;
  useLayoutEffect(() => {
    if (guard === undefined || place === undefined || !unsaved) return undefined;
    return guard.add({ place, message, field });
  }, [guard, place, unsaved, message, field]);
}
