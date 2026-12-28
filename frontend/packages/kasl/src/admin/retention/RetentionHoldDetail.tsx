import { AdminDialog, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { type QueryClient, useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { useParams } from 'react-router';
import { isApiError, isConflict, isReauthRequired } from '../../api/errors.ts';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  RetentionAccessChannel,
  RetentionHoldView,
  RetentionNoticePreview,
} from '../../api/types.ts';
import {
  focusByCode,
  useFocusAfterRender,
  useRemovedRowFocus,
} from '../../headless/a11y/focus.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { formatDate, formatDateTime, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  AdminForm,
  CheckboxField,
  RadioGroupField,
  TextAreaField,
  TextField,
} from '../AdminForm.tsx';
import {
  ActionStatus,
  type ActionStatusControl,
  type FailOptions,
  useActionStatus,
} from '../ActionStatus.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../LeaveGuardScope.tsx';
import { reloadedResultsShown } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { EmptyState, ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { type FieldValues, useFieldErrors } from '../privacy/field-errors.ts';
import { PRIVACY_REQUESTS_PATH } from '../privacy/requests-api.ts';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  RETENTION_HOLDS_PATH,
  RETENTION_HOLDS_URL,
  retentionHoldUrl,
  retentionProvisionNewPath,
  useRetentionApi,
} from './retention-api.ts';
import { basisLabel } from '../privacy/ProvisionParts.tsx';
import { useDataSubjectKinds } from '../privacy/DataSubjectPicker.tsx';
import { scopeErrorTarget, scopeLine } from '../privacy/ProvisionScopes.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { RetentionSnapshotsPart, holdKeepsSnapshots } from './RetentionSnapshots.tsx';

/** 요구를 받은 경로 (시행령 제41조 ②: 수집한 창구와 같은 방법으로도 받는다). 기본값은 없다 */
const ACCESS_CHANNELS: readonly RetentionAccessChannel[] = [
  'ONLINE',
  'EMAIL',
  'PHONE',
  'LETTER',
  'VISIT',
  'OTHER',
];

export const PROVISION_FIELDS = [
  'providedOn',
  'recipient',
  'recipientContact',
  'purpose',
  'items',
  'requestType',
  'legalBasis',
  'legalBasisNote',
  'limitationRequest',
  'scopes',
  'visibility',
  'hiddenBasis',
  'choiceReason',
] as const;

type ProvisionField = (typeof PROVISION_FIELDS)[number];

type ErrorField =
  | 'answer'
  | 'noticeAnswer'
  | 'record'
  | 'noticeRecord'
  | 'requestedOn'
  | 'channel'
  | 'answeredOn'
  | 'note'
  | 'agencyNotifiedOn'
  | 'agencyNote'
  | ProvisionField;
export type HoldErrors = Partial<Record<ErrorField, string>>;

/** 목록을 다시 받는다. 처리에 성공했으면 서버가 돌려준 보류(`next`)를 넘겨, 다시 받지 못해도 처리한 내용이 보이게 한다 */
type OnChanged = (next?: RetentionHoldView) => Promise<unknown>;

/** 서버의 입력 검증 오류면 칸 오류로, 아니면 버튼 아래 상태 줄에 보인다 */
export function failOn(
  status: ActionStatusControl,
  error: unknown,
  show: (errors: HoldErrors) => void,
  options: Pick<FailOptions, 'as'> = {},
): void {
  const fields = fieldErrorsFromApi<HoldErrors>(error);
  if (fields !== undefined && Object.keys(fields).length > 0) {
    show(fields);
    status.failAtField(options);
    return;
  }
  status.fail(error, options);
}

/**
 * 첫 오류 칸으로 초점을 옮기는 도우미. 칸의 이름 순서대로 본다. `values`는 칸마다 비교할 값이다: 값이 바뀐 칸의 오류만
 * 지운다(`useFieldErrors`)
 */
export function useFieldFocus(order: readonly ErrorField[], values: FieldValues<HoldErrors>) {
  // 칸의 요소는 렌더링에 쓰지 않으므로 처음 한 번 만든 Map에 모은다
  const [refs] = useState(() => new Map<ErrorField, HTMLElement | null>());
  const [errors, setErrors] = useFieldErrors<HoldErrors>(values);
  const focusAfterRender = useFocusAfterRender();
  const bind = (field: ErrorField) => (element: HTMLElement | null) => {
    refs.set(field, element);
  };
  const show = (found: HoldErrors) => {
    setErrors(found);
    const first = order.find((field) => found[field] !== undefined);
    const target = first === undefined ? null : (refs.get(first) ?? null);
    // 대상 구역은 영역 안의 첫 오류 칸으로 간다. 오류 표시가 그려진 뒤에 찾는다
    if (first === 'scopes') focusAfterRender(() => scopeErrorTarget(target));
    else if (target !== null) focusByCode(target);
  };
  return { errors, setErrors, bind, show };
}

