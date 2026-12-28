import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { useSearchParams } from 'react-router';
import { isReauthRequired } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { PageResponse, RetentionHoldView } from '../../api/types.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { formatDate, formatDateTime, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, ReasonDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, CheckboxField, TextAreaField, TextField } from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { useManageAction } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { Notice } from '../Notice.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { PRIVACY_SETTINGS_PATH } from '../site/site-api.ts';
import { useFilterDraft } from '../filter-draft.ts';
import { HoldStateBadges, useHoldTexts } from './RetentionHoldDetail.tsx';
import {
  RETENTION_ACCESS_RESPONSE_URL,
  RETENTION_HOLD_NEW_PATH,
  RETENTION_HOLDS_URL,
  RETENTION_HOLD_TYPES_URL,
  retentionHoldPath,
  retentionHoldsUrl,
  useRetentionApi,
} from './retention-api.ts';
import { keepSize, paginationOf, usePagingParams } from '../paging.ts';
import { useReasonHelp } from '../reason-help.ts';

type Fields = {
  reason?: string;
  expiresOn?: string;
};

/**
 * 법적 보류 (`/retention-holds`, 최고관리자 전용 + 재인증).
 *
 * 수사기관의 보전 요청이나 분쟁처럼 자료를 지우면 안 되는 까닭이 생겼을 때, 그 대상을 자동 삭제에서 잠시 뺀다.
 * 화면에는 보류 목록만 둔다. 새 보류 등록은 머리말의 [보류 등록]으로 여는 다른 화면
 * (`/retention-holds/new`)에서 한다.
 * - 만료일이 꼭 있다. 만료일이 지나거나 해제하면 다음 자동 삭제가 평소처럼 지운다.
 * - 등록·연장·해제는 모두 사유가 필수이고 감사 로그에 남는다.
 * - 보류 목록은 대상의 내용을 보이지 않는다. 종류와 번호, 근거, 까닭, 근거 번호, 만료일만 다룬다.
 * - 근거가 영장·법원 명령이나 법령상 보존 의무이면 등록할 때 대상의 사본을 뜬다. 본인의 삭제·탈퇴는
 *   평소대로 처리된다.
 * - 등록 때 근거마다 법적 확인을 받는다. 법이 정하지 않은 자리의 선택은 기본값이 없고 그 까닭을 감사 기록에 남긴다.
 * - 만료일 변경은 대화상자에서 한다. 대상의 이름을 누르면 그 보류의 상세 화면(`/retention-holds/:id`)으로 가고, 거기에서 본인 통지,
 *   열람 요구, 수사기관에 넘긴 자료를 적는다. 거른 조건과 쪽은 주소에 두어 상세에서 뒤로 오면 그대로다.
 * - 개인정보 열람 요구에 답변할 때 넣는 안내 문구는 사이트 설정 "개인정보 처리방침" 탭에서 고른다. 정하지 않았을 때만 여기에
 *   경고와 그 탭으로 가는 링크를 보인다.
 */
