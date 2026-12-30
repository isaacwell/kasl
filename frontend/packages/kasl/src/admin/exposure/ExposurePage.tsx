import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { useShowFailure } from '../Failure.tsx';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { MenuAction } from '../../headless/MenuButton.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { TextLink } from '../../ui/Button.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, ConfirmDialog, ReasonDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, SelectField, TextField } from '../AdminForm.tsx';
import { useAuth, useCan } from '../auth/AuthProvider.tsx';
import { canViewMenu } from '../auth/permissions.ts';
import { Button } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { useTranslationTypes } from '../extensions.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { paginationOf, usePagingState } from '../paging.ts';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { useTypeNames } from '../type-names.ts';
import {
  EXPOSURE_ALLOWED_URL,
  EXPOSURE_FINDINGS_URL,
  EXPOSURE_GRADES,
  EXPOSURE_KINDS,
  EXPOSURE_MENU,
  EXPOSURE_STATUSES,
  EXPOSURE_URL,
  HIDE_DEADLINES,
  type ExposureAllowedValue,
  type ExposureFilter,
  type ExposureFindingView,
  type ExposureGrade,
  type ExposureHideDeadline,
  type ExposureKind,
  type ExposureStatus,
  exposureFindingsUrl,
  useExposureApi,
} from './exposure-api.ts';
import { ContentDialog } from './ContentDialog.tsx';
import { useFindingText } from './ExposureWarning.tsx';
import { fixRouteOf, type HiddenChoice, HiddenDecisionDialog } from './HiddenDecisionDialog.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { HelpParagraph } from '../../ui/form.tsx';

/** 신고 모듈의 메뉴 키. 기관 요청 화면이 이 메뉴에 딸린다(코어는 신고 모듈을 가져오지 않으므로 키만 적는다) */
const REPORTS_MENU = 'reports';

type Action = 'hide' | 'unhide' | 'keepHidden' | 'dismiss' | 'delete' | 'decide';

/**
 * 개인정보 노출 점검 (`/exposure`, 메뉴 `exposure`).
 *
 * 밤마다의 검사가 찾은 글을 보인다. 찾은 값 자체는 보이지 않고(이 목록이 또 하나의 노출이 되지 않게) 종류·등급·건수만 보인다.
 * 관리자는 [수정](관리 화면이 없는 종류는 [내용 보기])으로 글을 열거나, [숨김]으로 공개를 내리거나, 이유를 적고 [문제없음]으로 닫는다.
 * 첨부 파일의 내용은 검사하지 않는다는 것을 머리에 알린다.
 * 숨긴 글은 법이 정한 기한(처음 숨긴 때부터 30일) 안에 [처리 정하기]로 글마다 삭제·수정한 뒤 공개·숨김 해제 가운데 하나를 고르게 하고, 기한이
 * 다가왔거나 지난 글을 목록 위에 알린다. 기한이 지나도 저절로 바뀌는 것은 없다.
 */
