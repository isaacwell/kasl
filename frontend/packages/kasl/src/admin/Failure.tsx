import {
  type ReactNode,
  createContext,
  useCallback,
  useContext,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useLocation } from 'react-router';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { useKaslT } from '../i18n/react.tsx';
import type { NoticeTone } from '../ui/Alert.tsx';
import { Button } from '../ui/Button.tsx';
import { Dialog } from '../ui/Dialog.tsx';
import { type DescribeManageErrorOptions, describeFailure } from './manage/describe-error.ts';
import { useKaslAdminT } from './messages/index.ts';
import { useNotifyLeft } from './Notice.tsx';

export interface ShowFailureOptions extends DescribeManageErrorOptions {
  /** 오류 대화상자의 제목. 기본 "처리하지 못했습니다" */
  title?: string;
}

/**
 * @param cause 서버 호출이 던진 오류(이유는 `describeManageError`가 고른다)이거나 화면이 정한 글. 세션이 끝난 오류면 아무것도
 *   보이지 않는다("로그아웃되었습니다" 창이 안내한다)
 */
export type ShowFailure = (cause: unknown, options?: ShowFailureOptions) => void;

interface Failure {
  id: number;
  title: string | undefined;
  message: string;
  tone: NoticeTone;
  /** 보일 곳: 열려 있는 대화상자의 id, `own`(오류 대화상자), 화면을 그린 뒤 정할 때까지 `waiting` */
  place: string;
}

const noop = () => undefined;

const OWN = 'own';
const WAITING = 'waiting';

interface FailureActions {
  /** `from`은 동작을 시작한 화면의 주소다. 지금 주소와 다르면 이미 떠난 화면의 실패다 */
  show: (from: string, cause: unknown, options?: ShowFailureOptions) => void;
  /** 보이고 있는 실패를 지운다 */
  clear: () => void;
  /** 이 주소의 화면을 아직 보고 있는지 */
  isHere: (pathname: string) => boolean;
  /** 열려 있는 관리자 대화상자가 있는지 */
  hasDialog: () => boolean;
  registerDialog: (id: string) => () => void;
}

const ActionsContext = createContext<FailureActions | null>(null);
const FailureContext = createContext<Failure | null>(null);

/** 실패를 보이는 곳의 상태와 오류 대화상자. 관리자 레이아웃이 감싼다(`NoticeProvider` 안). */
export function FailureProvider({
  focusFallbackId,
  children,
}: {
  focusFallbackId: string;
  children: ReactNode;
}) {
  const t = useKaslAdminT();
  const notifyLeft = useNotifyLeft();
  const { pathname } = useLocation();
  const [failure, setFailure] = useState<Failure | null>(null);
  const nextId = useRef(1);
  /** 열려 있는 관리자 대화상자. 뒤의 것이 위에 있다 */
  const dialogs = useRef<string[]>([]);
  const here = useRef(pathname);
  // 뒤로 가기 등으로 화면을 옮기면 지난 화면의 실패를 닫는다. 화면에 그려지기 전에 닫는다.
  // 렌더링하는 도중에 닫으면 닫은 실패가 되살아날 수 있다(까닭은 `NoticeProvider`에 적었다)
  useLayoutEffect(() => {
    if (here.current === pathname) return;
    here.current = pathname;
    setFailure(null);
  }, [pathname]);

  // 화면이 실패를 알리면서 자기 대화상자를 닫는 일이 많다. 그 화면이 그려진 뒤에 남아 있는 대화상자를 보고 자리를 정한다
  useLayoutEffect(() => {
    if (failure?.place !== WAITING) return;
    // 자식의 effect(대화상자의 등록·해제)가 끝나야 알 수 있어 렌더링 중에 정하지 못한다
    const place = dialogs.current.at(-1) ?? OWN;
    // 그 사이에 화면을 옮겨 닫았으면 되살리지 않는다
    setFailure((current) => (current?.id === failure.id ? { ...current, place } : current));
  }, [failure]);

  const show = useCallback(
    (from: string, cause: unknown, { title, ...options }: ShowFailureOptions = {}) => {
      const described = describeFailure(cause, t, options);
      if (described === null) return;
      const { message, tone } = described;
      if (here.current !== from) {
        notifyLeft(t('kasl.action.status.actionFailedReason', { reason: message }), { tone });
        return;
      }
      const id = nextId.current;
      nextId.current += 1;
      setFailure({ id, title, message, tone, place: WAITING });
    },
    [notifyLeft, t],
  );
  const clear = useCallback(() => {
    setFailure(null);
  }, []);
  const isHere = useCallback((path: string) => here.current === path, []);
  const hasDialog = useCallback(() => dialogs.current.length > 0, []);
  const registerDialog = useCallback((id: string) => {
    dialogs.current.push(id);
    return () => {
      dialogs.current = dialogs.current.filter((each) => each !== id);
      setFailure((current) => (current?.place === id ? null : current));
    };
  }, []);

  const actions = useMemo(
    () => ({ show, clear, isHere, hasDialog, registerDialog }),
    [show, clear, isHere, hasDialog, registerDialog],
  );
  return (
    <ActionsContext.Provider value={actions}>
      <FailureContext.Provider value={failure}>
        {children}
        <FailureDialog
          failure={failure?.place === OWN ? failure : null}
          focusFallbackId={focusFallbackId}
          onClose={() => {
            setFailure(null);
          }}
        />
      </FailureContext.Provider>
    </ActionsContext.Provider>
  );
}

