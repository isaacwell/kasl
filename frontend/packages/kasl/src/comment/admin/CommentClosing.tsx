import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { useShowFailure } from '../../admin/Failure.tsx';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { AdminDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { RadioGroupField, TextAreaField } from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, TextLink } from '../../admin/Button.tsx';
import type { PostCommentStatusProps } from '../../admin/extensions.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  COMMENTS_MENU,
  COMMENT_SETTINGS_MENU,
  COMMENT_SETTINGS_PATH,
  type CommentClosedMode,
  type CommentThread,
  adminThreadUrl,
  commentThreadPath,
  useCommentAdminApi,
} from './api.ts';
import { useCommentAdminT } from './messages/index.ts';
import { useReasonHelp } from '../../admin/reason-help.ts';

/** 닫는 방식 (열림 제외) */
type CloseMode = Exclude<CommentClosedMode, 'OPEN'>;

const REASON_MAX = 500;

/**
 * 글의 댓글 상태 한 줄의 글: "쓸 수 있음", "닫힘 — 새 댓글만 막음", "닫힘 — 기존 댓글도 숨김", 댓글 설정이 받지 않게 정한 글이면
 * "받지 않음(댓글 설정)". 색이 아니라 글로 구분한다 (1.4.1)
 */
export function useClosedStateText(): (thread: CommentThread) => string {
  const t = useCommentAdminT();
  return (thread) =>
    thread.accepting
      ? t(`kasl.comments.close.state.${thread.mode}`)
      : t('kasl.comments.close.state.notAccepting');
}

interface CloseCommentsDialogProps {
  busy: boolean;
  /** 서버가 돌려준 이유 칸의 오류 */
  serverError: string | undefined;
  onConfirm: (mode: CloseMode, reason: string) => void;
  onCancel: () => void;
}

/**
 * [댓글 닫기] 대화상자: 방식(새 댓글만 막기(기본) / 기존 댓글도 숨기기)과 이유(필수, 감사 기록에 남는다).
 * 열려 있는 동안만 그린다: 닫으면 고른 방식과 입력한 이유도 사라진다. 이유가 비면 칸 옆 글로 알리고 초점을 칸으로 돌린다. 입력한 글은 지우지 않는다.
 */
function CloseCommentsDialog({ busy, serverError, onConfirm, onCancel }: CloseCommentsDialogProps) {
  const t = useCommentAdminT();
  const reasonHelp = useReasonHelp();
  const [mode, setMode] = useState<CloseMode>('NEW_ONLY');
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string>();
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const formId = useId();
  const radioName = useId();
  const shownError = error ?? serverError;

  const guard = useCloseGuard(busy, onCancel);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const trimmed = reason.trim();
    if (trimmed === '') {
      setError(t('kasl.comments.close.reason.required'));
      if (reasonRef.current !== null) focusByCode(reasonRef.current);
      return;
    }
    setError(undefined);
    onConfirm(mode, trimmed);
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.comments.close.dialog.title')}
      description={t('kasl.comments.close.dialog.body')}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.comments.close.action')}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit} className="flex flex-col gap-6">
        <RadioGroupField
          label={t('kasl.comments.close.mode')}
          moreHelp={t('kasl.comments.close.mode.more')}
          name={radioName}
          required
          value={mode}
          onChange={(value) => {
            setMode(value === 'HIDE_ALL' ? 'HIDE_ALL' : 'NEW_ONLY');
          }}
          options={[
            {
              value: 'NEW_ONLY',
              label: t('kasl.comments.close.mode.NEW_ONLY'),
              help: t('kasl.comments.close.mode.NEW_ONLY.help'),
            },
            {
              value: 'HIDE_ALL',
              label: t('kasl.comments.close.mode.HIDE_ALL'),
              help: t('kasl.comments.close.mode.HIDE_ALL.help'),
            },
          ]}
        />
        <TextAreaField
          label={t('kasl.comments.close.reason')}
          help={reasonHelp(t('kasl.comments.close.reason.example'))}
          required
          rows={3}
          maxLength={REASON_MAX}
          value={reason}
          error={shownError}
          inputRef={reasonRef}
          autoComplete="off"
          onChange={(value) => {
            setReason(value);
            setError(undefined);
          }}
        />
      </form>
    </AdminDialog>
  );
}