export function ExposurePage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useExposureApi();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const { typeName, settled: named } = useTypeNames();
  const translationTypes = useTranslationTypes();
  const findingText = useFindingText();
  const canUpdate = useCan(`${EXPOSURE_MENU}:UPDATE`);
  const { me } = useAuth();
  const navigate = useNavigate();
  // 신고 모듈의 기관 요청 화면(메뉴 `reports`)을 볼 수 있을 때만 그곳에 등록하라고 덧붙인다
  const canRegisterRequest = canViewMenu(me, REPORTS_MENU);
  const paging = usePagingState();
  // 고른 조건은 [적용]을 눌러야 목록에 적용된다
  const [filter, setFilter] = useState<ExposureFilter>({ status: 'OPEN', grade: '', kind: '' });
  const [draft, setDraft] = useState<ExposureFilter>(filter);
  const [acting, setActing] = useState<{ action: Action; row: ExposureFindingView } | null>(null);
  // [내용 보기]로 연 글: 관리 화면이 없는 종류는 여기에서만 내용을 확인한다
  const [reading, setReading] = useState<ExposureFindingView | null>(null);
  const [busy, setBusy] = useState(false);
  const listStatus = useActionStatus();
  // 처리한 글은 고른 상태에 따라 목록에서 빠진다
  const [captionRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);

  const overview = useQuery({
    queryKey: apiKey(EXPOSURE_URL),
    queryFn: ({ signal }) => api.overview(signal),
  });
  const findings = useQuery({
    queryKey: apiKey(exposureFindingsUrl(filter, paging.page, paging.size)),
    queryFn: ({ signal }) => api.findings(filter, paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
  });
  const title = t('kasl.exposure.title');
  const header = (
    <PageHeader
      title={title}
      description={t('kasl.exposure.description')}
      descriptionBasis={lawBasis(
        'pipa',
        t('kasl.exposure.description.basis.article'),
        t('kasl.exposure.description.basis.summary'),
      )}
    />
  );
  if (overview.isPending || findings.isPending || !named) return <LoadingState />;
  if (isLoadFailed(overview) || isLoadFailed(findings)) {
    return (
      <>
        {header}
        <ErrorState
          onRetry={() => {
            void overview.refetch();
            void findings.refetch();
          }}
        />
      </>
    );
  }

  const rowName = (row: ExposureFindingView) =>
    row.label ??
    t('kasl.exposure.rowName', { typeName: typeName(row.targetType), id: row.targetId });
  const editPath = (row: ExposureFindingView): string | undefined =>
    row.adminPath ??
    translationTypes.find((type) => type.type === row.targetType)?.editPath(row.targetId);

  /** 처리한 뒤 목록과 머리의 기한 건수를 다시 읽는다 */
  const reload = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: [EXPOSURE_FINDINGS_URL] }),
      queryClient.invalidateQueries({ queryKey: apiKey(EXPOSURE_URL) }),
    ]);

  const send = (action: Exclude<Action, 'decide'>, row: ExposureFindingView, reason?: string) => {
    if (busy) return;
    const name = rowName(row);
    setBusy(true);
    listStatus.start(t('kasl.content.working'));
    // 끝난 뒤 알릴 글. 숨김과 숨김 해제는 서버가 준 결과(처리 기한, 다시 검사한 결과)에 따라 이어서 할 일이 다르다
    const call: Promise<(time: string) => string> =
      action === 'hide'
        ? api.hide(row.id, row.version).then(
            ({ hideDeadline }) =>
              (time) =>
                t('kasl.exposure.hidden', {
                  name,
                  time,
                  at: hideDeadline === null ? '' : formatDateTime(hideDeadline, locale),
                }),
          )
        : action === 'unhide'
          ? api.unhide(row.id, row.version).then(
              ({ outcome }) =>
                (time) =>
                  t(`kasl.exposure.unhidden.${outcome}`, { name, time }),
            )
          : (action === 'keepHidden'
              ? api.keepHidden(row.id, row.version)
              : action === 'delete'
                ? api.delete(row.id, row.version, reason ?? '')
                : api.dismiss(row.id, row.version, reason ?? '')
            ).then(
              () => (time) =>
                t(
                  action === 'keepHidden'
                    ? 'kasl.exposure.keptHidden'
                    : action === 'delete'
                      ? 'kasl.exposure.deleted'
                      : 'kasl.exposure.dismissed',
                  { name, time },
                ),
            );
    call
      .then(
        async (message) => {
          await reload();
          setActing(null);
          focusList();
          // 목록 안 동작의 결과는 표 위 상태 줄이 알린다
          listStatus.succeed(message);
        },
        async (error: unknown) => {
          // 누른 버튼은 표의 행이나 대화상자에 있어 표 위의 상태 줄에서 멀다
          listStatus.reset();
          if (action === 'delete' && isApiError(error, 'conflict')) {
            // 고른 뒤에 신고가 들어온 글 등 지울 수 없는 이유를 서버가 준다
            await reload();
            setActing(null);
            focusList();
            showFailure(error, { reloaded: true });
            return;
          }
          if (isApiError(error, 'conflict') || isApiError(error, 'not-found')) {
            await reload();
            setActing(null);
            focusList();
            showFailure(t('kasl.exposure.changed'));
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const run = (reason?: string) => {
    if (acting === null || acting.action === 'decide') return;
    send(acting.action, acting.row, reason);
  };

  /**
   * [처리 정하기]에서 고른 것을 한다. 삭제와 관리자의 고침은 저장하지 않고 그 글의 관리 화면으로 간다(기록은 그 화면이 남긴다).
   * 관리 화면이 없는 종류의 삭제는 되돌릴 수 있는지를 알리고 사유를 받는 창을 이어 연다.
   * 작성자가 이미 고친 글의 "수정한 뒤 공개"와 "숨김 해제"는 바로 다시 공개한다
   */
  const decide = (choice: HiddenChoice) => {
    if (acting === null) return;
    const path = editPath(acting.row);
    if (choice === 'delete' && acting.row.deletion !== null) {
      setActing({ action: 'delete', row: acting.row });
      return;
    }
    if (choice === 'delete' || (choice === 'fix' && fixRouteOf(acting.row, path) === 'screen')) {
      setActing(null);
      if (path !== undefined) void navigate(path);
      return;
    }
    send('unhide', acting.row);
  };

  const rowActions = (row: ExposureFindingView): MenuAction[] => {
    const actions: MenuAction[] = [];
    if (row.contentViewable) {
      actions.push({
        id: 'content',
        label: t('kasl.exposure.content'),
        onSelect: () => {
          setReading(row);
        },
      });
    }
    if (!canUpdate) return actions;
    const open = (action: Action) => () => {
      setActing({ action, row });
    };
    // 기한이 있는 숨긴 글은 [처리 정하기]를 처리 가운데 맨 앞에 둔다(휴지통에 있는 글은 기한이 없다)
    if (row.hideDeadline !== null) {
      actions.push({ id: 'decide', label: t('kasl.exposure.decide'), onSelect: open('decide') });
    }
    if (row.status === 'OPEN' && row.hideable) {
      actions.push({ id: 'hide', label: t('kasl.exposure.hide'), onSelect: open('hide') });
    }
    if (row.status === 'HIDDEN' || row.status === 'AUTHOR_EDITED') {
      actions.push({ id: 'unhide', label: t('kasl.exposure.unhide'), onSelect: open('unhide') });
    }
    if (row.status === 'AUTHOR_EDITED') {
      actions.push({
        id: 'keepHidden',
        // 기한이 지나면 더 미룰 수 없다. 초점은 받고 이유를 이름에 적는다
        label:
          row.overdueDays === null
            ? t('kasl.exposure.keepHidden')
            : t('kasl.exposure.keepHidden.overdue'),
        disabled: row.overdueDays !== null,
        onSelect: open('keepHidden'),
      });
    }
    if (row.status === 'OPEN') {
      actions.push({ id: 'dismiss', label: t('kasl.exposure.dismiss'), onSelect: open('dismiss') });
    }
    return actions;
  };

  const lastScan = overview.data.lastFullScanAt;
  const data = findings.data;
  const setFilterValue = (patch: Partial<ExposureFilter>) => {
    setDraft((current) => ({ ...current, ...patch }));
  };
  const applyFilter = (event: SyntheticEvent) => {
    event.preventDefault();
    setFilter(draft);
    paging.setPage(1);
  };
  const showStatus = (status: ExposureHideDeadline | 'HIDDEN' | 'AUTHOR_EDITED') => {
    const next: ExposureFilter = { status, grade: '', kind: '' };
    setDraft(next);
    setFilter(next);
    paging.setPage(1);
  };
  const {
    hideMaxDays,
    hideDeadlineAlertDays,
    hiddenCount,
    authorEditedCount,
    hideDeadlineSoonCount,
    hideOverdueCount,
  } = overview.data;
  const all = { value: '', label: t('kasl.exposure.filter.all') };
  const actingName = acting === null ? '' : rowName(acting.row);
  const deletion = acting?.row.deletion ?? null;
  const dialogKey =
    acting?.action === 'unhide'
      ? 'kasl.exposure.unhide'
      : acting?.action === 'keepHidden'
        ? 'kasl.exposure.keepHidden'
        : 'kasl.exposure.hide';

  return (
    <>
      {header}
      <HelpParagraph
        className="mb-4"
        subject={title}
        basis={lawBasis(
          'pipa',
          t('kasl.exposure.request.basis.article'),
          t('kasl.exposure.request.basis.summary'),
        )}
      >
        {t('kasl.exposure.request')}
        {canRegisterRequest && <> {t('kasl.exposure.request.register')}</>}
      </HelpParagraph>
      <div className="mb-6">
        <Notice tone="info">
          <p>
            {t('kasl.exposure.scope', {
              types: overview.data.types.map(typeName).join(', '),
            })}
          </p>
          <p>
            {lastScan === null
              ? t('kasl.exposure.lastScan.never')
              : t('kasl.exposure.lastScan', { at: formatDateTime(lastScan, locale) })}
          </p>
        </Notice>
      </div>
      <AdminForm
        role="search"
        aria-label={t('kasl.exposure.filter.form')}
        className="mb-4"
        onSubmit={applyFilter}
      >
        <FilterBar>
          <SelectField
            label={t('kasl.exposure.filter.status')}
            value={draft.status}
            onChange={(value) => {
              setFilterValue({ status: value as ExposureFilter['status'] });
            }}
            options={[
              all,
              ...EXPOSURE_STATUSES.flatMap((value) => [
                { value, label: t(`kasl.exposure.status.${value}`) },
                // 숨김 바로 뒤에 처리 기한으로 거르는 것을 둔다
                ...(value === 'HIDDEN'
                  ? HIDE_DEADLINES.map((deadline) => ({
                      value: deadline,
                      label: t(`kasl.exposure.filter.${deadline}`),
                    }))
                  : []),
              ]),
            ]}
          />
          <SelectField
            label={t('kasl.exposure.filter.grade')}
            value={draft.grade}
            onChange={(value) => {
              setFilterValue({ grade: value as ExposureGrade | '' });
            }}
            options={[
              all,
              ...EXPOSURE_GRADES.map((value) => ({
                value,
                label: t(`kasl.exposure.grade.${value}`),
              })),
            ]}
          />
          <SelectField
            label={t('kasl.exposure.filter.kind')}
            value={draft.kind}
            onChange={(value) => {
              setFilterValue({ kind: value as ExposureKind | '' });
            }}
            options={[
              all,
              ...EXPOSURE_KINDS.map((value) => ({
                value,
                label: t(`kasl.exposure.kind.${value}`),
              })),
            ]}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {hideOverdueCount > 0 && (
        <div className="mb-4">
          <Notice tone="danger">
            <p>
              {t('kasl.exposure.overdue.notice', { days: hideMaxDays, count: hideOverdueCount })}
            </p>
            <p className="mt-2">
              <Button
                onClick={() => {
                  showStatus('OVERDUE');
                }}
              >
                {t('kasl.exposure.overdue.show')}
              </Button>
            </p>
          </Notice>
        </div>
      )}
      {hideDeadlineSoonCount > 0 && (
        <div className="mb-4">
          <Notice tone="warning">
            <p>
              {t('kasl.exposure.soon.notice', {
                days: hideDeadlineAlertDays,
                max: hideMaxDays,
                count: hideDeadlineSoonCount,
              })}
            </p>
            <p className="mt-2">
              <Button
                onClick={() => {
                  showStatus('SOON');
                }}
              >
                {t('kasl.exposure.soon.show')}
              </Button>
            </p>
          </Notice>
        </div>
      )}
      <ActionStatus state={listStatus.state} className="mb-2" />
      <DataTable
        busy={findings.isPlaceholderData}
        captionRef={captionRef}
        caption={t('kasl.exposure.list.caption')}
        summary={t('kasl.exposure.list.summary', { total: data.totalItems })}
        empty={
          filter.status === 'OPEN' &&
          filter.grade === '' &&
          filter.kind === '' &&
          hiddenCount + authorEditedCount > 0 ? (
            // 처리 전이 비어도 숨긴 글과 작성자가 고친 글의 처리는 남아 있다
            <>
              <p>{t('kasl.exposure.list.noOpen')}</p>
              {authorEditedCount > 0 && (
                <>
                  <p className="mt-2">
                    {t('kasl.exposure.list.authorEdited', { count: authorEditedCount })}
                  </p>
                  <p className="mt-2">
                    <Button
                      onClick={() => {
                        showStatus('AUTHOR_EDITED');
                        focusList();
                      }}
                    >
                      {t('kasl.exposure.list.showAuthorEdited')}
                    </Button>
                  </p>
                </>
              )}
              {hiddenCount > 0 && (
                <>
                  <p className="mt-2">{t('kasl.exposure.list.hidden', { count: hiddenCount })}</p>
                  <p className="mt-2">
                    <Button
                      onClick={() => {
                        showStatus('HIDDEN');
                        focusList();
                      }}
                    >
                      {t('kasl.exposure.list.showHidden')}
                    </Button>
                  </p>
                </>
              )}
            </>
          ) : (
            t('kasl.exposure.list.empty')
          )
        }
        columns={[
          {
            id: 'target',
            header: t('kasl.exposure.column.target'),
            rowHeader: true,
            cell: (row) => {
              const path = editPath(row);
              return (
                <span className="flex flex-col gap-1">
                  <span className="text-text-muted">{typeName(row.targetType)}</span>
                  {path === undefined ? (
                    <span className="break-all">{rowName(row)}</span>
                  ) : (
                    <TextLink to={path}>
                      {rowName(row)}
                      <span className="sr-only"> ({t('kasl.exposure.edit')})</span>
                    </TextLink>
                  )}
                  {row.contentClosed && (
                    <span className="text-text-muted">{t('kasl.exposure.content.closed')}</span>
                  )}
                </span>
              );
            },
          },
          {
            id: 'findings',
            header: t('kasl.exposure.column.findings'),
            cell: (row) => (
              <span className="flex flex-col gap-1">
                <span>
                  <StatusBadge tone={row.topGrade === 'CERTAIN' ? 'danger' : 'warning'}>
                    {t(`kasl.exposure.grade.${row.topGrade}`)}
                  </StatusBadge>
                </span>
                <ul>
                  {row.findings.map((finding) => (
                    <li key={`${finding.field}-${finding.kind}-${finding.grade}`}>
                      {findingText(finding)}
                    </li>
                  ))}
                </ul>
                {row.origin === 'WRITE_CONFIRM' && (
                  <span className="text-text-muted">{t('kasl.exposure.origin.WRITE_CONFIRM')}</span>
                )}
              </span>
            ),
          },
          {
            id: 'status',
            nowrap: true,
            header: t('kasl.exposure.column.status'),
            cell: (row) => (
              <span className="flex flex-col gap-1">
                <span>{t(`kasl.exposure.status.${row.status as ExposureStatus}`)}</span>
                {row.handledAt !== null && (
                  <span className="text-text-muted">
                    {t('kasl.exposure.handled', {
                      name: row.handledByName ?? '',
                      at: formatDateTime(row.handledAt, locale),
                    })}
                  </span>
                )}
                {/* 색이 아니라 글자로 구분한다 */}
                {row.overdueDays !== null && (
                  <span>
                    <StatusBadge tone="danger">
                      {t('kasl.exposure.overdueDays', { days: row.overdueDays })}
                    </StatusBadge>
                  </span>
                )}
                {row.remainingDays !== null &&
                  (row.remainingDays <= hideDeadlineAlertDays ? (
                    <span>
                      <StatusBadge tone="warning">
                        {t('kasl.exposure.remainingDays', { days: row.remainingDays })}
                      </StatusBadge>
                    </span>
                  ) : (
                    <span>{t('kasl.exposure.remainingDays', { days: row.remainingDays })}</span>
                  ))}
                {row.hideDeadline !== null && (
                  <span className="text-text-muted">
                    {t('kasl.exposure.hideDeadline', {
                      at: formatDateTime(row.hideDeadline, locale),
                    })}
                  </span>
                )}
                {row.trashed && <span>{t('kasl.exposure.trashed')}</span>}
                {row.note !== null && <span className="text-text-muted">{row.note}</span>}
                {/* 작성자가 고친 가린 글: 고친 때와 저장 때 다시 검사한 결과(값은 보이지 않는다) */}
                {row.authorEditedAt !== null && (
                  <span className="text-text-muted">
                    {t('kasl.exposure.authorEdited', {
                      at: formatDateTime(row.authorEditedAt, locale),
                    })}
                  </span>
                )}
                {row.authorEditedAt !== null &&
                  (row.recheck === null || row.recheck.length === 0 ? (
                    <span>{t('kasl.exposure.recheck.none')}</span>
                  ) : (
                    <span className="flex flex-col gap-1">
                      <span>{t('kasl.exposure.recheck.found')}</span>
                      <ul>
                        {row.recheck.map((finding) => (
                          <li key={`${finding.field}-${finding.kind}-${finding.grade}`}>
                            {findingText(finding)}
                          </li>
                        ))}
                      </ul>
                    </span>
                  ))}
              </span>
            ),
          },
          {
            id: 'checkedAt',
            nowrap: true,
            header: t('kasl.exposure.column.checkedAt'),
            cell: (row) => formatDateTime(row.checkedAt, locale),
          },
        ]}
        rows={data.items}
        getRowId={(row) => String(row.id)}
        getRowName={rowName}
        rowActions={rowActions}
        pagination={paginationOf(paging, data)}
      />
      <AllowedValuesSection canUpdate={canUpdate} />
      <ContentDialog
        row={reading}
        name={reading === null ? '' : rowName(reading)}
        onClose={() => {
          setReading(null);
        }}
      />
      <HiddenDecisionDialog
        row={acting?.action === 'decide' ? acting.row : null}
        name={actingName}
        maxDays={hideMaxDays}
        path={acting === null ? undefined : editPath(acting.row)}
        me={me}
        busy={busy}
        onConfirm={decide}
        onCancel={() => {
          if (!busy) setActing(null);
        }}
      />
      <ConfirmDialog
        open={
          acting !== null &&
          acting.action !== 'dismiss' &&
          acting.action !== 'delete' &&
          acting.action !== 'decide'
        }
        title={t(dialogKey)}
        description={t(`${dialogKey}.body`, {
          name: actingName,
          max: hideMaxDays,
          // 숨김 유지는 기한이 늘지 않음을 지금 기한으로 보인다
          at:
            acting === null || acting.row.hideDeadline === null
              ? ''
              : formatDateTime(acting.row.hideDeadline, locale),
          days: acting?.row.remainingDays ?? 0,
        })}
        confirmLabel={t(dialogKey)}
        busy={busy}
        onConfirm={() => {
          run();
        }}
        onCancel={() => {
          if (!busy) setActing(null);
        }}
      />
      <ReasonDialog
        open={acting?.action === 'dismiss'}
        title={t('kasl.exposure.dismiss')}
        description={t('kasl.exposure.dismiss.body', { name: actingName })}
        confirmLabel={t('kasl.exposure.dismiss')}
        reasonLabel={t('kasl.exposure.dismiss.reason')}
        reasonHelp={t('kasl.exposure.dismiss.reasonHelp')}
        reasonMoreHelp={t('kasl.exposure.dismiss.reasonHelp.more')}
        busy={busy}
        onConfirm={run}
        onCancel={() => {
          if (!busy) setActing(null);
        }}
      />
      <ReasonDialog
        open={acting?.action === 'delete'}
        title={t('kasl.exposure.delete')}
        description={[
          t(
            deletion?.restorable === true
              ? 'kasl.exposure.delete.body.restorable'
              : 'kasl.exposure.delete.body.permanent',
            { name: actingName },
          ),
          deletion?.notice ?? '',
          deletion?.notifiesAuthor === true ? t('kasl.exposure.delete.authorNotice') : '',
          deletion?.purgeCheck === 'REASON_REQUIRED' ? t('kasl.exposure.delete.held') : '',
        ]
          .filter((sentence) => sentence !== '')
          .join(' ')}
        confirmLabel={t('kasl.exposure.delete')}
        danger
        reasonLabel={t('kasl.exposure.delete.reason')}
        reasonHelp={t('kasl.exposure.delete.reasonHelp')}
        busy={busy}
        onConfirm={run}
        onCancel={() => {
          if (!busy) setActing(null);
        }}
      />
    </>
  );
}

/** 허용 값: 운영 주체가 공개해도 되는 값(대표번호, 후원 계좌). 더하고 지우는 것은 UPDATE 권한이다 */
function AllowedValuesSection({ canUpdate }: { canUpdate: boolean }) {
  const t = useKaslAdminT();
  const api = useExposureApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const [adding, setAdding] = useState(false);
  const [busy, setBusy] = useState(false);
  const [removing, setRemoving] = useState<ExposureAllowedValue | null>(null);
  /** 허용 값을 추가한 결과. 대화상자가 닫힌 뒤 [허용 값 추가] 아래에 보인다 */
  const added = useActionStatus();
  const [headingRef, focusHeading] = useRemovedRowFocus<HTMLHeadingElement>();
  const allowed = useQuery({
    queryKey: apiKey(EXPOSURE_ALLOWED_URL),
    queryFn: ({ signal }) => api.allowedValues(signal),
  });

  const remove = (chosen: ExposureAllowedValue) => {
    if (busy) return;
    setBusy(true);
    added.reset();
    api
      .removeAllowedValue(chosen.id)
      .then(async () => {
        await queryClient.invalidateQueries({ queryKey: [EXPOSURE_ALLOWED_URL] });
        setRemoving(null);
        focusHeading();
        notify(t('kasl.exposure.allowed.removed'));
      }, showFailure)
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <section aria-labelledby="kasl-exposure-allowed" className="mt-8">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-3">
        <h2 ref={headingRef} id="kasl-exposure-allowed" className="text-lg font-bold">
          {t('kasl.exposure.allowed.title')}
        </h2>
        {canUpdate && allowed.data !== undefined && (
          <Button
            onClick={() => {
              added.reset();
              setAdding(true);
            }}
          >
            {t('kasl.exposure.allowed.add')}
          </Button>
        )}
      </div>
      <p className="text-text-muted mb-4">{t('kasl.exposure.allowed.description')}</p>
      <ActionStatus state={added.state} className="mb-2" />
      {allowed.isPending ? (
        <LoadingState />
      ) : allowed.isError ? (
        <ErrorState onRetry={() => void allowed.refetch()} />
      ) : (
        <DataTable
          caption={t('kasl.exposure.allowed.caption')}
          empty={t('kasl.exposure.allowed.empty')}
          columns={[
            {
              id: 'value',
              header: t('kasl.exposure.allowed.value'),
              rowHeader: true,
              cell: (row) => <span className="break-all">{row.value}</span>,
            },
            {
              id: 'description',
              header: t('kasl.exposure.allowed.note'),
              cell: (row) => row.description,
            },
          ]}
          rows={allowed.data}
          getRowId={(row) => String(row.id)}
          getRowName={(row) => row.value}
          rowActions={(row) =>
            canUpdate
              ? [
                  {
                    id: 'remove',
                    label: t('kasl.exposure.allowed.remove', { value: row.value }),
                    onSelect: () => {
                      setRemoving(row);
                    },
                  },
                ]
              : []
          }
        />
      )}
      {adding && (
        <AddAllowedValueDialog
          onAdded={async () => {
            setAdding(false);
            await queryClient.invalidateQueries({ queryKey: [EXPOSURE_ALLOWED_URL] });
            added.succeed((time) => t('kasl.exposure.allowed.added', { time }));
          }}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
      <ConfirmDialog
        open={removing !== null}
        title={t('kasl.exposure.allowed.remove', { value: removing?.value ?? '' })}
        description={t('kasl.exposure.allowed.description')}
        confirmLabel={t('kasl.exposure.allowed.remove', { value: removing?.value ?? '' })}
        danger
        busy={busy}
        onConfirm={() => {
          if (removing !== null) remove(removing);
        }}
        onCancel={() => {
          if (!busy) setRemoving(null);
        }}
      />
    </section>
  );
}

/** 허용 값 추가 대화상자. 실패하면 입력을 그대로 두고 이유를 대화상자 안에 보인다. */
function AddAllowedValueDialog({
  onAdded,
  onClose,
}: {
  /** 추가했다. 화면이 대화상자를 닫고 목록을 새로 읽은 뒤 알린다 */
  onAdded: () => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useExposureApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [value, setValue] = useState('');
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState<{ value?: string; note?: string }>({});
  const [busy, setBusy] = useState(false);
  const valueRef = useRef<HTMLInputElement>(null);
  const noteRef = useRef<HTMLInputElement>(null);

  const add = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: typeof errors = {};
    if (value.trim() === '') found.value = t('kasl.exposure.allowed.value.required');
    if (note.trim() === '') found.note = t('kasl.exposure.allowed.note.required');
    setErrors(found);
    const invalid =
      found.value !== undefined
        ? valueRef.current
        : found.note !== undefined
          ? noteRef.current
          : null;
    if (invalid !== null) focusByCode(invalid);
    if (Object.keys(found).length > 0) return;
    setBusy(true);
    api
      .addAllowedValue(value.trim(), note.trim())
      .then(onAdded, showFailure)
      .finally(() => {
        setBusy(false);
      });
  };

  const guard = useCloseGuard(busy, onClose);

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.exposure.allowed.add')}
      initialFocus={valueRef}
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
            {t('kasl.exposure.allowed.add')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={add}>
        <TextField
          label={t('kasl.exposure.allowed.value')}
          help={t('kasl.exposure.allowed.value.help')}
          required
          autoComplete="off"
          spellCheck={false}
          maxLength={254}
          value={value}
          error={errors.value}
          inputRef={valueRef}
          onChange={(next) => {
            setValue(next);
            setErrors(({ note: rest }) => (rest === undefined ? {} : { note: rest }));
          }}
        />
        <TextField
          label={t('kasl.exposure.allowed.note')}
          help={t('kasl.exposure.allowed.note.help')}
          required
          autoComplete="off"
          maxLength={200}
          value={note}
          error={errors.note}
          inputRef={noteRef}
          onChange={(next) => {
            setNote(next);
            setErrors(({ value: rest }) => (rest === undefined ? {} : { value: rest }));
          }}
        />
      </AdminForm>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