/**
 * 오류 대화상자. 제목과 이유는 대화상자의 이름과 설명이라 열릴 때 한 번 읽힌다(`announce`로 또 읽지 않는다).
 * 닫으면 연 자리(누른 버튼)로 초점이 돌아간다. 그 버튼이 사라졌으면 알림 영역의 닫기와 같이 본문으로 옮긴다.
 */
function FailureDialog({
  failure,
  focusFallbackId,
  onClose,
}: {
  failure: Failure | null;
  focusFallbackId: string;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const common = useKaslT();
  const open = failure !== null;
  useLayoutEffect(() => {
    if (!open) return undefined;
    // 안쪽 대화상자의 정리(초점 되돌리기)가 먼저 돈다
    return () => {
      const { activeElement } = document;
      if (activeElement !== null && activeElement !== document.body) return;
      const fallback = document.getElementById(focusFallbackId);
      if (fallback !== null) focusByCode(fallback, { preventScroll: true });
    };
  }, [open, focusFallbackId]);
  return (
    <Dialog
      open={open}
      onClose={onClose}
      role="alertdialog"
      title={failure?.title ?? t('kasl.failure.title')}
      description={failure?.message}
      footer={
        <Button variant="primary" onClick={onClose}>
          {common('kasl.dialog.close')}
        </Button>
      }
    />
  );
}

/** `AdminDialog`가 쓴다: 자기가 열려 있는 동안 그 안에 보일 실패. 관리자 배치 밖이면 늘 null */
export function useFailureInDialog(open: boolean): Failure | null {
  const id = useId();
  const registerDialog = useContext(ActionsContext)?.registerDialog;
  const failure = useContext(FailureContext);
  useLayoutEffect(() => (open ? registerDialog?.(id) : undefined), [open, registerDialog, id]);
  return open && failure?.place === id ? failure : null;
}

/**
 * 앞에서 난 실패를 지우는 함수. 대화상자 안에 보인 실패는 칸을 고치면 저절로 사라지므로(`AdminDialog`), 같은 대화상자에서 다른 동작을
 * 시작할 때만 부른다: 앞 동작의 "저장하지 못했습니다"와 새 동작의 결과가 함께 보이지 않게 한다. 관리자 배치 밖에서는 아무 일도 하지 않는다
 */
export function useClearFailure(): () => void {
  return useContext(ActionsContext)?.clear ?? noop;
}

/** `useActionStatus`가 쓴다: 상태 줄이 화면에서 사라진 뒤에 난 실패를 알릴 곳. 관리자 배치 밖이면 null */
export function useFailureActions(): FailureActions | null {
  return useContext(ActionsContext);
}

/**
 * 버튼 아래에 상태 줄이 없는 동작(목록 행의 [삭제]·[처리] 등)이 실패했을 때 이유를 보인다.
 *
 * ```tsx
 * const showFailure = useShowFailure();
 * api.remove(row.id).then(() => { … }, showFailure);
 * // 화면이 정한 글, 409를 받고 이미 다시 불러왔을 때
 * showFailure(t('site.notice.locked'));
 * showFailure(error, { reloaded: true });
 * ```
 *
 * - 오류 대화상자로 보인다. 닫으면 누른 버튼으로 초점이 돌아가고 화면은 스크롤되지 않는다.
 * - 관리자 대화상자(`AdminDialog`, `ConfirmDialog` 등)가 열려 있으면 겹쳐 띄우지 않고 그 안에 보인다. 그 대화상자를 닫을지는
 *   화면이 정한다: 실패를 알리면서 함께 닫으면 오류 대화상자가 뜬다.
 * - 사용자가 이미 다른 화면으로 갔으면 대화상자로 막지 않고 본문 위 알림으로 알린다.
 * - 버튼 아래에 상태 줄이 있으면 이것 대신 `useActionStatus().fail`을 쓴다.
 */
export function useShowFailure(): ShowFailure {
  const actions = useContext(ActionsContext);
  if (actions === null) throw new Error('FailureProvider(AdminLayout) 밖에서는 쓸 수 없습니다');
  const { show } = actions;
  const { pathname } = useLocation();
  return useCallback(
    (cause, options) => {
      show(pathname, cause, options);
    },
    [show, pathname],
  );
}