export interface ThreadClosing {
  /** [댓글 닫기] 또는 [댓글 다시 열기] 버튼과 그 아래 상태 줄. 권한이 없거나 댓글을 받지 않는 글이면 버튼 대신 이유 글 */
  controls: ReactNode;
  /** 화면에 함께 그린다(닫기 대화상자) */
  dialog: ReactNode;
}

/**
 * 글의 댓글 닫기·다시 열기. 글 편집 화면의 "댓글" 구역과 글별 댓글 화면이 함께 쓴다.
 * 결과는 같은 화면에 머물므로 버튼 아래 상태 줄이 알리고, 실패도 상태 줄이 알린다. 닫기의 실패는 열려 있는
 * 대화상자 안에 보인다(이유 칸의 서버 오류는 그 칸 옆).
 * 다시 열기는 묻지 않고 바로 한다(되돌리는 동작이고 지워지는 것이 없다).
 */
export function useThreadClosing(type: string, id: number, thread: CommentThread): ThreadClosing {
  const t = useCommentAdminT();
  const api = useCommentAdminApi();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const canUpdate = useCan(`${COMMENTS_MENU}:UPDATE`);
  const canOpenSettings = useCan(`${COMMENT_SETTINGS_MENU}:VIEW`);
  const status = useActionStatus();
  const [dialogOpen, setDialogOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [serverError, setServerError] = useState<string>();
  const buttonRef = useRef<HTMLButtonElement>(null);
  const focusAfterRender = useFocusAfterRender();

  const send = (mode: CommentClosedMode, reason?: string) => {
    if (busy) return;
    setBusy(true);
    setServerError(undefined);
    status.start(t('kasl.content.working'));
    api
      .setClosed(type, id, reason === undefined ? { mode } : { mode, reason })
      .then(
        (updated) => {
          queryClient.setQueryData(apiKey(adminThreadUrl(type, id)), updated);
          setDialogOpen(false);
          status.succeed((time) =>
            t(
              updated.closed
                ? 'kasl.comments.close.done.closed'
                : 'kasl.comments.close.done.opened',
              { time },
            ),
          );
          // 누른 버튼이 [댓글 닫기] ↔ [댓글 다시 열기]로 바뀐다: 대화상자가 닫힌 렌더 뒤에 초점을 그 버튼에 둔다
          focusAfterRender(buttonRef);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<{ reason: string }>(error);
          if (fields?.reason !== undefined) {
            setServerError(fields.reason);
            status.reset();
            return;
          }
          // 닫기는 열려 있는 대화상자 안에, 다시 열기는 누른 버튼 아래 상태 줄에 보인다
          if (mode === 'OPEN') {
            status.fail(error, { as: 'action' });
            return;
          }
          status.reset();
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  // 댓글 설정이 받지 않게 정한 글은 닫거나 열어도 방문자 화면이 달라지지 않는다: 버튼 대신 어디서 정한 것인지 알린다
  const controls = !thread.accepting ? (
    <>
      <p>{t('kasl.comments.close.notAccepting')}</p>
      {canOpenSettings && (
        <p>
          <TextLink to={COMMENT_SETTINGS_PATH}>
            {t('kasl.commentSettings.boardSummary.change')}
          </TextLink>
        </p>
      )}
    </>
  ) : canUpdate ? (
    <div className="flex flex-col gap-2">
      <div>
        <Button
          ref={buttonRef}
          aria-disabled={busy ? true : undefined}
          onClick={() => {
            if (busy) return;
            if (thread.closed) send('OPEN');
            else {
              setServerError(undefined);
              setDialogOpen(true);
            }
          }}
        >
          {t(thread.closed ? 'kasl.comments.close.reopen' : 'kasl.comments.close.action')}
        </Button>
      </div>
      <ActionStatus state={status.state} />
    </div>
  ) : (
    <p className="text-text-muted">{t('kasl.comments.close.noPermission')}</p>
  );

  const dialog = dialogOpen && (
    <CloseCommentsDialog
      busy={busy}
      serverError={serverError}
      onConfirm={(mode, reason) => {
        send(mode, reason);
      }}
      onCancel={() => {
        setDialogOpen(false);
      }}
    />
  );
  return { controls, dialog };
}

/** 닫힌 글의 이유와 시각 줄. 열렸거나 댓글 설정이 받지 않게 정한 글이면 아무것도 그리지 않는다 */
export function ClosedDetail({ thread }: { thread: CommentThread }) {
  const t = useCommentAdminT();
  const locale = useLocale();
  if (!thread.closed || !thread.accepting) return null;
  return (
    <>
      {thread.reason !== null && (
        <p>{t('kasl.comments.close.reasonShown', { reason: thread.reason })}</p>
      )}
      {thread.closedAt !== null && (
        <p className="text-text-muted">
          {t('kasl.comments.close.at', { at: formatDateTime(thread.closedAt, locale) })}
        </p>
      )}
    </>
  );
}

/** 글별 댓글 화면의 닫힌 이유·시각과 [댓글 닫기]·[댓글 다시 열기] */
export function ThreadCloseControls({
  type,
  id,
  thread,
}: {
  type: string;
  id: number;
  thread: CommentThread;
}) {
  const closing = useThreadClosing(type, id, thread);
  return (
    <div className="mb-4 flex flex-col gap-2">
      <ClosedDetail thread={thread} />
      {closing.controls}
      {closing.dialog}
    </div>
  );
}

/**
 * 글 편집 화면의 게시 설정 단에 놓는 "댓글" 구역 (`PostCommentStatusSlot`). 그 글의 댓글 상태와 [댓글 닫기]·[댓글 다시 열기],
 * 글별 댓글 화면으로 가는 링크. 그 종류가 댓글 대상이 아니거나(404) 댓글 관리를 볼 권한이 없으면(403) 아무것도 그리지 않는다
 * (글 편집을 막지 않는다).
 */
export function PostCommentStatus({ type, id, headingLevel = 3 }: PostCommentStatusProps) {
  const api = useCommentAdminApi();
  const canView = useCan(`${COMMENTS_MENU}:VIEW`);
  const thread = useQuery({
    queryKey: apiKey(adminThreadUrl(type, id)),
    queryFn: ({ signal }) => api.thread(type, id, { signal }),
    enabled: canView,
    retry: false,
  });
  if (!canView || !thread.isSuccess) return null;
  return (
    <PostCommentStatusView type={type} id={id} thread={thread.data} headingLevel={headingLevel} />
  );
}

function PostCommentStatusView({
  type,
  id,
  thread,
  headingLevel,
}: {
  type: string;
  id: number;
  thread: CommentThread;
  headingLevel: 2 | 3;
}) {
  const t = useCommentAdminT();
  const headingId = useId();
  const Heading = `h${headingLevel}` as const;
  const stateText = useClosedStateText();
  const closing = useThreadClosing(type, id, thread);
  return (
    <section
      aria-labelledby={headingId}
      className="flex flex-col gap-2"
      data-kasl-post-comments={thread.mode}
    >
      <Heading id={headingId} className="text-lg font-bold">
        {t('kasl.comments.close.heading')}
      </Heading>
      <p>
        <span className="font-semibold">{stateText(thread)}</span>
        {' · '}
        {t('kasl.comments.thread.publicCount', { count: thread.publicCount })}
      </p>
      <ClosedDetail thread={thread} />
      {closing.controls}
      <p>
        <TextLink to={commentThreadPath(type, id)}>{t('kasl.comments.close.viewThread')}</TextLink>
      </p>
      {closing.dialog}
    </section>
  );
}