/** 보류의 대상, 기간, 상태를 글로 쓴다. 목록과 상세가 함께 쓴다 */
export function useHoldTexts() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  return {
    day,
    // 접속 로그 보전은 대상의 번호가 없어 보류의 번호로 가린다
    nameOf: (hold: RetentionHoldView) =>
      hold.targetType === 'access-log'
        ? t('kasl.retention.target.log', { typeName: hold.targetTypeLabel, id: hold.id })
        : t('kasl.retention.target', { typeName: hold.targetTypeLabel, id: hold.targetId }),
    /** 보류할 기록의 기간. 정하지 않았으면 null */
    periodOf: (hold: RetentionHoldView) =>
      hold.periodFrom === null && hold.periodTo === null
        ? null
        : t('kasl.retention.period', {
            from: hold.periodFrom === null ? t('kasl.retention.period.open') : day(hold.periodFrom),
            to: hold.periodTo === null ? t('kasl.retention.period.open') : day(hold.periodTo),
          }),
  };
}

/** 보류의 상태(보류 중·만료·해제)와 본인 통지가 빠졌다는 표시 */
export function HoldStateBadges({ hold }: { hold: RetentionHoldView }) {
  const t = useKaslAdminT();
  const state = hold.active ? 'active' : hold.releasedAt === null ? 'expired' : 'released';
  return (
    <>
      <StatusBadge tone={hold.active ? 'info' : 'neutral'}>
        {t(`kasl.retention.state.${state}`)}
      </StatusBadge>
      {hold.noticeMissing && (
        <StatusBadge tone="warning">{t('kasl.retention.noticeMissing')}</StatusBadge>
      )}
    </>
  );
}

/** 보류 하나를 읽는다. 상세 화면과 그 하위 화면이 함께 쓴다 */
export function useRetentionHold(id: number) {
  const api = useRetentionApi();
  return useQuery({
    queryKey: apiKey(retentionHoldUrl(id)),
    queryFn: ({ signal }) => api.hold(id, signal),
    enabled: Number.isSafeInteger(id) && id > 0,
    ...REAUTH_QUERY,
  });
}

/** 보류를 읽지 못했을 때의 화면. 없는 보류면 다시 시도하지 않는다 */
export function HoldLoadError({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  const t = useKaslAdminT();
  const missing = error === null || isApiError(error, 'not-found');
  return (
    <>
      <PageHeader
        title={t('kasl.retention.detail.pageTitle')}
        parent={{ label: t('kasl.retention.title'), to: RETENTION_HOLDS_PATH }}
      />
      {missing ? (
        <EmptyState title={t('kasl.retention.detail.notFound')} />
      ) : (
        <ErrorState
          description={
            isReauthRequired(error) ? t('kasl.manage.reauthNeeded') : describeAuthError(error, t)
          }
          onRetry={onRetry}
        />
      )}
    </>
  );
}

/**
 * 보류 상세 (`/retention-holds/:id`, 최고관리자 전용 + 재인증). 보류 목록에서 대상의 이름을 눌러 온다.
 * 만료일 변경과 보류 해제는 목록의 행에서 한다.
 */
export function RetentionHoldDetailPage() {
  const t = useKaslAdminT();
  const queryClient = useQueryClient();
  const id = Number(useParams()['id']);
  const query = useRetentionHold(id);
  const [today] = useState(() => isoDate(Date.now()));
  const { nameOf } = useHoldTexts();
  // 보관한 사본의 목록은 따로 온다. 늦게 온 목록이 아래의 폼을 밀지 않게 모두 온 뒤 보인다
  const settled = useFirstLoadsSettled(!query.isPending, id);

  if (!Number.isSafeInteger(id) || id <= 0 || isLoadFailed(query)) {
    return <HoldLoadError error={query.error} onRetry={() => void query.refetch()} />;
  }
  if (query.isPending) return <WhenSettled settled={false} />;
  const hold = query.data;
  // 처리한 결과(`next`)는 먼저 넣는다: 다시 받지 못해도 처리하기 전의 내용이 남지 않는다
  const refresh = (next?: RetentionHoldView) => {
    if (next !== undefined) queryClient.setQueryData(apiKey(retentionHoldUrl(id)), next);
    return refreshHold(queryClient, id);
  };
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.retention.detail.title', { target: nameOf(hold) })}
        parent={{ label: t('kasl.retention.title'), to: RETENTION_HOLDS_PATH }}
      />
      <LeaveGuardScope key={hold.id}>
        <HoldDetail hold={hold} today={today} onChanged={refresh} />
      </LeaveGuardScope>
    </WhenSettled>
  );
}

/** 보류를 고친 뒤 상세, 목록, 점검 알림을 다시 받는다 */
export function refreshHold(queryClient: QueryClient, id: number) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: [retentionHoldUrl(id)] }),
    queryClient.invalidateQueries({ queryKey: [RETENTION_HOLDS_URL] }),
    queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
  ]);
}

