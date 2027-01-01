import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import {
  type ReactNode,
  type RefObject,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useBlocker } from 'react-router';
import { type ApiError, isConflict } from '../../api/errors.ts';
import { announce } from '../../headless/a11y/live-region.tsx';
import { type FormErrors } from '../../headless/form.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { type ActionState, ActionStatus, type ActionStatusControl } from '../ActionStatus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { LOGIN_PATH } from '../auth/AuthProvider.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { useShowFailure } from '../Failure.tsx';
import { describeManageError, reloadedResultsShown } from '../manage/actions.ts';
import { Notice, useNotify } from '../Notice.tsx';
import {
  bodyErrorFromApi,
  describeBodyError,
  descriptionRequiredCount,
  isDescriptionRequired,
} from './body.ts';
import type { BodyFieldHandle } from './BodyField.tsx';

export interface ConflictNoticeProps {
  /** 서버가 말한 실패 이유(`conflictReason`). 없으면 일반 문구("다른 관리자가 먼저 수정했습니다.") */
  reason?: string | undefined;
  /** [최신 내용 다시 불러오기]를 눌렀을 때. 없으면 버튼을 그리지 않는다 */
  onReload?: (() => void) | undefined;
}

/**
 * 409의 실패 이유: 서버의 글(`detail`), 없으면 일반 문구다. 화면이 한 일과 할 일은 `kasl.content.conflict.body`가 말한다.
 */
export function conflictReason(error: ApiError, t: ReturnType<typeof useKaslAdminT>): string {
  return error.detail ?? t('kasl.content.conflict.title');
}

/**
 * 저장 버튼 아래 상태 줄에 보일 409의 글: 서버가 말한 이유와, 화면 위쪽 안내(`ConflictNotice`)의 버튼으로 할 일.
 * 안내 상자는 폼 위에 있어 긴 폼의 아래에서 [저장]을 누른 사람에게는 보이지 않는다.
 */
export function conflictStatusText(error: ApiError, t: ReturnType<typeof useKaslAdminT>): string {
  return `${conflictReason(error, t)} ${t('kasl.content.conflict.status')}`;
}

/**
 * 다른 관리자가 먼저 고쳤을 때(409 `conflict`)의 안내. 제목은 서버가 말한 이유이고 본문은 화면이 할 일이다.
 * 저절로 덮어쓰지도, 저절로 다시 불러오지도 않는다: 입력 중인 내용을 잃지 않게 사용자가 누를 때만 불러온다.
 */
export function ConflictNotice({ reason, onReload }: ConflictNoticeProps) {
  const t = useKaslAdminT();
  return (
    <Notice
      tone="danger"
      title={reason ?? t('kasl.content.conflict.title')}
      actions={
        onReload !== undefined && (
          <Button size="sm" onClick={onReload}>
            {t('kasl.content.conflict.reload')}
          </Button>
        )
      }
    >
      {t('kasl.content.conflict.body')}
    </Notice>
  );
}

/**
 * 편집 화면의 [최신 내용 다시 불러오기]. 최신 내용을 받아 화면에 반영한 뒤에만 `onLoaded`(폼을 새로 만들기)를 부른다.
 * 반영되기 전에 부르면 목록 화면이 조회한 항목을 받아 여는 수정 대화상자처럼 값을 상위 컴포넌트에서 받는 폼이 이전 버전으로 다시
 * 만들어져, 저장하면 또 409를 받는다. `refetch()`의 결과도 넘긴다: 폼의 값을 직접 채우는 화면은 화면의 값이 아니라 그 `data`를 쓴다.
 * 받지 못하면 폼과 입력한 내용을 그대로 두고 까닭을 알린다: `refetch()`는 실패해도 던지지 않으므로 그 뒤에 폼을 새로 만들면
 * 옛 내용으로 덮여 입력한 내용을 말없이 잃는다.
 * 폼을 새로 만들면 누른 버튼(안내 상자)이 사라지므로 초점을 본문으로 옮긴다. 대화상자의 폼이면 옮기지 않는다: 본문은 대화상자
 * 뒤에 있고, 새로 만든 대화상자가 첫 입력란으로 초점을 옮긴다.
 *
 * ```tsx
 * const reloadLatest = useReloadLatest();
 * onReload={() => reloadLatest(post, () => setReloads((count) => count + 1))}
 * // 받은 내용으로 폼을 채울 때
 * onReload={() => reloadLatest(list, ({ data }) => setOpened(data?.find((each) => each.id === opened.id)))}
 * ```
 */