export function RetentionHoldsPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useRetentionApi();
  const queryClient = useQueryClient();
  // 고른 조건은 [적용]을 눌러야 목록에 적용된다
  const [params, setParams] = useSearchParams();
  const includeEnded = params.get('ended') === '1';
  const { draft, setDraft, willApply } = useFilterDraft({ includeEnded }, String(includeEnded));
  const paging = usePagingParams();
  const [releasing, setReleasing] = useState<RetentionHoldView | null>(null);
  // 번호로 들고 목록에서 찾는다: 409 뒤 다시 불러온 최신 버전으로 다시 보낸다
  const [extending, setExtending] = useState<number | null>(null);
  const [today] = useState(() => isoDate(Date.now()));
  // 만료일을 바꾼 결과. 대화상자가 닫힌 뒤 목록 아래에 보인다
  const extended = useActionStatus();

  const types = useQuery({
    queryKey: apiKey(RETENTION_HOLD_TYPES_URL),
    queryFn: ({ signal }) => api.types(signal),
    ...REAUTH_QUERY,
  });
  // 열람 요구에 답변할 때 넣는 안내 문구를 정했는지. 읽는 데는 재인증이 필요 없다
  const accessResponse = useQuery({
    queryKey: apiKey(RETENTION_ACCESS_RESPONSE_URL),
    queryFn: ({ signal }) => api.accessResponseNotice(signal),
  });
  const holds = useQuery({
    queryKey: apiKey(retentionHoldsUrl(includeEnded, paging.page, paging.size)),
    queryFn: ({ signal }) => api.holds(includeEnded, paging.page, paging.size, signal),
    enabled: types.data !== undefined,
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  /**
   * 목록과 점검 알림을 다시 받는다. 처리한 결과(`next`)는 먼저 목록에 넣는다: 다시 받지 못해도 처리하기 전의 내용(보류 중)이 남지 않는다.
   * 다시 받지 못한 것은 목록 위의 오류 안내가 알린다
   */
  const refresh = (next?: RetentionHoldView) => {
    if (next !== undefined) {
      queryClient.setQueriesData<PageResponse<RetentionHoldView>>(
        { queryKey: [RETENTION_HOLDS_URL] },
        (list) =>
          list === undefined
            ? list
            : { ...list, items: list.items.map((hold) => (hold.id === next.id ? next : hold)) },
      );
    }
    return Promise.all([
      queryClient.invalidateQueries({ queryKey: [RETENTION_HOLDS_URL] }),
      queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
    ]);
  };
  // 작업 중이거나 409 뒤 최신 목록을 다시 불러오는 동안에는 [만료일 변경]·[보류 해제]를 열지 않는다: 낡은 버전으로 보내게 된다
  const { busy, run } = useManageAction({
    onConflict: () => {
      setReleasing(null);
      return refresh();
    },
  });
  // 푼 보류는 목록에서 빠진다(끝난 보류를 함께 보이지 않을 때)
  const [listHeadingRef, focusList] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  const { day, nameOf, periodOf } = useHoldTexts();

  // 보류 목록·연기 목록·열람 안내 문구는 따로 온다. 위 구역이 늦게 늘면 아래 구역의 폼과 등록 폼을 민다: 첫 응답이 모두 온 뒤
  // 한 번에 보인다
  const settled = useFirstLoadsSettled(!types.isPending);
  if (types.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(types)) {
    return (
      <>
        <PageHeader title={t('kasl.retention.title')} />
        <ErrorState
          description={
            isReauthRequired(types.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(types.error, t)
          }
          onRetry={() => void types.refetch()}
        />
      </>
    );
  }

  const release = (reason: string) => {
    const chosen = releasing;
    if (chosen === null) return;
    run(async () => {
      await refresh(await api.release(chosen.id, reason, chosen.version));
      setReleasing(null);
      focusList();
      return t('kasl.retention.release.done', { target: nameOf(chosen) });
    });
  };

  const data = holds.data;
  const extendingHold = data?.items.find((hold) => hold.id === extending);
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.retention.title')}
        description={t('kasl.retention.description')}
        descriptionMore={t('kasl.retention.description.more')}
        actions={
          <LinkButton to={RETENTION_HOLD_NEW_PATH} variant="primary">
            {t('kasl.retention.add.title')}
          </LinkButton>
        }
      />

      {accessResponse.data?.choice === 'UNDECIDED' && (
        <div className="mb-8" data-kasl-retention-access-response-undecided="">
          <Notice tone="warning">
            {t('kasl.retention.accessResponse.undecidedWarning')}{' '}
            <TextLink to={PRIVACY_SETTINGS_PATH}>
              {t('kasl.retention.accessResponse.settingsLink')}
            </TextLink>
          </Notice>
        </div>
      )}

      <section aria-labelledby="kasl-retention-list" className="mb-8">
        <h2
          id="kasl-retention-list"
          ref={listHeadingRef}
          tabIndex={-1}
          className="mb-3 text-xl font-bold"
        >
          {t('kasl.retention.list.title')}
        </h2>
        <AdminForm
          role="search"
          aria-label={t('kasl.retention.filter.form')}
          className="mb-4"
          onSubmit={(event: SyntheticEvent) => {
            event.preventDefault();
            willApply(String(draft.includeEnded));
            setParams({ ...(draft.includeEnded ? { ended: '1' } : {}), ...keepSize(params) });
          }}
        >
          <FilterBar>
            <FilterBarControls checkbox>
              <CheckboxField
                label={t('kasl.retention.includeEnded')}
                value={draft.includeEnded}
                onChange={(next) => {
                  setDraft({ includeEnded: next });
                }}
              />
            </FilterBarControls>
            <FilterBarControls>
              <FilterApplyButton />
            </FilterBarControls>
          </FilterBar>
        </AdminForm>
        {includeEnded && (
          <div className="mb-4">
            <Notice tone="info">{t('kasl.retention.ended.purge')}</Notice>
          </div>
        )}
        {holds.isError && <ErrorState onRetry={() => void holds.refetch()} />}
        {data !== undefined && (
          <DataTable
            busy={holds.isPlaceholderData}
            caption={t('kasl.retention.list.caption')}
            summary={t('kasl.retention.list.summary', { total: data.totalItems })}
            empty={t('kasl.retention.list.empty')}
            columns={[
              {
                id: 'target',
                header: t('kasl.retention.column.target'),
                rowHeader: true,
                cell: (hold) => (
                  <span className="flex flex-col gap-1">
                    <TextLink to={retentionHoldPath(hold.id)}>{nameOf(hold)}</TextLink>
                    {periodOf(hold) !== null && (
                      <span className="text-text-muted text-sm">{periodOf(hold)}</span>
                    )}
                  </span>
                ),
              },
              {
                id: 'basis',
                header: t('kasl.retention.field.basis'),
                cell: (hold) => hold.basisLabel,
              },
              {
                id: 'expiresOn',
                nowrap: true,
                header: t('kasl.retention.field.expiresOn'),
                cell: (hold) => (
                  <span className="flex flex-wrap items-center gap-2">
                    {day(hold.expiresOn)}
                    <HoldStateBadges hold={hold} />
                  </span>
                ),
              },
              { id: 'reason', header: t('kasl.reason.label'), cell: (hold) => hold.reason },
              {
                id: 'reference',
                header: t('kasl.retention.field.reference'),
                cell: (hold) => hold.reference ?? t('kasl.audit.none'),
              },
              {
                id: 'createdBy',
                header: t('kasl.retention.column.createdBy'),
                cell: (hold) => `${hold.createdByName} (${formatDateTime(hold.createdAt, locale)})`,
              },
            ]}
            rows={data.items}
            getRowId={(hold) => String(hold.id)}
            getRowName={nameOf}
            rowActions={(hold) => [
              // 백업에서 복구한 뒤 며칠은 만료된 보류도 연장할 수 있다: 백업 뒤에 연장한 만료일이 사라진 것일 수 있다
              ...(hold.extendable
                ? [
                    {
                      id: 'extend',
                      label: t('kasl.retention.extend.action'),
                      disabled: busy,
                      onSelect: () => {
                        if (busy) return;
                        extended.reset();
                        setExtending(hold.id);
                      },
                    },
                  ]
                : []),
              ...(hold.active
                ? [
                    {
                      id: 'release',
                      label: t('kasl.retention.release.action'),
                      disabled: busy,
                      onSelect: () => {
                        if (!busy) setReleasing(hold);
                      },
                    },
                  ]
                : []),
            ]}
            pagination={paginationOf(paging, data)}
          />
        )}
        {/* 만료일 변경 중에는 대화상자 안의 상태 줄이 알린다 */}
        <p role="status">{busy && extending === null ? t('kasl.content.working') : ''}</p>
        <ActionStatus state={extended.state} />
      </section>

      {extendingHold !== undefined && (
        <ExtendDialog
          key={extendingHold.id}
          hold={extendingHold}
          name={nameOf(extendingHold)}
          today={today}
          busy={busy}
          run={run}
          onDone={async (next) => {
            setExtending(null);
            await refresh(next);
            extended.finish(t('kasl.retention.extend.done', { target: nameOf(extendingHold) }));
          }}
          onCancel={() => {
            setExtending(null);
          }}
        />
      )}

      <ReasonDialog
        open={releasing !== null}
        title={t('kasl.retention.release.action')}
        description={
          releasing === null ? (
            ''
          ) : (
            <ReleaseGuidance hold={releasing} target={nameOf(releasing)} day={day} />
          )
        }
        confirmLabel={t('kasl.retention.release.action')}
        reasonExample={t('kasl.reason.example.holdRelease')}
        busy={busy}
        onCancel={() => {
          setReleasing(null);
        }}
        onConfirm={release}
      />
    </WhenSettled>
  );
}

/**
 * 보류를 풀기 전에 보이는 "푼 뒤에 할 일". 본인에게 알리기로 정했으면 알리고 통지 기록을 적는다.
 * 답하지 않은 열람 요구가 있으면 보류를 풀어도 기한 안에 답해야 한다.
 */
function ReleaseGuidance({
  hold,
  target,
  day,
}: {
  hold: RetentionHoldView;
  target: string;
  day: (value: string) => string;
}) {
  const t = useKaslAdminT();
  const steps = [
    ...(hold.noticeExpectedAfterEnd && hold.noticeSentAt === null && hold.noticeRecord === null
      ? [t('kasl.retention.release.after.notice')]
      : []),
    // 답하지 않은 열람 요구는 보류를 풀어도 남는다. 가장 이른 기한을 보인다
    ...hold.accessRequests
      .filter((request) => !request.closed)
      .map((request) => request.deadline)
      .sort()
      .slice(0, 1)
      .map((deadline) => t('kasl.retention.release.after.access', { deadline: day(deadline) })),
  ];
  return (
    <>
      <p>{t('kasl.retention.release.body', { target })}</p>
      {steps.length > 0 && (
        <div className="mt-2" data-kasl-retention-release-after="">
          <p className="font-bold">{t('kasl.retention.release.after.title')}</p>
          <ul className="list-disc pl-5">
            {steps.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ul>
        </div>
      )}
    </>
  );
}

/**
 * 만료일 변경 대화상자. 목록에서 "만료일 변경"을 선택한 보류 하나를 다룬다. 목록의 작업(`run`)으로 보낸다: 409이면 최신
 * 목록이 그려진 뒤에 대화상자 안에 알리고, 그때까지 저장할 수도 닫을 수도 없다. 입력한 값은 그대로 두고 최신 버전(`hold`)으로
 * 다시 보낸다.
 */
function ExtendDialog({
  hold,
  name,
  today,
  busy,
  run,
  onDone,
  onCancel,
}: {
  hold: RetentionHoldView;
  name: string;
  today: string;
  busy: boolean;
  run: ReturnType<typeof useManageAction>['run'];
  onDone: (next: RetentionHoldView) => Promise<unknown>;
  onCancel: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const reasonHelp = useReasonHelp();
  const api = useRetentionApi();
  const formId = useId();
  const [expiresOn, setExpiresOn] = useState(hold.expiresOn);
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useFieldErrors<Fields>({ expiresOn, reason });
  const dateRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);

  const show = (found: Fields) => {
    setErrors(found);
    const target = found.expiresOn !== undefined ? dateRef.current : reasonRef.current;
    if (target !== null) focusByCode(target);
  };

  const guard = useCloseGuard(busy, onCancel);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Fields = {};
    if (expiresOn === '' || expiresOn < today) {
      found.expiresOn = t('kasl.retention.field.expiresOn.required');
    }
    if (reason.trim() === '') found.reason = t('kasl.reason.required');
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    run(async () => {
      let next: RetentionHoldView;
      try {
        next = await api.extend(hold.id, expiresOn, reason.trim(), hold.version);
      } catch (error) {
        // 칸의 오류는 칸에 보인다. 나머지(409 등)는 목록의 작업이 대화상자 안에 알린다
        const fields = fieldErrorsFromApi<Required<Fields>>(error);
        if (fields !== undefined && (fields.expiresOn ?? fields.reason) !== undefined) {
          show(fields);
          return null;
        }
        throw error;
      }
      await onDone(next);
      // 결과는 목록 아래의 상태 줄이 알린다
      return null;
    });
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.retention.extend.title', { target: name })}
      description={t('kasl.retention.extend.body', {
        date: formatDate(`${hold.expiresOn}T00:00:00+09:00`, locale),
      })}
      initialFocus={dateRef}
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
            {t('kasl.retention.extend.save')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={submit}>
        <TextField
          label={t('kasl.retention.field.expiresOn')}
          help={t('kasl.retention.field.expiresOn.help')}
          required
          type="date"
          autoComplete="off"
          min={today}
          value={expiresOn}
          error={errors.expiresOn}
          inputRef={dateRef}
          onChange={setExpiresOn}
        />
        <TextAreaField
          label={t('kasl.reason.label')}
          help={reasonHelp(t('kasl.reason.example.holdExtend'))}
          required
          rows={3}
          maxLength={500}
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={setReason}
        />
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>
    </AdminDialog>
  );
}
