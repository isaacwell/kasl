import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { useShowFailure } from '../../admin/Failure.tsx';
import {
  AdminForm,
  SelectField,
  TextAreaField,
  NumberField,
  TextField,
} from '../../admin/AdminForm.tsx';
import { useCan, useMe } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton, TextLink } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../../admin/FilterBar.tsx';
import { keepSize, paginationOf, usePagingParams } from '../../admin/paging.ts';
import { AUDIT_LOGS_PATH } from '../../admin/audit/audit-api.ts';
import { useFilterDraft } from '../../admin/filter-draft.ts';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../../admin/LeaveGuardScope.tsx';
import { useManageAction } from '../../admin/manage/actions.ts';
import { useNotify } from '../../admin/Notice.tsx';
import { SearchPanel } from '../../admin/SearchPanel.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { RETENTION_HOLDS_PATH } from '../../admin/retention/retention-api.ts';
import { hasProblemCode, isApiError } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useRemovedRowFocus, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import {
  ADMIN_COMMENTS_URL,
  type AdminComment,
  type AdminCommentQuery,
  type AdminCommentStatus,
  COMMENTS_GUEST_STATUS_URL,
  COMMENTS_MENU,
  COMMENT_BLOCK_MAX_DAYS,
  COMMENT_BULK_LIMIT,
  COMMENT_SETTINGS_MENU,
  COMMENT_SETTINGS_PATH,
  COMMENT_STATUSES,
  COMMENTS_PATH,
  type CommentAdminAction,
  type CommentAdminReason,
  adminCommentUrl,
  adminCommentsUrl,
  adminThreadUrl,
  commentActions,
  commentPath,
  commentThreadPath,
  useCommentAdminApi,
} from './api.ts';
import { ThreadCloseControls, useClosedStateText } from './CommentClosing.tsx';
import { useCommentAdminT } from './messages/index.ts';
import { type ModerateAction, ModerateDialog, isModerateAction } from './ModerateDialog.tsx';
import { useTypeNames } from '../../admin/type-names.ts';
import {
  CommentStatusBadges,
  GuestBlockedNotice,
  QueryFailed,
  Row,
  Section,
  authorName,
  bodyPreview,
  flagText,
  targetName,
  useGuestStatusQuery,
} from './parts.tsx';

const ALL = '';

/** 신고 처리 화면(`@isaacwell/kasl/moderation/admin`의 `REPORTS_PATH`)과 그 메뉴 */
const REPORTS_PATH = '/reports';
const REPORTS_MENU = 'reports';

/** 신고 상세(`/reports/:id`)나, 번호를 모르면 신고 목록 */
const reportPath = (reportId: number | null | undefined) =>
  reportId === null || reportId === undefined ? REPORTS_PATH : `${REPORTS_PATH}/${reportId}`;

/**
 * 댓글 목록 (`/comments`, 메뉴 `comments`). 처음에는 승인 대기를 보인다(오래된 것부터). 상태를 바꾸면 모든 댓글을 최근 것부터 본다.
 * 내용이나 작성자 닉네임의 일부로 찾을 수 있다(`?q=`. 처음 상태인 승인 대기에서 찾으면 그 안에서만 찾으므로, 상태 칸이 함께 보인다).
 * `?sameVisitorOf=<id>`이면 그 댓글을 쓴 방문자의 댓글만 본다(IP 해시가 남은 동안). 여러 건을 골라 한 번에 처리한다
 * (최대 100건, 건마다 결과). 처리 버튼은 검색 조건과 떨어져 표에 붙어 있다. 검색 조건은 [적용]을 눌러야 바뀐다 (KWCAG 7.2.1).
 */