export function useReloadLatest(): <Result>(
  query: { refetch: (options: { throwOnError: true }) => Promise<Result> },
  onLoaded: (result: Result) => void,
) => void {
  const showFailure = useShowFailure();
  const focusAfterRender = useFocusAfterRender();
  return useCallback(
    (query, onLoaded) => {
      query.refetch({ throwOnError: true }).then(
        async (result) => {
          await reloadedResultsShown();
          onLoaded(result);
          focusAfterRender(() => {
            const main = document.getElementById(ADMIN_MAIN_ID);
            return main?.closest('[inert]') === null ? main : null;
          });
        },
        (error: unknown) => {
          showFailure(error);
        },
      );
    },
    [showFailure, focusAfterRender],
  );
}

export interface LeaveGuard {
  /** 화면에 함께 그린다(나가기 확인 대화상자) */
  dialog: ReactNode;
  /**
   * 다음 이동 한 번은 묻지 않는다. 저장에 성공한 뒤 목록으로 옮기기 직전에 부른다
   * (그 순간의 화면은 아직 "저장하지 않은 변경 있음"으로 그려져 있다).
   */
  allowNext: () => void;
}

/**
 * 저장하지 않은 변경이 있을 때의 나가기 경고.
 *
 * - 창을 닫거나 새로 고칠 때: 브라우저의 `beforeunload` 확인(문구는 브라우저가 정한다).
 * - 화면 안의 이동(메뉴, 링크, 뒤로 가기): 이동을 멈추고 확인 대화상자로 묻는다. [계속 편집]이 처음 초점이다.
 * - 같은 화면 안에서 쿼리만 바뀌는 이동과 로그인 화면으로 가는 이동(세션이 끝났을 때)은 막지 않는다.
 *   쿼리가 바뀌면 입력한 내용이 사라지는 화면은 그 쿼리의 이름을 `query`로 준다(초안 작성 도우미는 문서의 종류를 고르는
 *   `{ query: ['kind'] }`). 쿼리가 바뀌어도 입력이 남는 화면(탭, 목록의 페이지)에는 주지 않는다: 잃는 것이 없는데 묻게 된다.
 *
 * 관리자 앱의 라우터(`createBrowserRouter`) 안에서만 쓸 수 있다.
 *
 * ```tsx
 * const leave = useLeaveGuard(dirty);
 * // 저장 성공 뒤: leave.allowNext(); navigate('/notices');
 * return <>{…}{leave.dialog}</>;
 * ```
 */
export function useLeaveGuard(
  dirty: boolean,
  options: { query?: readonly string[] } = {},
): LeaveGuard {
  const query = options.query ?? [];
  const t = useKaslAdminT();
  const state = useRef({ dirty, allowed: false });
  useEffect(() => {
    state.current.dirty = dirty;
    // 변경이 없어졌으면(저장함, 다시 불러옴) 한 번 허락도 거둔다
    if (!dirty) state.current.allowed = false;
  }, [dirty]);

  const blocker = useBlocker(({ currentLocation, nextLocation }) => {
    if (!state.current.dirty || state.current.allowed) return false;
    if (nextLocation.pathname === LOGIN_PATH) return false;
    if (currentLocation.pathname !== nextLocation.pathname) return true;
    const current = new URLSearchParams(currentLocation.search);
    const next = new URLSearchParams(nextLocation.search);
    return query.some((name) => current.get(name) !== next.get(name));
  });

  useEffect(() => {
    if (!dirty) return undefined;
    const warn = (event: BeforeUnloadEvent) => {
      if (state.current.allowed) return;
      event.preventDefault();
    };
    window.addEventListener('beforeunload', warn);
    return () => {
      window.removeEventListener('beforeunload', warn);
    };
  }, [dirty]);

  const allowNext = useCallback(() => {
    state.current.allowed = true;
  }, []);

  const dialog = (
    <ConfirmDialog
      open={blocker.state === 'blocked'}
      title={t('kasl.content.leave.title')}
      description={t('kasl.content.leave.body')}
      confirmLabel={t('kasl.content.leave.confirm')}
      cancelLabel={t('kasl.content.leave.cancel')}
      danger
      onConfirm={() => {
        blocker.proceed?.();
      }}
      onCancel={() => {
        blocker.reset?.();
      }}
    />
  );
  return { dialog, allowNext };
}