/**
 * 보류 하나의 자세한 내용. 등록 때 받은 법적 확인을 보이고, 등록 뒤에 생기는 일을 적는다.
 * - 보관한 사본: 영장·법원 명령, 법령상 보존 의무의 보류가 등록 때 따로 보관한 내용. 하나씩 열고 수사기관 제출용으로 내보낸다.
 * - 수사기관에 보전조치 결과 통보: 법령상 보존 의무의 보류만. 통보한 날과 메모를 적는다(형사소송법 제215조의2 ⑤).
 * - 본인 통지: 비밀유지 요청이 없는 보류만. 자동으로 보내지 않는다. 수사기관의 답을 적고 미리 본 뒤 직접 보낸다.
 * - 본인의 열람 요구: 받은 날과 10일의 답할 기한. 추가하고 고치는 것은 대화상자에서 한다.
 * - 수사기관에 넘긴 자료: 제공한 자료의 목록. 추가는 다른 화면(`/retention-holds/:id/provisions/new`)에서 한다.
 */
function HoldDetail({
  hold,
  today,
  onChanged,
}: {
  hold: RetentionHoldView;
  today: string;
  onChanged: OnChanged;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { day, periodOf } = useHoldTexts();
  const none = t('kasl.retention.detail.none');
  const investigation = hold.investigation;
  const period = periodOf(hold);
  const rows: [string, ReactNode][] = [
    [t('kasl.retention.field.basis'), hold.basisLabel],
    [t('kasl.reason.label'), hold.reason],
    [
      t('kasl.retention.field.expiresOn'),
      <span key="expires" className="flex flex-wrap items-center gap-2">
        {day(hold.expiresOn)}
        <HoldStateBadges hold={hold} />
      </span>,
    ],
    ...(period === null
      ? []
      : [[t('kasl.retention.detail.period'), period] as [string, ReactNode]]),
    [t('kasl.retention.field.reference'), hold.reference ?? none],
    [
      t('kasl.retention.column.createdBy'),
      `${hold.createdByName} (${formatDateTime(hold.createdAt, locale)})`,
    ],
    ...(hold.reasonType === null
      ? []
      : [
          [
            t('kasl.retention.field.reasonType'),
            t(`kasl.retention.reasonType.${hold.reasonType}`),
          ] as [string, ReactNode],
        ]),
    ...(hold.legalBasis === null
      ? []
      : [[t('kasl.retention.field.legalBasis'), hold.legalBasis] as [string, ReactNode]]),
    ...(hold.issuedOn === null
      ? []
      : [[t('kasl.retention.field.issuedOn'), day(hold.issuedOn)] as [string, ReactNode]]),
    ...(hold.secrecy === null || investigation.disclosure !== null
      ? []
      : [
          [
            t('kasl.retention.field.secrecy'),
            t(hold.secrecy ? 'kasl.retention.secrecy.yes' : 'kasl.retention.secrecy.no'),
          ] as [string, ReactNode],
        ]),
    ...(hold.logFrom === null || hold.logTo === null
      ? []
      : [
          [
            t('kasl.retention.field.logFrom'),
            t('kasl.retention.detail.logScope', {
              from: formatDateTime(hold.logFrom, locale),
              to: formatDateTime(hold.logTo, locale),
            }),
          ] as [string, ReactNode],
          [t('kasl.retention.field.logIp'), hold.logIp ?? none] as [string, ReactNode],
        ]),
    ...(investigation.scope === null
      ? []
      : ([
          [t('kasl.retention.field.scope'), investigation.scope],
          [t('kasl.retention.field.accessHandling'), investigation.accessHandling ?? none],
          [t('kasl.retention.field.noticePlan'), investigation.noticePlan ?? none],
          [
            t('kasl.retention.field.consentItems'),
            hold.consentItems.length === 0
              ? none
              : hold.consentItems.map((item) => t(`kasl.retention.consentItem.${item}`)).join(', '),
          ],
        ] as [string, ReactNode][])),
    ...(investigation.disclosure === null
      ? []
      : [
          [
            t('kasl.retention.field.disclosure'),
            t(`kasl.retention.disclosure.${investigation.disclosure}`),
          ] as [string, ReactNode],
        ]),
    ...(investigation.consentNotice === null
      ? []
      : [
          [
            t('kasl.retention.field.consentNotice'),
            t(`kasl.retention.consentNotice.${investigation.consentNotice}`),
          ] as [string, ReactNode],
        ]),
    ...(investigation.choiceReason === null
      ? []
      : [
          [t('kasl.retention.field.choiceReason'), investigation.choiceReason] as [
            string,
            ReactNode,
          ],
        ]),
  ];

  return (
    <>
      <dl className="mb-6 flex flex-col gap-2">
        {rows.map(([label, value]) => (
          <div key={label}>
            <dt className="font-bold">{label}</dt>
            <dd className="break-words whitespace-pre-wrap">{value}</dd>
          </div>
        ))}
      </dl>
      {holdKeepsSnapshots(hold) && <RetentionSnapshotsPart hold={hold} />}
      {hold.basis === 'STATUTORY' && (
        <AgencyNoticePart hold={hold} today={today} onChanged={onChanged} />
      )}
      {hold.basis !== 'OTHER' && (
        <>
          <NoticePart hold={hold} onChanged={onChanged} />
          {(hold.active || hold.accessRequests.length > 0) && (
            <AccessRequestPart hold={hold} today={today} onChanged={onChanged} />
          )}
          <ProvisionPart hold={hold} />
        </>
      )}
      {/* 그 밖의 사유로 건 보류도 그 회원의 요구를 묶는다: 요구가 있으면 여기에도 보인다 */}
      {hold.basis === 'OTHER' && hold.accessRequests.length > 0 && (
        <AccessRequestPart hold={hold} today={today} onChanged={onChanged} />
      )}
    </>
  );
}

/**
 * 수사기관에 보전조치 결과 통보 (형사소송법 제215조의2 ⑤). 보전요청을 받으면 보전조치를 즉시 취한 뒤 그 결과를 검사나
 * 사법경찰관에게 통보해야 한다. 보전조치는 보류를 걸 때 뜬 사본이다. 이미 한 일의 기록이라 보류가 끝난 뒤에도 적는다.
 */
function AgencyNoticePart({
  hold,
  today,
  onChanged,
}: {
  hold: RetentionHoldView;
  today: string;
  onChanged: OnChanged;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useRetentionApi();
  const [notifiedOn, setNotifiedOn] = useState(hold.agencyNotifiedOn ?? '');
  const [note, setNote] = useState(hold.agencyNoticeNote ?? '');
  useUnsavedInput(
    !sameValues(
      [notifiedOn, note.trim()],
      [hold.agencyNotifiedOn ?? '', hold.agencyNoticeNote ?? ''],
    ),
  );
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  const { errors, bind, show } = useFieldFocus(['agencyNotifiedOn', 'agencyNote'], {
    agencyNotifiedOn: notifiedOn,
    agencyNote: note,
  });

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (notifiedOn === '' || notifiedOn > today) {
      show({ agencyNotifiedOn: t('kasl.retention.field.agencyNotifiedOn.required') });
      return;
    }
    show({});
    setBusy(true);
    status.start();
    api
      .recordAgencyNotice(hold.id, {
        agencyNotifiedOn: notifiedOn,
        agencyNote: note.trim() === '' ? null : note.trim(),
        version: hold.version,
      })
      .then(
        async (next) => {
          await onChanged(next);
          // 같은 화면에 머물므로 이 구역의 상태 줄만 알린다
          status.succeed((time) => t('kasl.retention.agencyNotice.saved', { time }));
        },
        (error: unknown) => {
          failOn(status, error, show);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <section aria-labelledby="kasl-retention-agency-notice" className="mb-8">
      <h2 id="kasl-retention-agency-notice" className="mb-2 text-xl font-bold">
        {t('kasl.retention.agencyNotice.title')}
      </h2>
      <HelpParagraph
        className="text-text-muted mb-3"
        subject={t('kasl.retention.agencyNotice.title')}
        basis={lawBasis(
          'criminalProcedureAct',
          t('kasl.retention.agencyNotice.help.basis.article'),
          t('kasl.retention.agencyNotice.help.basis.summary'),
        )}
      >
        {t('kasl.retention.agencyNotice.help')}
      </HelpParagraph>
      {hold.agencyNotifiedOn !== null && (
        <p className="mb-3" data-kasl-retention-agency-notified="">
          {t('kasl.retention.agencyNotice.recorded', {
            date: formatDate(`${hold.agencyNotifiedOn}T00:00:00+09:00`, locale),
          })}
        </p>
      )}
      <AdminForm onSubmit={save}>
        <TextField
          label={t('kasl.retention.field.agencyNotifiedOn')}
          help={t('kasl.retention.field.agencyNotifiedOn.help')}
          required
          type="date"
          autoComplete="off"
          max={today}
          value={notifiedOn}
          error={errors.agencyNotifiedOn}
          inputRef={bind('agencyNotifiedOn')}
          onChange={setNotifiedOn}
        />
        <TextAreaField
          label={t('kasl.retention.field.agencyNote')}
          help={t('kasl.retention.field.agencyNote.help')}
          rows={2}
          maxLength={500}
          value={note}
          error={errors.agencyNote}
          inputRef={bind('agencyNote')}
          onChange={setNote}
        />
        <div>
          <Button type="submit" aria-disabled={busy ? true : undefined}>
            {t('kasl.retention.agencyNotice.save')}
          </Button>
        </div>
        <ActionStatus state={status.state} />
      </AdminForm>
    </section>
  );
}

/**
 * 본인 통지. 보류 중에는 비밀유지 요청이 없을 때만 적고 보낸다. 끝난 보류는 본인에게 알리기로 정한 것
 * (비밀유지 없음, "보류 중에만 숨김", "알림")이면 통지 기록을 적을 때까지 안내하고 대시보드가 알린다.
 */
function NoticePart({ hold, onChanged }: { hold: RetentionHoldView; onChanged: OnChanged }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useRetentionApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const [answer, setAnswer] = useState(hold.noticeAnswer ?? '');
  const [permitted, setPermitted] = useState(hold.noticePermitted);
  const [record, setRecord] = useState(hold.noticeRecord ?? '');
  const [preview, setPreview] = useState<RetentionNoticePreview | null>(null);
  const [busy, setBusy] = useState(false);
  const headingRef = useRef<HTMLHeadingElement>(null);
  const previewRef = useRef<HTMLButtonElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const status = useActionStatus();
  const { errors, bind, show, setErrors } = useFieldFocus(['answer', 'record'], { answer, record });

  const writable = hold.active ? hold.secrecy === false : hold.noticeExpectedAfterEnd;
  useUnsavedInput(
    writable &&
      !sameValues(
        [answer, permitted, record.trim()],
        [hold.noticeAnswer ?? '', hold.noticePermitted, hold.noticeRecord ?? ''],
      ),
  );
  if (!writable) {
    return (
      <section aria-labelledby="kasl-retention-notice" className="mb-8">
        <h2 id="kasl-retention-notice" className="mb-2 text-xl font-bold">
          {t('kasl.retention.notice.title')}
        </h2>
        <p>{t(hold.active ? 'kasl.retention.notice.secret' : 'kasl.retention.notice.endedNone')}</p>
      </section>
    );
  }

  const showNotice = (found: HoldErrors) => {
    const answerError = found.answer ?? found.noticeAnswer;
    const recordError = found.record ?? found.noticeRecord;
    show({
      ...(answerError === undefined ? {} : { answer: answerError }),
      ...(recordError === undefined ? {} : { record: recordError }),
    });
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    status.start();
    api
      .recordNotice(hold.id, {
        answer: answer.trim() === '' ? null : answer.trim(),
        permitted,
        record: record.trim() === '' ? null : record.trim(),
        version: hold.version,
      })
      .then(
        async (next) => {
          setErrors({});
          await onChanged(next);
          // 같은 화면에 머물므로 이 구역의 상태 줄만 알린다
          status.succeed((time) => t('kasl.retention.notice.saved', { time }));
        },
        (error: unknown) => {
          failOn(status, error, showNotice);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  /** 보낼 통지를 불러와 확인 대화상자로 보인다. 불러오는 동안에는 저장도 다시 누르기도 받지 않는다 */
  const openPreview = () => {
    if (busy) return;
    setBusy(true);
    status.start();
    api
      .noticePreview(hold.id)
      .then(
        (loaded) => {
          status.reset();
          setPreview(loaded);
        },
        (error: unknown) => {
          status.fail(error, { as: 'action' });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const send = () => {
    setBusy(true);
    api
      .sendNotice(hold.id, hold.version)
      .then(
        async (next) => {
          setPreview(null);
          await onChanged(next);
          notify(t('kasl.retention.notice.sent'));
          // 보낸 뒤 더 보낼 수 없게 되면 연 버튼이 사라진다
          focusAfterRender(() => previewRef.current ?? headingRef.current);
        },
        async (error: unknown) => {
          // 그사이 바뀐 보류(409)면 최신 버전이 그려진 뒤에 대화상자 안에 알린다: 다시 누르면 최신 버전으로 보낸다
          const reloaded = isConflict(error);
          if (reloaded) {
            await onChanged().catch(() => undefined);
            await reloadedResultsShown();
          }
          showFailure(error, { reloaded });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <section aria-labelledby="kasl-retention-notice" className="mb-8">
      <h2
        id="kasl-retention-notice"
        ref={headingRef}
        tabIndex={-1}
        className="mb-2 text-xl font-bold"
      >
        {t('kasl.retention.notice.title')}
      </h2>
      <p className="text-text-muted mb-3">{t('kasl.retention.notice.help')}</p>
      {!hold.active && hold.noticeMissing && (
        <div className="mb-3" data-kasl-retention-notice-after-end="">
          <Notice tone="warning" title={t('kasl.retention.notice.afterEnd.title')}>
            {t('kasl.retention.notice.afterEnd.body')}
          </Notice>
        </div>
      )}
      {hold.noticeSentAt !== null && (
        <p className="mb-3">
          {t('kasl.retention.notice.sentAt', {
            at: formatDateTime(hold.noticeSentAt, locale),
            name: hold.noticeSentByName ?? '',
          })}
        </p>
      )}
      <AdminForm onSubmit={save}>
        <TextAreaField
          label={t('kasl.retention.field.noticeAnswer')}
          help={t('kasl.retention.field.noticeAnswer.help')}
          rows={2}
          maxLength={500}
          value={answer}
          error={errors.answer}
          inputRef={bind('answer')}
          onChange={setAnswer}
        />
        <CheckboxField
          label={t('kasl.retention.field.noticePermitted')}
          value={permitted}
          onChange={setPermitted}
        />
        <TextAreaField
          label={t('kasl.retention.field.noticeRecord')}
          help={t('kasl.retention.field.noticeRecord.help')}
          rows={2}
          maxLength={500}
          value={record}
          error={errors.record}
          inputRef={bind('record')}
          onChange={setRecord}
        />
        <div className="flex flex-wrap gap-2">
          <Button type="submit" aria-disabled={busy ? true : undefined}>
            {t('kasl.retention.notice.save')}
          </Button>
          {hold.noticeSendable && (
            <Button ref={previewRef} aria-disabled={busy ? true : undefined} onClick={openPreview}>
              {t('kasl.retention.notice.preview')}
            </Button>
          )}
        </div>
        <ActionStatus state={status.state} />
      </AdminForm>
      <ConfirmDialog
        open={preview !== null && hold.noticeSendable}
        title={t('kasl.retention.notice.send')}
        description={
          <>
            <p>{t('kasl.retention.notice.send.body', { to: preview?.to ?? '' })}</p>
            {hold.noticeSentAt !== null && (
              <p className="mt-2">
                {t('kasl.retention.notice.send.again', {
                  at: formatDateTime(hold.noticeSentAt, locale),
                })}
              </p>
            )}
          </>
        }
        confirmLabel={t('kasl.retention.notice.send')}
        busy={busy}
        onConfirm={send}
        onCancel={() => {
          setPreview(null);
        }}
      >
        {preview !== null && (
          <>
            <p className="mb-2 font-bold break-words">{preview.subject}</p>
            <p className="border-line rounded border p-3 break-words whitespace-pre-wrap">
              {preview.text}
            </p>
          </>
        )}
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </ConfirmDialog>
    </section>
  );
}

/**
 * 본인의 열람 요구. 10일 안에 답한다. 보류를 숨겨도 "정보가 없다"고 답하지 않는다. 요구는 정보주체 요구 기록에
 * 이 보류와 이어 적고, 답한 날을 적으면 종결한다. 기한 사흘 전부터 대시보드가 알린다. 보류가 끝나도 열린 요구에 답할 의무는
 * 남는다: 끝난 보류에는 새 요구를 적지 않고, 열린 요구의 답한 날과 메모만 적는다.
 */
function AccessRequestPart({
  hold,
  today,
  onChanged,
}: {
  hold: RetentionHoldView;
  today: string;
  onChanged: OnChanged;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  // 이 화면에서 고칠 수 있는 가장 최근 요구(열려 있는 것). 이것이 있으면 새 요구를 추가하지 않고 이 요구를 고친다
  const editable = hold.accessRequests.find((request) => request.editableHere && !request.closed);
  const [open, setOpen] = useState<'add' | 'edit' | null>(null);
  const status = useActionStatus();
  // 답한 날을 적어 종결하면 연 행의 버튼이 사라진다
  const [headingRef, focusHeading] = useRemovedRowFocus<HTMLHeadingElement>();
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);

  return (
    <section aria-labelledby="kasl-retention-access" className="mb-8">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-3">
        <h2 id="kasl-retention-access" ref={headingRef} className="text-xl font-bold">
          {t('kasl.retention.access.title')}
        </h2>
        {hold.active && editable === undefined && (
          <Button
            onClick={() => {
              status.reset();
              setOpen('add');
            }}
          >
            {t('kasl.retention.access.add')}
          </Button>
        )}
      </div>
      <HelpParagraph
        className="text-text-muted mb-3"
        subject={t('kasl.retention.access.title')}
        moreHelp={t('kasl.retention.access.help.more')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.retention.access.help.basis.article'),
          t('kasl.retention.access.help.basis.summary'),
        )}
      >
        {t('kasl.retention.access.help')}
      </HelpParagraph>
      <ActionStatus state={status.state} className="mb-2" />
      <DataTable
        caption={t('kasl.retention.access.caption')}
        summary={t('kasl.retention.access.summary')}
        empty={t('kasl.retention.access.empty')}
        columns={[
          {
            id: 'requestedOn',
            nowrap: true,
            header: t('kasl.retention.field.requestedOn'),
            rowHeader: true,
            cell: (request) => day(request.requestedOn),
          },
          {
            id: 'channel',
            nowrap: true,
            header: t('kasl.retention.field.accessChannel'),
            cell: (request) => t(`kasl.retention.accessChannel.${request.channel}`),
          },
          {
            id: 'state',
            nowrap: true,
            header: t('kasl.retention.access.column.state'),
            cell: (request) => (
              <span data-kasl-retention-access-state="">
                {request.answeredOn !== null
                  ? t('kasl.retention.access.answered', {
                      received: day(request.requestedOn),
                      answered: day(request.answeredOn),
                    })
                  : request.closed
                    ? t('kasl.retention.access.closedElsewhere')
                    : t(
                        request.deadline < today
                          ? 'kasl.retention.access.overdue'
                          : 'kasl.retention.access.deadline',
                        { received: day(request.requestedOn), deadline: day(request.deadline) },
                      )}
              </span>
            ),
          },
          {
            id: 'record',
            header: t('kasl.retention.access.column.record'),
            cell: (request) => (
              <TextLink to={`${PRIVACY_REQUESTS_PATH}/${request.id}`}>
                {t('kasl.retention.access.open')}
              </TextLink>
            ),
          },
        ]}
        rows={hold.accessRequests}
        getRowId={(request) => String(request.id)}
        getRowName={(request) => day(request.requestedOn)}
        rowActions={(request) =>
          request.id === editable?.id
            ? [
                {
                  id: 'edit',
                  label: t('kasl.retention.access.edit'),
                  onSelect: () => {
                    status.reset();
                    setOpen('edit');
                  },
                },
              ]
            : []
        }
      />
      {hold.active && editable !== undefined && (
        <p className="mt-3">{t('kasl.retention.access.oneAtATime')}</p>
      )}
      {!hold.active && <p className="mt-3">{t('kasl.retention.access.ended')}</p>}
      {open !== null && (
        <AccessRequestDialog
          hold={hold}
          editing={open === 'edit' ? editable : undefined}
          today={today}
          onSaved={async (next) => {
            setOpen(null);
            await onChanged(next);
            status.succeed((time) => t('kasl.retention.access.saved', { time }));
            focusHeading();
          }}
          onClose={() => {
            setOpen(null);
          }}
        />
      )}
    </section>
  );
}

/**
 * 열람 요구를 추가하거나(`editing` 없음) 열려 있는 요구의 기록을 고치는 대화상자. 고칠 때의 첫 초점은 답한 날이다: 대개 그것을 적으러
 * 연다. 실패하면 입력을 그대로 두고 이유를 대화상자 안에 보인다.
 */
function AccessRequestDialog({
  hold,
  editing,
  today,
  onSaved,
  onClose,
}: {
  hold: RetentionHoldView;
  editing: RetentionHoldView['accessRequests'][number] | undefined;
  today: string;
  /** 저장했다. 화면이 대화상자를 닫고 보류를 새로 읽은 뒤 알린다 */
  onSaved: (next: RetentionHoldView) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useRetentionApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const firstRef = useRef<HTMLElement | null>(null);
  const [requestedOn, setRequestedOn] = useState(editing?.requestedOn ?? '');
  const [channel, setChannel] = useState<string>(editing?.channel ?? '');
  const [note, setNote] = useState(editing?.note ?? '');
  const [answeredOn, setAnsweredOn] = useState(editing?.answeredOn ?? '');
  useUnsavedInput(
    !sameValues(
      [requestedOn, channel, note, answeredOn],
      [
        editing?.requestedOn ?? '',
        editing?.channel ?? '',
        editing?.note ?? '',
        editing?.answeredOn ?? '',
      ],
    ),
  );
  const [busy, setBusy] = useState(false);
  const { errors, bind, show } = useFieldFocus(['requestedOn', 'channel', 'answeredOn', 'note'], {
    requestedOn,
    channel,
    // 답한 날의 오류는 받은 날에 따라 달라진다
    answeredOn: `${requestedOn} ${answeredOn}`,
    note,
  });
  const chosenChannel = ACCESS_CHANNELS.find((each) => each === channel);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: HoldErrors = {};
    if (requestedOn === '' || requestedOn > today) {
      found.requestedOn = t('kasl.retention.field.requestedOn.required');
    }
    if (chosenChannel === undefined) found.channel = t('kasl.retention.field.choice.required');
    if (answeredOn !== '' && (answeredOn < requestedOn || answeredOn > today)) {
      found.answeredOn = t('kasl.retention.field.answeredOn.invalid');
    }
    if (Object.keys(found).length > 0 || chosenChannel === undefined) {
      show(found);
      return;
    }
    show({});
    setBusy(true);
    api
      .accessRequest(hold.id, {
        requestedOn,
        channel: chosenChannel,
        note: note.trim() === '' ? null : note.trim(),
        answeredOn: answeredOn === '' ? null : answeredOn,
      })
      .then(onSaved, (error: unknown) => {
        const fields = fieldErrorsFromApi<HoldErrors>(error);
        if (fields !== undefined && Object.keys(fields).length > 0) show(fields);
        else showFailure(error);
      })
      .finally(() => {
        setBusy(false);
      });
  };

  const guard = useCloseGuard(busy, onClose);
  const title = t(
    editing === undefined ? 'kasl.retention.access.add' : 'kasl.retention.access.edit',
  );

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      description={t('kasl.retention.access.dialog')}
      initialFocus={firstRef}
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
            {t(editing === undefined ? 'kasl.retention.access.add' : 'kasl.retention.access.save')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={submit}>
        <TextField
          label={t('kasl.retention.field.requestedOn')}
          help={t('kasl.retention.field.requestedOn.help')}
          required
          type="date"
          autoComplete="off"
          max={today}
          readOnly={!hold.active}
          value={requestedOn}
          error={errors.requestedOn}
          inputRef={(element) => {
            bind('requestedOn')(element);
            if (editing === undefined) firstRef.current = element;
          }}
          onChange={setRequestedOn}
        />
        <RadioGroupField
          label={t('kasl.retention.field.accessChannel')}
          help={t('kasl.retention.field.accessChannel.help')}
          moreHelp={t('kasl.retention.field.accessChannel.help.more')}
          basis={lawBasis(
            'pipaDecree',
            t('kasl.retention.field.accessChannel.help.basis.article'),
            t('kasl.retention.field.accessChannel.help.basis.summary'),
          )}
          required
          name={`kasl-retention-access-channel-${hold.id}`}
          value={channel}
          error={errors.channel}
          inputRef={bind('channel')}
          onChange={setChannel}
          options={ACCESS_CHANNELS.map((each) => ({
            value: each,
            label: t(`kasl.retention.accessChannel.${each}`),
          }))}
        />
        <TextField
          label={t('kasl.retention.field.answeredOn')}
          help={t('kasl.retention.field.answeredOn.help')}
          type="date"
          autoComplete="off"
          max={today}
          value={answeredOn}
          error={errors.answeredOn}
          inputRef={(element) => {
            bind('answeredOn')(element);
            if (editing !== undefined) firstRef.current = element;
          }}
          onChange={setAnsweredOn}
        />
        <TextAreaField
          label={t('kasl.retention.field.accessNote')}
          help={t('kasl.retention.field.accessNote.help')}
          rows={2}
          maxLength={500}
          value={note}
          error={errors.note}
          inputRef={bind('note')}
          onChange={setNote}
        />
      </AdminForm>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}

/** 수사기관에 넘긴 자료의 목록. 저장은 제공 기록·대장 하나이고 이 보류와 이어진다. 끝난 보류에도 추가할 수 있다. */
function ProvisionPart({ hold }: { hold: RetentionHoldView }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { kindName } = useDataSubjectKinds('provisions', undefined);
  const day = (value: string | null) =>
    value === null
      ? t('kasl.retention.detail.none')
      : formatDate(`${value}T00:00:00+09:00`, locale);
  return (
    <section aria-labelledby="kasl-retention-provision" className="mb-8">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-3">
        <h2 id="kasl-retention-provision" className="text-xl font-bold">
          {t('kasl.retention.provision.title')}
        </h2>
        <LinkButton to={retentionProvisionNewPath(hold.id)}>
          {t('kasl.retention.provision.add')}
        </LinkButton>
      </div>
      <p className="text-text-muted mb-2">{t('kasl.retention.provision.help')}</p>
      <DataTable
        caption={t('kasl.retention.provision.caption')}
        empty={t('kasl.retention.provision.empty')}
        columns={[
          {
            id: 'providedOn',
            nowrap: true,
            header: t('kasl.retention.field.providedOn'),
            rowHeader: true,
            cell: (provision) => day(provision.providedOn),
          },
          {
            id: 'recipient',
            header: t('kasl.retention.field.recipient'),
            cell: (provision) => provision.recipientOrg,
          },
          {
            id: 'purpose',
            header: t('kasl.retention.field.purpose'),
            cell: (provision) => provision.purpose,
          },
          {
            id: 'items',
            header: t('kasl.retention.field.items'),
            cell: (provision) => provision.items,
          },
          {
            id: 'subjects',
            header: t('kasl.privacyProvisions.column.subjects'),
            cell: (provision) => (
              <span className="flex flex-col gap-1">
                {provision.scopes.map((scope) => (
                  <span key={scope.id}>{scopeLine(t, scope, kindName, locale)}</span>
                ))}
              </span>
            ),
          },
          {
            id: 'requestType',
            header: t('kasl.retention.field.requestType'),
            cell: (provision) => {
              const type =
                provision.requestType === null
                  ? basisLabel(t, provision.basisArticle, provision.basisItem)
                  : `${t(`kasl.retention.provisionType.${provision.requestType}`)} · ${basisLabel(t, provision.basisArticle, provision.basisItem)}`;
              return provision.legalBasisNote === null
                ? type
                : `${type} (${provision.legalBasisNote})`;
            },
          },
          {
            id: 'visibility',
            header: t('kasl.retention.field.visibility'),
            cell: (provision) =>
              provision.visibility === null
                ? t('kasl.retention.detail.none')
                : provision.hiddenBasis === null
                  ? t(`kasl.retention.visibility.${provision.visibility}`)
                  : `${t(`kasl.retention.visibility.${provision.visibility}`)} (${provision.hiddenBasis})`,
          },
          {
            id: 'choiceReason',
            header: t('kasl.retention.field.choiceReason'),
            cell: (provision) => provision.choiceReason ?? t('kasl.retention.detail.none'),
          },
        ]}
        rows={hold.provisions}
        getRowId={(provision) => String(provision.id)}
        getRowName={(provision) => day(provision.providedOn)}
      />
      <p className="mt-2">{t('kasl.retention.provision.ledger')}</p>
    </section>
  );
}
