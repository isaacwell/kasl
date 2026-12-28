import { useKaslAdminT } from './messages/index.ts';
import {
  type ReactNode,
  createContext,
  useCallback,
  useContext,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useLocation } from 'react-router';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { Notice, type NoticeTone } from '../ui/Alert.tsx';
import { TextLink } from '../ui/Button.tsx';

// 관리자 코드가 알림 상자를 알림 영역과 같은 곳에서 가져오게 다시 내보낸다. 구현은 기본 UI(`@isaacwell/kasl/ui`)에 있다
export { type NoticeProps, type NoticeTone, Notice } from '../ui/Alert.tsx';

interface PageNotice {
  id: number;
  tone: NoticeTone;
  message: string;
  link: NoticeLink | undefined;
  /** 남은 페이지 이동 횟수. 0이면 다음 이동에서 지운다 */
  survives: number;
  /** 앞 화면에서 남겨 온 알림인지 */
  carried: boolean;
}

/** 알림에 붙이는 바깥 링크(새 창). 공개한 글이나 시행한 처리방침을 홈페이지에서 바로 확인하게 한다 */
export interface NoticeLink {
  href: string;
  label: string;
}

interface NotifyBaseOptions {
  /** 알림 아래의 링크(새 창으로 연다) */
  link?: NoticeLink | undefined;
}

/**
 * `useNotify`의 선택 사항. 오류와 주의(`danger`, `warning`)는 다른 화면으로 옮긴 뒤에 보일 때(`keepOnNavigate: true`)만 받는다.
 * 같은 화면에서 난 오류를 화면 맨 위에 보이면 버튼을 누른 사람이 그 자리에서 보지 못한다. 그런 오류는 누른 버튼 가까이에 보인다:
 * 상태 줄이 있으면 `useActionStatus().fail`, 없으면 `useShowFailure`.
 */
export type NotifyOptions = NotifyBaseOptions &
  (
    | {
        tone?: Extract<NoticeTone, 'success' | 'info'>;
        /**
         * 바로 다음 페이지 이동 뒤에도 남길지. 저장하고 목록으로 돌아가는 흐름에서 쓴다
         * ("저장했습니다"를 목록 화면에서 보인다).
         */
        keepOnNavigate?: boolean;
      }
    | { tone: Extract<NoticeTone, 'warning' | 'danger'>; keepOnNavigate: true }
  );

/** 알림 영역에 넣는 값. 자리를 떠난 뒤에 난 오류는 `Failure.tsx`만 이 모양으로 넣는다 */
interface AnyNotifyOptions extends NotifyBaseOptions {
  tone?: NoticeTone;
  keepOnNavigate?: boolean;
}

interface NoticeContextValue {
  notices: readonly PageNotice[];
  notify: (message: string, options?: AnyNotifyOptions) => void;
  dismiss: (id: number) => void;
  /** 앞 화면에서 남겨 온 결과를 지운다 */
  clearCarried: () => void;
}

const NoticeContext = createContext<NoticeContextValue | null>(null);

/** 알림 영역의 상태. 관리자 레이아웃이 감싼다. */
export function NoticeProvider({ children }: { children: ReactNode }) {
  const [notices, setNotices] = useState<readonly PageNotice[]>([]);
  const nextId = useRef(1);
  const { pathname } = useLocation();
  const lastPath = useRef(pathname);

  // 페이지를 옮기면 지난 화면의 알림을 지운다(남기기로 한 것은 한 번 더 남긴다). 화면에 그려지기 전에 지운다.
  // 렌더링하는 도중에 지우면 안 된다: 아직 처리하지 않은 갱신이 대기열에 있으면(바꿀 것이 없던 `clearCarried`도 남는다) React는
  // 렌더링 도중의 갱신을 기준 상태에 저장하지 않으므로, 다음에 그릴 때 지운 알림이 되살아난다
  useLayoutEffect(() => {
    if (lastPath.current === pathname) return;
    lastPath.current = pathname;
    setNotices((current) =>
      current
        .filter((notice) => notice.survives > 0)
        .map((notice) => ({ ...notice, survives: notice.survives - 1, carried: true })),
    );
  }, [pathname]);

  const notify = useCallback((message: string, options: AnyNotifyOptions = {}) => {
    const tone = options.tone ?? 'success';
    const id = nextId.current;
    nextId.current += 1;
    // 알림은 하나만 보인다. 새 알림이 앞의 것을 바꾼다(쌓여서 본문을 밀어내지 않게)
    setNotices([
      {
        id,
        tone,
        message,
        link: options.link,
        survives: options.keepOnNavigate === true ? 1 : 0,
        carried: false,
      },
    ]);
    announce(message, tone === 'danger' ? 'assertive' : 'polite');
  }, []);

  const dismiss = useCallback((id: number) => {
    setNotices((current) => current.filter((notice) => notice.id !== id));
  }, []);

  const clearCarried = useCallback(() => {
    setNotices((current) => {
      const left = current.filter(
        ({ carried, tone }) => !carried || tone === 'danger' || tone === 'warning',
      );
      return left.length === current.length ? current : left;
    });
  }, []);

  const value = useMemo(
    () => ({ notices, notify, dismiss, clearCarried }),
    [notices, notify, dismiss, clearCarried],
  );
  return <NoticeContext.Provider value={value}>{children}</NoticeContext.Provider>;
}