export interface SaveBarProps {
  /** 저장 중인지(`form.submitting`). 저장 버튼을 다시 누르지 못하게 하고 "저장 중"을 알린다 */
  saving: boolean;
  /** 둘째 버튼이 돌아갈 곳의 주소(보통 목록). 저장하지 않은 변경이 있으면 나가기 경고가 묻는다 */
  cancelTo: string;
  /**
   * 둘째 버튼이 돌아갈 곳의 종류. 버튼 글은 이것으로 부품이 정한다(화면마다 "취소"·"목록으로"로 갈리지 않게): `list` "목록으로"(기본),
   * `detail` "상세 화면으로"(상세 화면에서 연 수정·하위 항목 등록), `dashboard` "대시보드로"(목록이 없는 단일 페이지), `original`
   * "원문으로"(번역 만들기). 저장한 뒤에도 남는 버튼이라 "취소"는 쓰지 않는다(저장을 되돌리는 것처럼 읽힌다)
   */
  back?: 'list' | 'detail' | 'dashboard' | 'original';
  /** 저장 버튼의 글. 기본 "저장" */
  saveLabel?: string;
  /** 저장할 권한이 있는지. 없으면 버튼을 쓸 수 없는 상태로 두고 이유를 적는다. 기본 true */
  canSave?: boolean;
  /** 저장·취소 뒤에 놓을 그 밖의 동작(미리보기 링크, 휴지통으로 옮기기 버튼) */
  children?: ReactNode;
  /**
   * 상태 줄의 상태(`useActionStatus().state`). 저장한 뒤 그 화면에 머무는 폼이 준다. 주지 않으면 `saving`만 보인다
   * (저장하고 목록으로 돌아가는 폼은 성공을 목록 화면의 알림 영역이 알린다). 저장하지 못한 이유가 이 줄에 보이므로 서버에 저장하는
   * 폼은 늘 준다(`useSaveFailure`가 같은 상태 줄을 받는다)
   */
  status?: ActionState;
  /**
   * 주면 [저장하고 공개] 버튼을 [저장] 뒤에 둔다(임시 글·새 글). 두 버튼 모두 폼을 제출하고, 누른 버튼을 이 함수로
   * 알린다(`usePublishAfterSave().choose`). 칸에서 Enter를 누르면 앞의 [저장]이 눌린 것으로 친다(공개는 늘 버튼을 눌러서만)
   */
  onChoosePublish?: ((publish: boolean) => void) | undefined;
  /** [저장하고 공개]의 글. 기본 "저장하고 공개" */
  publishLabel?: string;
}

const BACK_LABELS = {
  list: 'kasl.content.save.backToList',
  detail: 'kasl.content.save.backToDetail',
  dashboard: 'kasl.admin.toDashboard',
  original: 'kasl.content.save.backToOriginal',
} as const;

/**
 * 편집 폼의 저장 줄. 폼의 맨 끝에 둔다(제출 버튼은 입력 칸 뒤, KWCAG 5.3.2).
 * 저장 버튼은 `type="submit"`이라 `<form onSubmit>`(`useForm().handleSubmit`)이 저장을 맡는다.
 */