export function CommentListPage() {
  const t = useCommentAdminT();
  const { typeName, settled: named } = useTypeNames();
  const locale = useLocale();
  const api = useCommentAdminApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const canUpdate = useCan(`${COMMENTS_MENU}:UPDATE`);
  const canDelete = useCan(`${COMMENTS_MENU}:DELETE`);
  const canSettings = useCan(`${COMMENT_SETTINGS_MENU}:VIEW`);
  const [params, setParams] = useSearchParams();
  const paging = usePagingParams();
  const requested = params.get('status') ?? 'PENDING';
  const status: AdminCommentStatus | '' = (COMMENT_STATUSES as readonly string[]).includes(
    requested,
  )
    ? (requested as AdminCommentStatus)
    : ALL;
  const sameVisitorParam = Number(params.get('sameVisitorOf') ?? '');
  const sameVisitorOf =
    Number.isInteger(sameVisitorParam) && sameVisitorParam > 0 ? sameVisitorParam : undefined;
  const q = params.get('q') ?? '';
  const { draft, setDraft, willApply } = useFilterDraft<{ status: string; q: string }>(
    { status, q },
    `${status}|${q}`,
  );
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  const [confirming, setConfirming] = useState<ModerateAction | null>(null);
  const [busy, setBusy] = useState(false);
  // 처리하면 선택이 비워져 누른 버튼이 사라진다
  const [captionRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);

  const query: AdminCommentQuery = {
    status: sameVisitorOf === undefined ? status : ALL,
    page: paging.page,
    size: paging.size,
    ...(sameVisitorOf === undefined ? { q } : { sameVisitorOf }),
  };
  const comments = useQuery({
    queryKey: apiKey(adminCommentsUrl(query)),
    queryFn: ({ signal }) => api.comments(query, { signal }),
    placeholderData: (previous) => previous,
  });

  const guestStatus = useGuestStatusQuery(COMMENTS_GUEST_STATUS_URL);

  const apply = (event: SyntheticEvent) => {
    event.preventDefault();
    setSelected(new Set());
    const text = draft.q.trim();
    willApply(`${draft.status}|${text}`);
    setParams({
      status: draft.status === ALL ? 'all' : draft.status,
      ...(text === '' ? {} : { q: text }),
      ...keepSize(params),
    });
  };

  const selectedItems = (comments.data?.items ?? []).filter((item) =>
    selected.has(String(item.id)),
  );
  /** 고른 댓글 가운데 지금 상태에서 그 처리를 할 수 있는 것(댓글 상세의 버튼과 같은 규칙) */
  const targetsOf = (action: CommentAdminAction) =>
    selectedItems.filter((item) => commentActions(item).includes(action));

  const runBulk = (chosen: CommentAdminAction, reason?: CommentAdminReason) => {
    const ids = targetsOf(chosen).map((item) => item.id);
    const selectedCount = selected.size;
    setBusy(true);
    api
      .bulk(ids, chosen, reason)
      .then(
        async (results) => {
          const ok = results.filter((result) => result.ok).length;
          // 상태가 맞지 않아 보내지 않은 것도 처리하지 못한 것으로 센다
          const failed = selectedCount - ok;
          await queryClient.invalidateQueries({ queryKey: [ADMIN_COMMENTS_URL] });
          setSelected(new Set());
          setConfirming(null);
          focusList();
          const done = t(`kasl.comments.bulk.done.${chosen}`, { ok });
          if (failed === 0) notify(done);
          else {
            const missed = t('kasl.comments.bulk.partial', { failed });
            showFailure(ok === 0 ? missed : `${done} ${missed}`, {
              title: t('kasl.comments.bulk.partial.title'),
            });
          }
        },
        (error: unknown) => {
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const startBulk = (chosen: CommentAdminAction) => {
    if (busy) return;
    if (selected.size > COMMENT_BULK_LIMIT) {
      showFailure(t('kasl.comments.bulk.limit', { max: COMMENT_BULK_LIMIT }));
      return;
    }
    // 숨김과 삭제는 사유를 받는다. 삭제는 되돌릴 수 없다는 것도 함께 확인한다
    if (isModerateAction(chosen)) setConfirming(chosen);
    else runBulk(chosen);
  };

  // 방문자 조건을 지우면 누른 링크가 사라진다
  const filterRef = useRemountFocus<HTMLDivElement>(sameVisitorOf, ADMIN_MAIN_ID);
  if (comments.isPending || !guestStatus.isFetched || !named) return <LoadingState />;
  // 자동 삭제 보류가 덮는 댓글은 일괄 삭제에서 지우지 않는다: 누르기 전에 그 수를 알린다
  const heldSelected = targetsOf('DELETE').filter((item) => item.purgeCheck !== 'FREE').length;
  const bulkActions = (['APPROVE', 'HIDE', 'UNHIDE', 'DELETE'] as const).filter(
    (value) => canUpdate && (value !== 'DELETE' || canDelete),
  );
  // 고른 댓글 어느 것에도 할 수 없는 처리는 보이지 않는다(승인 대기 댓글의 [숨김 해제])
  const possibleActions = bulkActions.filter((value) => targetsOf(value).length > 0);
  /** 확인 대화상자의 글: 처리할 수, 상태가 맞지 않아 빼는 수, 보류가 덮어 지우지 않는 수 */
  const confirmText = (moderate: ModerateAction) => {
    const count = targetsOf(moderate).length;
    const skipped = selected.size - count;
    return [
      t(
        moderate === 'HIDE' ? 'kasl.comments.action.hide.bulk' : 'kasl.comments.action.delete.bulk',
        {
          count,
        },
      ),
      ...(moderate === 'DELETE' && heldSelected > 0
        ? [t('kasl.comments.retention.bulk', { count: heldSelected })]
        : []),
      ...(skipped > 0 ? [t(`kasl.comments.bulk.skip.${moderate}`, { count: skipped })] : []),
    ].join(' ');
  };
  return (
    <>
      <PageHeader
        title={t('kasl.comments.title')}
        description={t('kasl.comments.description')}
        {...(canSettings
          ? {
              actions: (
                <LinkButton to={COMMENT_SETTINGS_PATH}>
                  {t('kasl.comments.settings.link')}
                </LinkButton>
              ),
            }
          : {})}
      />
      <GuestBlockedNotice status={guestStatus.data} />
      <div ref={filterRef} className="contents">
        {sameVisitorOf === undefined ? (
          <AdminForm
            role="search"
            aria-label={t('kasl.comments.filter.form')}
            className="mb-4"
            onSubmit={apply}
          >
            <FilterBar>
              <SelectField
                label={t('kasl.comments.field.status')}
                value={draft.status}
                onChange={(value) => {
                  setDraft({ ...draft, status: value });
                }}
                options={[
                  { value: ALL, label: t('kasl.comments.filter.all') },
                  ...COMMENT_STATUSES.map((value) => ({
                    value,
                    label: t(`kasl.comments.status.${value}`),
                  })),
                ]}
              />
              <TextField
                label={t('kasl.comments.filter.q')}
                help={t('kasl.comments.filter.q.help')}
                type="search"
                autoComplete="off"
                value={draft.q}
                maxLength={100}
                onChange={(value) => {
                  setDraft({ ...draft, q: value });
                }}
              />
              <FilterBarControls>
                <FilterApplyButton />
              </FilterBarControls>
            </FilterBar>
          </AdminForm>
        ) : (
          <SearchPanel title={t('kasl.comments.filter.form')} className="mb-4">
            <p className="flex flex-wrap items-center gap-2">
              {t('kasl.comments.filter.sameVisitor', { id: sameVisitorOf })}
              <TextLink to={COMMENTS_PATH}>{t('kasl.comments.filter.clear')}</TextLink>
            </p>
          </SearchPanel>
        )}
      </div>
      {isLoadFailed(comments) ? (
        <ErrorState onRetry={() => void comments.refetch()} />
      ) : (
        <>
          <DataTable
            busy={comments.isPlaceholderData}
            captionRef={captionRef}
            caption={t('kasl.comments.list.caption')}
            summary={t('kasl.comments.list.summary', { total: comments.data.totalItems })}
            columns={[
              {
                id: 'body',
                header: t('kasl.comments.field.body'),
                rowHeader: true,
                cell: (comment) => (
                  <TextLink to={commentPath(comment.id)}>{bodyPreview(comment, t)}</TextLink>
                ),
              },
              {
                id: 'author',
                nowrap: true,
                header: t('kasl.comments.field.author'),
                cell: (comment) => authorName(comment, t),
              },
              {
                id: 'target',
                header: t('kasl.comments.field.target'),
                cell: (comment) => (
                  <TextLink to={commentThreadPath(comment.ownerType, comment.ownerId)}>
                    {targetName(comment, t, typeName)}
                  </TextLink>
                ),
              },
              {
                // 걸러진 이유 글이 길어질 수 있어 한 줄로 두지 않는다(배지는 저마다 한 줄). 한 줄로 두면 이 열이 폭을 다 가져가
                // 내용·글 열이 몇 글자 폭으로 눌린다
                id: 'status',
                header: t('kasl.comments.field.status'),
                cell: (comment) => (
                  <span className="flex flex-col gap-1">
                    <CommentStatusBadges comment={comment} />
                    {comment.flagReasons.length > 0 && (
                      <span className="text-text-muted">{flagText(comment, t)}</span>
                    )}
                  </span>
                ),
              },
              {
                id: 'createdAt',
                nowrap: true,
                header: t('kasl.comments.field.createdAt'),
                cell: (comment) => formatDateTime(comment.createdAt, locale),
              },
            ]}
            rows={comments.data.items}
            getRowId={(comment) => String(comment.id)}
            getRowName={(comment) => bodyPreview(comment, t, 30)}
            {...(bulkActions.length > 0
              ? {
                  selection: { selected, onChange: setSelected },
                  bulkText: {
                    label: t('kasl.comments.bulk.title'),
                    hint: t('kasl.comments.bulk.hint'),
                    selected: (count) => t('kasl.comments.bulk.selected', { count }),
                  },
                  bulkActions:
                    possibleActions.length === 0
                      ? t('kasl.comments.action.none')
                      : possibleActions.map((value) => (
                          <Button
                            key={value}
                            variant={value === 'DELETE' ? 'danger' : 'secondary'}
                            aria-disabled={busy ? true : undefined}
                            onClick={() => {
                              startBulk(value);
                            }}
                          >
                            {t(`kasl.comments.action.${value}`)}
                          </Button>
                        )),
                }
              : {})}
            empty={
              sameVisitorOf !== undefined
                ? t('kasl.comments.empty')
                : q !== ''
                  ? t('kasl.comments.emptySearch')
                  : status === 'PENDING'
                    ? t('kasl.comments.emptyPending')
                    : t('kasl.comments.empty')
            }
            pagination={{
              ...paginationOf(paging, comments.data, (next) => {
                setSelected(new Set());
                paging.setPage(next);
              }),
              onPageSizeChange: (size) => {
                setSelected(new Set());
                paging.setSize(size);
              },
            }}
          />
        </>
      )}
      <p className="text-text-muted mt-4">{t('kasl.comments.list.pendingNote')}</p>
      <ModerateDialog
        action={confirming}
        description={confirming === null ? '' : confirmText(confirming)}
        busy={busy}
        onConfirm={runBulk}
        onCancel={() => {
          setConfirming(null);
        }}
      />
    </>
  );
}

/**
 * 댓글 상세 (`/comments/:id`). 처리(승인·숨김·숨김 되돌림·삭제), 운영자 답글, 이 방문자 막기, 같은 방문자의 댓글 보기.
 * IP 해시·회원 id·이메일은 서버가 내지 않는다.
 */
export function CommentDetailPage() {
  const t = useCommentAdminT();
  const { typeName, settled: named } = useTypeNames();
  const locale = useLocale();
  const api = useCommentAdminApi();
  const id = Number(useParams()['id']);
  const canUpdate = useCan(`${COMMENTS_MENU}:UPDATE`);
  const canViewReports = useCan(`${REPORTS_MENU}:VIEW`);
  const me = useMe();
  const comment = useQuery({
    queryKey: apiKey(adminCommentUrl(id)),
    queryFn: ({ signal }) => api.comment(id, { signal }),
    enabled: Number.isInteger(id),
  });
  if (!Number.isInteger(id) || isApiError(comment.error, 'not-found')) {
    return (
      <>
        <PageHeader title={t('kasl.comments.detail.title')} />
        <ErrorState description={t('kasl.comments.detail.notFound')} />
      </>
    );
  }
  if (comment.isPending || !named) return <LoadingState />;
  if (isLoadFailed(comment)) {
    return (
      <QueryFailed
        title={t('kasl.comments.detail.title')}
        error={comment.error}
        onRetry={() => void comment.refetch()}
      />
    );
  }
  const data = comment.data;
  return (
    <>
      <PageHeader
        title={t('kasl.comments.detail.title')}
        parent={{ to: COMMENTS_PATH, label: t('kasl.comments.title') }}
      />
      <Section id="kasl-comment-info" title={t('kasl.comments.section.info')}>
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.comments.field.status')}>
            <CommentStatusBadges comment={data} />
            {data.underReport && canViewReports && (
              <TextLink to={reportPath(data.pendingReportId)}>
                {t('kasl.comments.detail.report')}
              </TextLink>
            )}
          </Row>
          {/* 숨기거나 지운 사유는 감사 로그에만 있다: 그 자리로 잇는다 */}
          {(data.status === 'HIDDEN' || data.status === 'DELETED') && (
            <Row label={t('kasl.comments.field.actionReason')}>
              {t('kasl.comments.detail.actionReason')}{' '}
              {me.superAdmin ? (
                <TextLink to={`${AUDIT_LOGS_PATH}?targetType=comment&targetId=${data.id}`}>
                  {t('kasl.comments.detail.actionReason.link')}
                </TextLink>
              ) : (
                t('kasl.comments.detail.actionReason.ask')
              )}
            </Row>
          )}
          {/* 목록과 신고·보류의 대상 찾기에서 이 번호로 찾는다 */}
          <Row label={t('kasl.comments.field.id')}>{data.id}</Row>
          <Row label={t('kasl.comments.field.author')}>{authorName(data, t)}</Row>
          <Row label={t('kasl.comments.field.body')}>
            {data.body ?? t('kasl.comments.body.deleted')}
          </Row>
          <Row label={t('kasl.comments.field.target')}>
            <TextLink to={commentThreadPath(data.ownerType, data.ownerId)}>
              {targetName(data, t, typeName)}
            </TextLink>
            {data.publicPath !== null && (
              <TextLink href={data.publicPath} newWindow>
                {t('kasl.comments.detail.publicPage')}
              </TextLink>
            )}
          </Row>
          {data.parentId !== null && (
            <Row label={t('kasl.comments.field.parent')}>
              <TextLink to={commentPath(data.parentId)}>#{data.parentId}</TextLink>
            </Row>
          )}
          <Row label={t('kasl.comments.field.createdAt')}>
            {formatDateTime(data.createdAt, locale)}
          </Row>
          {data.editedAt !== null && (
            <Row label={t('kasl.comments.field.editedAt')}>
              {formatDateTime(data.editedAt, locale)}
            </Row>
          )}
          {data.flagReasons.length > 0 && (
            <Row label={t('kasl.comments.field.flags')}>{flagText(data, t)}</Row>
          )}
          {data.authorKind === 'GUEST' && (
            <Row label={t('kasl.comments.field.sameVisitor')}>
              {data.visitorKnown ? (
                <TextLink to={`${COMMENTS_PATH}?sameVisitorOf=${data.id}`}>
                  {t('kasl.comments.detail.sameVisitor', { count: data.sameVisitorCount })}
                </TextLink>
              ) : (
                t('kasl.comments.detail.sameVisitor.none')
              )}
            </Row>
          )}
        </dl>
      </Section>
      {/* 원 댓글의 링크로 다른 댓글에 가면 쓰던 글이 그 댓글의 칸에 남지 않게 새로 시작한다 */}
      <LeaveGuardScope key={data.id}>
        {canUpdate && <ActionSection comment={data} />}
        {canUpdate && data.parentId === null && data.status === 'PUBLISHED' && (
          <ReplySection comment={data} />
        )}
        {canUpdate && data.authorKind === 'ADMIN' && data.status !== 'DELETED' && (
          <ReplyEditSection comment={data} />
        )}
        {canUpdate && data.authorKind === 'GUEST' && <BlockSection comment={data} />}
      </LeaveGuardScope>
    </>
  );
}

function ActionSection({ comment }: { comment: AdminComment }) {
  const t = useCommentAdminT();
  const api = useCommentAdminApi();
  const queryClient = useQueryClient();
  const canDelete = useCan(`${COMMENTS_MENU}:DELETE`);
  const me = useMe();
  const [confirming, setConfirming] = useState<ModerateAction | null>(null);
  // 근거가 "기타"인 자동 삭제 보류가 덮는 댓글은 까닭을 받는다. 법적 근거의 보류는 사본이 있어 막지 않는다
  const { busy, run } = useManageAction({
    onConflict: () => {
      setConfirming(null);
      return queryClient.invalidateQueries({ queryKey: apiKey(adminCommentUrl(comment.id)) });
    },
  });
  // 처리하면 상태에 맞는 버튼으로 바뀌어 누른 버튼이 사라진다
  const [headingRef, focusHeading] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  const actions = commentActions(comment).filter((value) => value !== 'DELETE' || canDelete);

  const act = (action: CommentAdminAction, reason?: CommentAdminReason, holdReason?: string) => {
    run(async () => {
      const updated = await api.act(comment.id, action, comment.version, reason, holdReason);
      queryClient.setQueryData(apiKey(adminCommentUrl(comment.id)), updated);
      await queryClient.invalidateQueries({ queryKey: [ADMIN_COMMENTS_URL] });
      setConfirming(null);
      focusHeading();
      return t(`kasl.comments.action.done.${action}`);
    });
  };

  return (
    <Section
      id="kasl-comment-actions"
      title={t('kasl.comments.section.actions')}
      headingRef={headingRef}
    >
      {actions.length === 0 ? (
        <p>{t('kasl.comments.action.none')}</p>
      ) : (
        <>
          {actions.includes('DELETE') && comment.purgeCheck !== 'FREE' && (
            <p className="border-warning bg-warning-surface text-text rounded-card mb-3 border p-3">
              {t(`kasl.comments.retention.${comment.purgeCheck}`)}{' '}
              {me.superAdmin && (
                <Link to={RETENTION_HOLDS_PATH} className="underline">
                  {t('kasl.comments.retention.link')}
                </Link>
              )}
            </p>
          )}
          <div className="flex flex-wrap gap-2">
            {actions.map((action) => (
              <Button
                key={action}
                variant={
                  action === 'DELETE' ? 'danger' : action === 'APPROVE' ? 'primary' : 'secondary'
                }
                aria-disabled={busy ? true : undefined}
                onClick={() => {
                  if (busy) return;
                  if (isModerateAction(action)) setConfirming(action);
                  else act(action);
                }}
              >
                {t(`kasl.comments.action.${action}`)}
              </Button>
            ))}
          </div>
          {(actions.includes('HIDE') || actions.includes('UNHIDE')) &&
            actions.includes('DELETE') && (
              <p className="text-text-muted text-help mt-2 max-w-3xl">
                {t('kasl.comments.action.hideVsDelete')}
              </p>
            )}
        </>
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      <ModerateDialog
        action={confirming}
        description={
          confirming === 'HIDE'
            ? t('kasl.comments.action.hide.description')
            : comment.purgeCheck === 'REASON_REQUIRED'
              ? t('kasl.comments.retention.reasonBody')
              : t('kasl.comments.action.delete.description')
        }
        {...(comment.authorKind === 'ADMIN'
          ? { reasonHelp: t('kasl.comments.reason.help.admin') }
          : {})}
        holdReasonRequired={confirming === 'DELETE' && comment.purgeCheck === 'REASON_REQUIRED'}
        busy={busy}
        onConfirm={act}
        onCancel={() => {
          setConfirming(null);
        }}
      />
    </Section>
  );
}

function ReplySection({ comment }: { comment: AdminComment }) {
  const t = useCommentAdminT();
  const api = useCommentAdminApi();
  const queryClient = useQueryClient();
  const [body, setBody] = useState('');
  useUnsavedInput(body.trim() !== '');
  const [error, setError] = useState<string | undefined>();
  const bodyRef = useRef<HTMLTextAreaElement>(null);
  const status = useActionStatus();
  const { busy, runAt } = useManageAction();

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (body.trim() === '') {
      setError(t('kasl.comments.reply.required'));
      if (bodyRef.current !== null) focusByCode(bodyRef.current);
      return;
    }
    setError(undefined);
    runAt(status, async () => {
      try {
        await api.reply(comment.id, body.trim());
      } catch (failure) {
        const fields = fieldErrorsFromApi<{ body: string }>(failure);
        if (fields?.body !== undefined) {
          setError(fields.body);
          if (bodyRef.current !== null) focusByCode(bodyRef.current);
          return null;
        }
        throw failure;
      }
      setBody('');
      await queryClient.invalidateQueries({ queryKey: [ADMIN_COMMENTS_URL] });
      return t('kasl.comments.reply.done');
    });
  };

  return (
    <Section id="kasl-comment-reply" title={t('kasl.comments.section.reply')}>
      <AdminForm onSubmit={submit}>
        <TextAreaField
          label={t('kasl.comments.reply.body')}
          help={t('kasl.comments.reply.help')}
          required
          rows={4}
          maxLength={3000}
          autoComplete="off"
          value={body}
          error={error}
          inputRef={bodyRef}
          onChange={(value) => {
            setBody(value);
            status.reset();
          }}
        />
        <div>
          <Button type="submit" aria-disabled={busy ? true : undefined}>
            {t('kasl.comments.reply.submit')}
          </Button>
        </div>
        <ActionStatus state={status.state} />
      </AdminForm>
    </Section>
  );
}

/**
 * 운영자 답글 고치기. 처리 중인 신고가 있으면 누르기 전에 막힘과 까닭을 보이고 신고 상세로 잇는다(신고 조회 권한이 있을 때).
 * 그 사이에 신고가 들어와 서버가 409 `under-report`로 답해도 같은 안내로 바뀐다.
 */
function ReplyEditSection({ comment }: { comment: AdminComment }) {
  const t = useCommentAdminT();
  const api = useCommentAdminApi();
  const queryClient = useQueryClient();
  const canViewReports = useCan(`${REPORTS_MENU}:VIEW`);
  const [body, setBody] = useState(comment.body ?? '');
  useUnsavedInput(!sameValues(body, comment.body ?? ''));
  const [error, setError] = useState<string | undefined>();
  // 저장하는 사이에 들어온 신고(409): 다시 불러온 응답이 오기 전에도 막힘을 보인다
  const [conflictReport, setConflictReport] = useState<number | null | undefined>();
  const bodyRef = useRef<HTMLTextAreaElement>(null);
  const reload = () =>
    queryClient.invalidateQueries({ queryKey: apiKey(adminCommentUrl(comment.id)) });
  const status = useActionStatus();
  const { busy, runAt } = useManageAction({ onConflict: reload });
  const blocked = comment.editBlockedByReport || conflictReport !== undefined;
  const reportId = comment.pendingReportId ?? conflictReport ?? null;

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy || blocked) return;
    if (body.trim() === '') {
      setError(t('kasl.comments.edit.required'));
      if (bodyRef.current !== null) focusByCode(bodyRef.current);
      return;
    }
    setError(undefined);
    runAt(status, async () => {
      try {
        const updated = await api.editReply(comment.id, body.trim(), comment.version);
        queryClient.setQueryData(apiKey(adminCommentUrl(comment.id)), updated);
      } catch (failure) {
        if (hasProblemCode(failure, 'under-report')) {
          const found = failure.problem['reportId'];
          setConflictReport(typeof found === 'number' ? found : null);
          await reload();
          return null;
        }
        const fields = fieldErrorsFromApi<{ body: string }>(failure);
        if (fields?.body !== undefined) {
          setError(fields.body);
          if (bodyRef.current !== null) focusByCode(bodyRef.current);
          return null;
        }
        throw failure;
      }
      await queryClient.invalidateQueries({ queryKey: [ADMIN_COMMENTS_URL] });
      return t('kasl.comments.edit.done');
    });
  };

  return (
    <Section id="kasl-comment-edit" title={t('kasl.comments.section.edit')}>
      <div role="status">
        {blocked && (
          <p
            className="border-warning bg-warning-surface text-text rounded-card mb-3 border p-3"
            data-kasl-comment-edit-blocked=""
          >
            {t('kasl.comments.edit.underReport')}{' '}
            {canViewReports && (
              <Link to={reportPath(reportId)} className="underline">
                {t('kasl.comments.edit.reportLink')}
              </Link>
            )}
          </p>
        )}
      </div>
      <AdminForm onSubmit={submit}>
        <TextAreaField
          label={t('kasl.comments.edit.body')}
          required
          rows={4}
          maxLength={3000}
          autoComplete="off"
          value={body}
          error={error}
          inputRef={bodyRef}
          onChange={(value) => {
            setBody(value);
            status.reset();
          }}
        />
        <div>
          <Button type="submit" aria-disabled={busy || blocked ? true : undefined}>
            {t('kasl.comments.edit.submit')}
          </Button>
        </div>
        <ActionStatus state={status.state} />
      </AdminForm>
    </Section>
  );
}

function BlockSection({ comment }: { comment: AdminComment }) {
  const t = useCommentAdminT();
  const locale = useLocale();
  const api = useCommentAdminApi();
  const [days, setDays] = useState('7');
  const [reason, setReason] = useState('');
  // 일수는 다시 적으면 되고 막은 뒤에도 칸에 남는다: 사유만 본다
  useUnsavedInput(reason.trim() !== '');
  const [error, setError] = useState<string | undefined>();
  const daysRef = useRef<HTMLInputElement>(null);
  const { busy, run } = useManageAction();

  if (!comment.visitorKnown) {
    return (
      <Section id="kasl-comment-block" title={t('kasl.comments.section.block')}>
        <p>{t('kasl.comments.block.unknown')}</p>
      </Section>
    );
  }

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const count = Number(days);
    if (!(/^[0-9]+$/.test(days.trim()) && count >= 1 && count <= COMMENT_BLOCK_MAX_DAYS)) {
      setError(t('kasl.comments.block.days.invalid', { max: COMMENT_BLOCK_MAX_DAYS }));
      if (daysRef.current !== null) focusByCode(daysRef.current);
      return;
    }
    setError(undefined);
    run(async () => {
      const block = await api.blockVisitor(comment.id, count, reason.trim());
      setReason('');
      return t('kasl.comments.block.done', { until: formatDateTime(block.until, locale) });
    });
  };

  return (
    <Section id="kasl-comment-block" title={t('kasl.comments.section.block')}>
      <HelpParagraph
        subject={t('kasl.comments.section.block')}
        moreHelp={t('kasl.comments.block.help.more')}
      >
        {t('kasl.comments.block.help')}
      </HelpParagraph>
      <AdminForm onSubmit={submit}>
        <NumberField
          label={t('kasl.comments.block.days')}
          unit={t('kasl.unit.days')}
          maxDigits={9}
          help={t('kasl.comments.block.days.help', { max: COMMENT_BLOCK_MAX_DAYS })}
          required
          value={days}
          error={error}
          inputRef={daysRef}
          onChange={setDays}
        />
        <TextField
          label={t('kasl.comments.block.reason')}
          optional
          help={t('kasl.comments.block.reason.help')}
          maxLength={200}
          autoComplete="off"
          value={reason}
          onChange={setReason}
        />
        <div>
          <Button type="submit" aria-disabled={busy ? true : undefined}>
            {t('kasl.comments.block.submit')}
          </Button>
        </div>
      </AdminForm>
    </Section>
  );
}

/** 글의 댓글 (`/comments/threads/:type/:id`). 그 글의 댓글 모두와 댓글 닫기·다시 받기 */
export function CommentThreadPage() {
  const t = useCommentAdminT();
  const { typeName, settled: named } = useTypeNames();
  const locale = useLocale();
  const api = useCommentAdminApi();
  const params = useParams();
  const type = params['type'] ?? '';
  const id = Number(params['id']);
  const paging = usePagingParams();
  const valid = type !== '' && Number.isInteger(id);
  const thread = useQuery({
    queryKey: apiKey(adminThreadUrl(type, id)),
    queryFn: ({ signal }) => api.thread(type, id, { signal }),
    enabled: valid,
  });
  const query: AdminCommentQuery = {
    status: ALL,
    page: paging.page,
    size: paging.size,
    type,
    id,
  };
  const comments = useQuery({
    queryKey: apiKey(adminCommentsUrl(query)),
    queryFn: ({ signal }) => api.comments(query, { signal }),
    enabled: valid,
    placeholderData: (previous) => previous,
  });
  const stateText = useClosedStateText();
  if (!valid || isApiError(thread.error, 'not-found')) {
    return (
      <>
        <PageHeader title={t('kasl.comments.thread.title')} />
        <ErrorState description={t('kasl.comments.detail.notFound')} />
      </>
    );
  }
  if (thread.isPending || comments.isPending || !named) return <LoadingState />;
  if (isLoadFailed(thread)) {
    return (
      <QueryFailed
        title={t('kasl.comments.thread.title')}
        error={thread.error}
        onRetry={() => void thread.refetch()}
      />
    );
  }
  const data = thread.data;
  const first = comments.data?.items[0];
  return (
    <>
      <PageHeader
        title={
          first === undefined
            ? t('kasl.comments.target', { typeName: typeName(type), id })
            : `${t('kasl.comments.thread.title')}: ${targetName(first, t, typeName)}`
        }
        parent={{ to: COMMENTS_PATH, label: t('kasl.comments.title') }}
      />
      <dl className="mb-4 flex flex-col gap-2">
        <Row label={t('kasl.comments.thread.state')}>
          <span data-kasl-thread-state={data.mode}>{stateText(data)}</span>
          {' · '}
          {t('kasl.comments.thread.publicCount', { count: data.publicCount })}
        </Row>
      </dl>
      <ThreadCloseControls type={type} id={id} thread={data} />
      {isLoadFailed(comments) ? (
        <ErrorState onRetry={() => void comments.refetch()} />
      ) : (
        <DataTable
          busy={comments.isPlaceholderData}
          caption={t('kasl.comments.list.caption')}
          summary={t('kasl.comments.list.summary', { total: comments.data.totalItems })}
          columns={[
            {
              id: 'body',
              header: t('kasl.comments.field.body'),
              rowHeader: true,
              cell: (comment) => (
                <TextLink to={commentPath(comment.id)}>{bodyPreview(comment, t)}</TextLink>
              ),
            },
            {
              id: 'author',
              nowrap: true,
              header: t('kasl.comments.field.author'),
              cell: (comment) => authorName(comment, t),
            },
            {
              id: 'status',
              nowrap: true,
              header: t('kasl.comments.field.status'),
              cell: (comment) => <CommentStatusBadges comment={comment} />,
            },
            {
              id: 'createdAt',
              nowrap: true,
              header: t('kasl.comments.field.createdAt'),
              cell: (comment) => formatDateTime(comment.createdAt, locale),
            },
          ]}
          rows={comments.data.items}
          getRowId={(comment) => String(comment.id)}
          getRowName={(comment) => bodyPreview(comment, t, 30)}
          empty={t('kasl.comments.empty')}
          pagination={paginationOf(paging, comments.data)}
        />
      )}
    </>
  );
}