function useNoticeContext(): NoticeContextValue {
  const context = useContext(NoticeContext);
  if (context === null) throw new Error('NoticeProvider(AdminLayout) 밖에서는 쓸 수 없습니다');
  return context;
}

const nothing = () => undefined;

/**
 * 앞 화면에서 남겨 온 결과("요청을 등록하고 글을 가렸습니다")를 지운다. 이 화면에서 다음 일을 마치면 그 결과는 이미 지난 일인데, 맨 위에 그대로
 * 있으면 방금 한 일의 결과로 읽힌다. `useActionStatus`가 결과를 보일 때 부른다. 관리자 배치 밖이면 아무것도 하지 않는다
 */
export function useClearCarriedNotices(): () => void {
  return useContext(NoticeContext)?.clearCarried ?? nothing;
}

/**
 * 색조를 가리지 않는 알림. 사용자가 이미 떠난 화면의 동작이 실패했을 때 `Failure.tsx`가 쓴다(누른 버튼이 이 화면에 없다).
 * 화면에서는 `useNotify`를 쓴다.
 */
export function useNotifyLeft(): (message: string, options?: AnyNotifyOptions) => void {
  return useNoticeContext().notify;
}

/**
 * 작업 결과를 알린다: 본문 위 알림 영역에 글로 보이고 `aria-live`로 읽힌다 (저장 완료 등, KWCAG 8.2.1).
 *
 * 성공과, 다른 화면으로 옮긴 뒤에 보일 결과에 쓴다. 이 화면에서 난 오류는 받지 않는다(`NotifyOptions`): 누른 버튼 가까이에
 * 보인다(`useActionStatus().fail`, `useShowFailure`).
 *
 * 토스트를 쓰지 않는 이유: 떠 있는 알림은 내용을 덮고, 저절로 사라지면 읽기 전에 놓친다(6.2.1 응답시간 조절).
 * 그래서 알림은 **저절로 사라지지 않는다.** 닫기 버튼을 누르거나, 새 알림이 오거나, 페이지를 옮기면 사라진다.
 */
export function useNotify(): (message: string, options?: NotifyOptions) => void {
  return useNoticeContext().notify;
}

/**
 * 알림 영역. 관리자 레이아웃이 본문 맨 위에 둔다. 알림이 없으면 아무것도 그리지 않는다.
 * 알림이 와도 창을 옮기지 않는다: 버튼을 누른 사람이 자리를 잃는다. 그래서 이 화면의 오류는 여기에 보이지 않는다.
 */
export function NoticeArea({ focusFallbackId }: { focusFallbackId: string }) {
  const t = useKaslAdminT();
  const { notices, dismiss } = useNoticeContext();
  if (notices.length === 0) return null;
  return (
    <section
      aria-label={t('kasl.notice.region')}
      className="mb-4 flex flex-col gap-2"
      data-kasl-notice-area=""
    >
      {notices.map((notice) => (
        <Notice
          key={notice.id}
          tone={notice.tone}
          {...(notice.link === undefined
            ? {}
            : {
                actions: (
                  <TextLink href={notice.link.href} newWindow data-kasl-notice-link="">
                    {notice.link.label}
                  </TextLink>
                ),
              })}
          onDismiss={() => {
            // 닫기 버튼이 사라지면 초점이 body로 떨어진다. 먼저 본문으로 옮긴다
            const fallback = document.getElementById(focusFallbackId);
            if (fallback !== null) focusByCode(fallback);
            dismiss(notice.id);
          }}
        >
          {notice.message}
        </Notice>
      ))}
    </section>
  );
}