export function SaveBar({
  saving,
  cancelTo,
  saveLabel,
  back = 'list',
  canSave = true,
  children,
  status,
  onChoosePublish,
  publishLabel,
}: SaveBarProps) {
  const t = useKaslAdminT();
  const blocked = saving || !canSave;
  const state: ActionState = saving ? { kind: 'working' } : (status ?? { kind: 'idle' });
  return (
    <div className="border-line flex max-w-none flex-col gap-2 border-t pt-4">
      {!canSave && <p className="text-text-muted">{t('kasl.content.save.noPermission')}</p>}
      <div className="flex flex-wrap items-center gap-2">
        <Button
          type="submit"
          variant="primary"
          aria-disabled={blocked ? true : undefined}
          onClick={(event) => {
            // 쓸 수 없는 상태에서는 제출하지 않는다(칸에서 Enter를 눌러도 이 버튼의 누름으로 온다)
            if (blocked) event.preventDefault();
            else onChoosePublish?.(false);
          }}
        >
          {saveLabel ?? t('kasl.content.save.action')}
        </Button>
        {onChoosePublish !== undefined && (
          <Button
            type="submit"
            aria-disabled={blocked ? true : undefined}
            data-kasl-save-publish=""
            onClick={(event) => {
              if (blocked) event.preventDefault();
              else onChoosePublish(true);
            }}
          >
            {publishLabel ?? t('kasl.content.save.andPublish')}
          </Button>
        )}
        <LinkButton to={cancelTo}>{t(BACK_LABELS[back])}</LinkButton>
        {children}
      </div>
      <ActionStatus state={state} />
    </div>
  );
}

export interface PublishAfterSave {
  /** `SaveBar`의 `onChoosePublish`에 넘긴다 */
  choose: (publish: boolean) => void;
  /** 저장(`onSubmit`)의 처음에 부른다: [저장하고 공개]를 눌렀으면 참. 한 번 읽으면 지운다 */
  take: () => boolean;
  /**
   * 저장이 성공한 뒤 공개를 보낸다. 실패하면(설명이 필요한 이미지, 다른 관리자의 수정 등) "저장했지만 공개하지 못했습니다"와
   * 이유를 저장 버튼 아래 상태 줄에 보이고 거짓을 돌려준다(저장은 이미 됐다). 새 글을 만든 뒤라 화면을 옮기면
   * `keepOnNavigate`를 준다: 옮긴 화면의 알림 영역이 알린다
   */
  publish: (
    send: () => Promise<unknown>,
    options?: { keepOnNavigate?: boolean },
  ) => Promise<boolean>;
}

/**
 * [저장하고 공개]: 누른 버튼을 기억했다가 저장이 성공하면 이어서 공개한다.
 *
 * ```tsx
 * const status = useActionStatus();
 * const publishAfter = usePublishAfterSave(status);
 * onSubmit: async (values) => {
 *   const publish = publishAfter.take();
 *   const saved = await api.update(id, …);
 *   if (publish) accept(await api.changeStatus(id, { status: 'PUBLISHED', version: saved.version }));
 * }
 * <SaveBar onChoosePublish={post.status === 'DRAFT' ? publishAfter.choose : undefined} … />
 * ```
 */
export function usePublishAfterSave(status: ActionStatusControl): PublishAfterSave {
  const t = useKaslAdminT();
  const notify = useNotify();
  const chosen = useRef(false);
  return useMemo(
    () => ({
      choose: (publish: boolean) => {
        chosen.current = publish;
      },
      take: () => {
        const publish = chosen.current;
        chosen.current = false;
        return publish;
      },
      publish: async (send: () => Promise<unknown>, options?: { keepOnNavigate?: boolean }) => {
        try {
          await send();
          return true;
        } catch (error) {
          const text = t('kasl.content.save.savedNotPublished', {
            reason: publishFailureReason(error, t),
          });
          if (options?.keepOnNavigate === true) {
            notify(text, { tone: 'danger', keepOnNavigate: true });
          } else status.fail(text, { as: 'whole' });
          return false;
        }
      },
    }),
    [notify, status, t],
  );
}

