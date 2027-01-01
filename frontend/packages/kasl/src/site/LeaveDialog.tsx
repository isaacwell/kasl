import {
  type ComponentType,
  type ReactNode,
  createContext,
  useCallback,
  useContext,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { ConfirmDialog } from '../site-ui/ConfirmDialog.tsx';

export interface LeaveQuestion {
  /** 나가면 무엇이 지워지고 무엇을 다시 해야 하는지 */
  message: string;
  /** 나가는 버튼의 글. 기본 "나가기". 창만 닫는 일이면 "닫기"를 준다 */
  leaveLabel?: string;
  onLeave: () => void;
  /** 계속 작성하기로 했다(버튼, Esc) */
  onStay?: () => void;
}

type AskToLeave = (question: LeaveQuestion) => () => void;

/** 떠나기 전에 묻는 폼 하나. 잃을 내용이 아직 없어도 더해 둔다. 폼마다 두고, 이동을 막는 일은 화면에 하나뿐인 `Blocker`가 모두의 몫을 한다 */
export interface LeaveGuard {
  message: string;
  /** 지금 이 화면을 떠나면 물어야 하는지. 이동하는 순간에 부른다 */
  blocks: () => boolean;
  /** 다음 이동은 묻지 않는다. 떠나기로 이미 정했거나 저장할 수 없게 된 때(로그아웃) 부른다 */
  allowNext: () => void;
  /** 라우터의 이동을 막는 부품. 폼 쪽이 가져온다: 나가기 확인을 쓰지 않는 사이트의 첫 화면 번들에 이 코드가 들어가지 않게 */
  Blocker: ComponentType<LeaveBlockerProps>;
}

export interface LeaveBlockerProps {
  guards: readonly LeaveGuard[];
  ask: AskToLeave;
}

interface LeaveDialogValue {
  ask: AskToLeave;
  /** 폼을 더한다. 돌려받은 함수로 뺀다 */
  add: (guard: LeaveGuard) => () => void;
  /** 지금 떠나면 물어야 하는 폼들. 그리는 도중이 아니라 누른 때에 부른다 */
  blocking: () => readonly LeaveGuard[];
}

const LeaveDialogContext = createContext<LeaveDialogValue | null>(null);

/**
 * 마치지 않은 일이 있는 공개 화면의 나가기 확인 대화상자. 공개 라우트의 뿌리에 하나만 두고(`createPublicRoutes`), 화면은
 * `useAskToLeave`나 `useLeaveConfirm`으로 묻는다. 화면 밖에 두므로 신고 창처럼 이미 열린 대화상자 위에 뜨고, Esc는 이 대화상자만 닫는다.
 *
 * 처음 초점은 [계속 작성]이고 Esc도 계속 작성하는 쪽이다: 잘못 눌러도 입력한 내용이 남는다. 계속 작성하면 초점이 원래 자리로 돌아간다.
 */
export function LeaveDialogProvider({ children }: { children: ReactNode }) {
  const t = useKaslT();
  const [question, setQuestion] = useState<LeaveQuestion | null>(null);
  const ask = useCallback<AskToLeave>((next) => {
    setQuestion(next);
    return () => {
      setQuestion((current) => (current === next ? null : current));
    };
  }, []);
  const [guards, setGuards] = useState<readonly LeaveGuard[]>([]);
  // 누른 때에 읽는 목록. 상태로 읽으면 폼이 더해질 때마다 읽는 화면(머리글의 로그아웃 버튼 등)까지 다시 그려진다
  const added = useRef<readonly LeaveGuard[]>([]);
  const add = useCallback((guard: LeaveGuard) => {
    const change = (next: readonly LeaveGuard[]) => {
      added.current = next;
      setGuards(next);
    };
    change([...added.current, guard]);
    return () => {
      change(added.current.filter((each) => each !== guard));
    };
  }, []);
  const blocking = useCallback(() => added.current.filter((guard) => guard.blocks()), []);
  // 라우터가 이동을 막는 자리는 하나다: 한 화면에 폼이 여럿이어도(문의와 댓글, 새 댓글과 답글) 하나만 그린다
  const Blocker = guards[0]?.Blocker;
  // 이동을 막는 쪽이 이 값에 기대어 다시 묻지 않게 한다: 대화상자가 열리고 닫혀도 안의 화면은 다시 그려지지 않는다
  const content = useMemo(
    () => <LeaveDialogContext value={{ ask, add, blocking }}>{children}</LeaveDialogContext>,
    [ask, add, blocking, children],
  );
  return (
    <>
      {content}
      {Blocker !== undefined && <Blocker guards={guards} ask={ask} />}
      <ConfirmDialog
        open={question !== null}
        title={t('kasl.leave.title')}
        description={question?.message}
        confirmLabel={question?.leaveLabel ?? t('kasl.leave.leave')}
        cancelLabel={t('kasl.leave.stay')}
        danger
        busy={false}
        error={null}
        onConfirm={() => {
          setQuestion(null);
          question?.onLeave();
        }}
        onCancel={() => {
          setQuestion(null);
          question?.onStay?.();
        }}
      />
    </>
  );
}

/**
 * 입력한 내용이 지워지는 일(창 닫기, 로그아웃)을 하기 전에 나가기 확인 대화상자로 묻는 함수를 준다. 다른 화면으로의 이동은 `useLeaveConfirm`이
 * 막고 묻는다.
 *
 * @returns 묻는 함수. 부르면 물음을 거두는 함수를 돌려준다(묻던 화면이 사라질 때 쓴다)
 */
export function useAskToLeave(): AskToLeave {
  return useLeaveDialog().ask;
}

/** 떠나기 전에 묻는 폼을 더하는 함수. `useLeaveConfirm`이 쓴다 */
export function useAddLeaveGuard(): LeaveDialogValue['add'] {
  return useLeaveDialog().add;
}

/** 지금 떠나면 물어야 하는 폼들을 읽는 함수. 이동이 아니라 되돌릴 수 없는 일(로그아웃)이 먼저인 동작이 그 전에 물을 때 쓴다 */
export function useBlockingLeaveGuards(): LeaveDialogValue['blocking'] {
  return useLeaveDialog().blocking;
}

/** 막은 폼들의 문구를 한 번 물을 글로 잇는다. 같은 문구는 한 번만 적는다 */
export function leaveMessageOf(guards: readonly LeaveGuard[]): string {
  return [...new Set(guards.map((guard) => guard.message))].join(' ');
}

function useLeaveDialog(): LeaveDialogValue {
  const value = useContext(LeaveDialogContext);
  if (value === null) {
    throw new Error('나가기 확인은 공개 화면(LeaveDialogProvider) 안에서만 쓸 수 있습니다');
  }
  return value;
}