/** 공개하지 못한 이유 한 문장 */
function publishFailureReason(error: unknown, t: ReturnType<typeof useKaslAdminT>): string {
  if (isDescriptionRequired(error)) {
    const count = descriptionRequiredCount(error);
    return count === null
      ? t('kasl.content.publish.descriptionRequired.unknown')
      : t('kasl.content.publish.descriptionRequired', { count });
  }
  if (isConflict(error)) return conflictReason(error, t);
  return describeManageError(error, t)?.message ?? t('kasl.action.status.actionFailed');
}

export interface SaveFailureOptions<Values> {
  /**
   * 저장 버튼 아래 상태 줄(`useActionStatus()`). 저장하지 못한 이유를 여기에 보인다. `<SaveBar status={status.state} />`에도 준다
   */
  status: ActionStatusControl;
  /** 요청에서 본문의 필드 이름. 기본 `body` */
  bodyField?: string;
  /** 본문 칸의 창구. 본문 오류가 나면 그리로 초점을 옮기고, 저장에 성공하면 탭에 자동 저장한 작성분을 지운다 */
  body?: RefObject<BodyFieldHandle | null>;
  /**
   * 화면에 칸이 있는 필드 이름. 주면 그 밖의 필드에서 난 서버 오류(화면에 보일 자리가 없다)를 상태 줄에 보인다.
   * 주지 않으면 서버가 준 칸 오류를 모두 폼 오류로 돌려준다.
   */
  fields?: readonly (keyof Values & string)[];
}

export interface SaveFailure<Values> {
  /** 본문 칸 아래에 보일 서버 오류. `<BodyField error={…}>`에 넘긴다 */
  bodyError: string | undefined;
  /** 다른 관리자가 먼저 고쳤는지(409 `conflict`). 참이면 `<ConflictNotice reason={conflictReason}>`를 보인다 */
  conflict: boolean;
  /** 409의 이유(서버의 글). `conflict`가 거짓이면 undefined */
  conflictReason: string | undefined;
  /**
   * 저장을 실행하고 실패를 종류별로 잇는다. `useForm`의 `onSubmit`이 그대로 돌려주면 된다:
   * 칸 오류는 폼 오류로 돌려주고(오류 요약과 첫 오류 칸 초점은 `useForm`이 한다), 그 밖의 실패는 여기서 안내한다.
   */
  run: (save: () => Promise<void>) => Promise<FormErrors<Values> | undefined>;
  /** 안내를 지운다(최신 내용을 다시 불러온 뒤) */
  clear: () => void;
}

/**
 * 저장 실패를 화면에 잇는다.
 *
 * | 서버 응답 | 화면 |
 * | --- | --- |
 * | 400 `validation`, 칸 오류 | 폼 오류(칸 옆 글자, 첫 오류 칸으로 초점) |
 * | 400 `validation`, `<본문>.html`·`<본문>.images` | 본문 칸 아래의 오류(`bodyError`) |
 * | 409 `description-required` (공개 중인 글에 설명이 필요한 이미지) | 본문 칸 아래의 오류(`imageCount`개), 그 이미지로 이동 |
 * | 409 `conflict` | `conflict`가 참: [최신 내용 다시 불러오기] 안내. 입력한 내용은 그대로 둔다 |
 * | 그 밖 | 저장 버튼 아래 상태 줄의 이유 |
 *
 * 칸이나 안내 상자가 이유를 알리는 실패에도 상태 줄은 저장하지 못했음을 보인다.
 *
 * ```tsx
 * const status = useActionStatus();
 * const failure = useSaveFailure<Values>({ status, body: bodyRef });
 * const form = useForm<Values>({
 *   initialValues,
 *   onSubmit: (values) => failure.run(async () => { await api.update(id, toRequest(values)); }),
 * });
 * ```
 */
export function useSaveFailure<Values extends object>(
  options: SaveFailureOptions<Values>,
): SaveFailure<Values> {
  const t = useKaslAdminT();
  const { status } = options;
  const [bodyError, setBodyError] = useState<string>();
  const [conflict, setConflict] = useState<string>();
  const latest = useRef(options);
  useEffect(() => {
    latest.current = options;
  });

  const clear = useCallback(() => {
    setBodyError(undefined);
    setConflict(undefined);
  }, []);

  const run = useCallback(
    async (save: () => Promise<void>): Promise<FormErrors<Values> | undefined> => {
      clear();
      // 저장에 성공한 뒤 화면을 옮기면 본문 칸이 먼저 빠질 수 있어 창구를 미리 잡아 둔다
      const field = latest.current.body?.current;
      try {
        await save();
        // 꺼낸 본문을 저장했으면 탭에 자동 저장한 작성분을 지운다. 본문을 꺼내지 못해 멈췄으면 아무것도 하지 않는다
        field?.saved();
        return undefined;
      } catch (error) {
        const { bodyField = 'body', body, fields } = latest.current;
        const fromServer = fieldErrorsFromApi<Record<string, string>>(error);
        if (fromServer !== undefined) {
          const shown: Record<string, string> = {};
          let orphan: string | undefined;
          for (const [name, message] of Object.entries(fromServer)) {
            if (message === undefined) continue;
            if (name === bodyField || name.startsWith(`${bodyField}.`)) continue;
            if (fields === undefined || (fields as readonly string[]).includes(name)) {
              shown[name] = message;
            } else {
              orphan ??= message;
            }
          }
          const bodyFailure = bodyErrorFromApi(error, bodyField);
          if (bodyFailure !== null) {
            const message = describeBodyError(bodyFailure, t);
            setBodyError(message);
            // 다른 칸에도 오류가 있으면 초점은 폼이 화면에서 가장 앞의 오류 칸으로 옮긴다
            if (Object.keys(shown).length === 0) {
              announce(message, 'assertive');
              body?.current?.focus();
            }
          }
          if (orphan === undefined) status.failAtField();
          else status.fail(orphan);
          return shown as FormErrors<Values>;
        }
        if (isDescriptionRequired(error)) {
          const count = descriptionRequiredCount(error);
          const message =
            count === null
              ? `${error.detail ?? t('kasl.content.publish.descriptionRequired.unknown')} ${t('kasl.content.save.publishedNeedsDescription')}`
              : t('kasl.content.save.publishedNeedsDescription.count', { count });
          setBodyError(message);
          if (body?.current?.goToImageNeedingDescription() === false) {
            // 본문에 그런 이미지가 없다(대표 이미지 등). 초점은 누른 버튼에 남으므로 이유와 볼 곳을 상태 줄이 알린다
            status.fail(`${message} ${t('kasl.content.body.noImageToDescribe')}`, { as: 'whole' });
          } else {
            announce(message, 'assertive');
            status.failAtField();
          }
          return undefined;
        }
        if (isConflict(error)) {
          setConflict(conflictReason(error, t));
          status.fail(conflictStatusText(error, t));
          return undefined;
        }
        status.fail(error);
        return undefined;
      }
    },
    [clear, status, t],
  );

  return useMemo(
    () => ({ bodyError, conflict: conflict !== undefined, conflictReason: conflict, run, clear }),
    [bodyError, conflict, run, clear],
  );
}

export interface MoveToTrashDialogProps {
  open: boolean;
  /** 옮길 글의 이름(제목) */
  name: string;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/**
 * 휴지통으로 옮기기 전의 확인. 공개가 내려가는 것과 되살릴 수 있다는 것을 글로 알린다.
 * 보관 기간은 서버 설정(`kasl.trash.retention`)이라 일수를 적지 않는다. 정확한 날짜는 휴지통 화면에 보인다.
 */
export function MoveToTrashDialog({
  open,
  name,
  busy = false,
  onConfirm,
  onCancel,
}: MoveToTrashDialogProps) {
  const t = useKaslAdminT();
  return (
    <ConfirmDialog
      open={open}
      title={t('kasl.content.trash.title')}
      description={t('kasl.content.trash.body', { name })}
      confirmLabel={t('kasl.content.trash.confirm')}
      busy={busy}
      onConfirm={onConfirm}
      onCancel={onCancel}
    />
  );
}
