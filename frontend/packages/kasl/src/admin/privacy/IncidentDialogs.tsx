import { useKaslAdminT } from '../messages/index.ts';
import { useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { hasProblemCode, isApiError, isConflict } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import {
  AdminForm,
  CheckboxField,
  NumberField,
  RadioGroupField,
  TextAreaField,
  TextField,
} from '../AdminForm.tsx';
import { Button, TextLink } from '../Button.tsx';
import { kstLocalInstant } from '../content/kst.ts';
import { DateTimeField } from '../DateTimeField.tsx';
import { describeManageError, reloadedResultsShown, useManageAction } from '../manage/actions.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { useFieldErrors } from './field-errors.ts';
import {
  NOTICE_KIND_CODES,
  type NoticeKindCode,
  kindCode,
  kindOf,
} from './IncidentNoticeQuestions.tsx';
import {
  MANUAL_CHANNEL,
  type IncidentGroup,
  INCIDENT_GROUPS,
  type NoticeDraftView,
  type POSTING_CHANNEL,
  PRIVACY_INCIDENTS_URL,
  type PrivacyIncident,
  VARIANT_ALL,
  VARIANT_POSTING,
  lateDuties,
  mailCountOf,
  resultUnconfirmed,
  noticeDraftPath,
  noticeDraftUrl,
  privacyIncidentUrl,
  usePrivacyIncidentsApi,
} from './incidents-api.ts';
import { useLawBasis } from '../legal-basis.ts';
import { useLocale } from '../../i18n/react.tsx';
import { formatNumber } from '../../i18n/format.ts';

const DAY = 86_400_000;

type ManualField =
  | 'source'
  | 'variant'
  | 'kind'
  | 'text'
  | 'noticedAt'
  | 'manualMethod'
  | 'recipientCount'
  | 'audience'
  | 'postingLocation'
  | 'postingUntil';
type ManualErrors = Partial<Record<ManualField, string>>;

const MANUAL_ORDER: readonly (keyof ManualErrors)[] = [
  'noticedAt',
  'manualMethod',
  'recipientCount',
  'postingLocation',
  'postingUntil',
  'audience',
  'source',
  'variant',
  'kind',
  'text',
];

/** 변경 뒤 사고와 목록, 대시보드 알림을 새로 고친다 */
function useIncidentSaved() {
  const queryClient = useQueryClient();
  return async (updated: PrivacyIncident) => {
    queryClient.setQueryData(apiKey(privacyIncidentUrl(updated.id)), updated);
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: [PRIVACY_INCIDENTS_URL] }),
      queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
    ]);
  };
}

/** 그사이 바뀐 사고(409)를 다시 불러와 화면에 그려질 때까지 기다린다. 대화상자의 입력은 그대로다 */
function useIncidentReload() {
  const queryClient = useQueryClient();
  return async (id: number) => {
    await queryClient.invalidateQueries({ queryKey: apiKey(privacyIncidentUrl(id)) });
    await reloadedResultsShown();
  };
}

/** 유출을 안 때와 지금 사이인지 */
const sinceKnown = (at: string, knownAt: string) =>
  Date.parse(at) >= Date.parse(knownAt) && Date.parse(at) <= Date.now();

/**
 * 직접 알림(메일·문자·전화·서면, `MANUAL`)이나 홈페이지 게시(`POSTING`)의 기록. 화면 밖에서 한 통지를 사고에 적는다.
 * 게시는 연락처를 모르는 사람에게 알리는 길이고 30일 이상이어야 한다(시행령 제39조 ③). 알린 글은 이 화면의 통지문(또는 게시문)이거나,
 * 화면 밖에서 이미 쓴 다른 글이면 그 전체를 붙여 넣는다: 실제로 알린 글이 기록에 남아야 한다
 */
export function ManualNoticeDialog({
  incident,
  draftView,
  postingMinDays,
  channel,
  onClose,
}: {
  incident: PrivacyIncident;
  /** 이 사고의 통지문. 아직 불러오지 못했으면 null */
  draftView: NoticeDraftView | null;
  /** 홈페이지 게시의 최소 일수(사고 프로필, 시행령 제39조 ③) */
  postingMinDays: number;
  channel: typeof MANUAL_CHANNEL | typeof POSTING_CHANNEL;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = usePrivacyIncidentsApi();
  const notify = useNotify();
  const saved = useIncidentSaved();
  const reload = useIncidentReload();
  const queryClient = useQueryClient();
  const [source, setSource] = useState<'DRAFT' | 'OTHER' | ''>('');
  const [variant, setVariant] = useState('');
  const [kind, setKind] = useState<NoticeKindCode | ''>('');
  const [text, setText] = useState('');
  const [noticedAt, setNoticedAt] = useState('');
  const [method, setMethod] = useState('');
  const [count, setCount] = useState('');
  const [audience, setAudience] = useState('');
  const [location, setLocation] = useState('');
  const [until, setUntil] = useState('');
  const [errors, setErrors] = useFieldErrors<ManualErrors>({
    source,
    variant,
    kind,
    text,
    noticedAt,
    manualMethod: method,
    recipientCount: count,
    audience,
    postingLocation: location,
    postingUntil: `${noticedAt} ${until}`,
  });
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [elements] = useState(() => new Map<keyof ManualErrors, HTMLElement>());
  const refFor = (field: keyof ManualErrors) => (element: HTMLElement | null) => {
    if (element === null) elements.delete(field);
    else elements.set(field, element);
  };
  const cancelRef = useRef<HTMLButtonElement>(null);
  const formId = useId();
  const manual = channel === MANUAL_CHANNEL;
  const focusAfterRender = useFocusAfterRender();
  // 입력한 내용이 있으면 닫기 전에 이 대화상자 안에서 묻는다(대화상자 위에 대화상자를 띄우지 않는다)
  const [leaving, setLeaving] = useState(false);
  const dirty = [source, kind, text, noticedAt, method, count, audience, location, until].some(
    (value) => value !== '',
  );
  const keepRef = useRef<HTMLButtonElement>(null);
  const close = () => {
    if (busy) return;
    // 묻는 중의 Esc는 계속 입력이다: 두 번 눌러 입력한 내용을 잃지 않는다
    if (leaving) {
      setLeaving(false);
      focusAfterRender(cancelRef);
      return;
    }
    if (!dirty) {
      onClose();
      return;
    }
    setLeaving(true);
    focusAfterRender(keepRef);
  };

  const draft = draftView?.draft ?? null;
  const variants =
    draft === null
      ? []
      : manual
        ? [VARIANT_ALL, ...INCIDENT_GROUPS].filter((name) => name in draft.texts)
        : [VARIANT_POSTING].filter((name) => name in draft.texts);
  const complete = (name: string) =>
    draftView?.missing.every((item) => item.variant !== name) ?? false;
  const usable = variants.filter(complete);
  const [onlyVariant] = variants.length === 1 ? variants : [];

  const show = (found: ManualErrors) => {
    setErrors(found);
    const first = MANUAL_ORDER.find((field) => found[field] !== undefined);
    const element = first === undefined ? undefined : elements.get(first);
    if (element !== undefined) focusByCode(element);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    // 닫을지 묻는 중의 Enter는 저장이 아니다
    if (busy || leaving) return;
    setFailure(null);
    const found: ManualErrors = {};
    const chosen = onlyVariant ?? variant;
    if (source === '') found.source = t('kasl.privacyIncidents.draft.manual.source.required');
    if (source === 'DRAFT' && chosen === '') {
      found.variant = t('kasl.privacyIncidents.draft.manual.variant.required');
    }
    if (source === 'OTHER') {
      if (kind === '') found.kind = t('kasl.privacyIncidents.error.noticeKind');
      if (text.trim() === '') found.text = t('kasl.privacyIncidents.draft.manual.text.required');
    }
    // 기한은 기록한 때가 아니라 실제로 알린 때로 따진다(시행령 제39조 ①)
    const at = kstLocalInstant(noticedAt);
    if (at === null || !sinceKnown(at, incident.knownAt)) {
      found.noticedAt = t(
        manual
          ? 'kasl.privacyIncidents.error.noticedAt'
          : 'kasl.privacyIncidents.error.noticedAt.posting',
      );
    }
    if (manual) {
      if (method.trim() === '') found.manualMethod = t('kasl.privacyIncidents.error.manualMethod');
      if (count.trim() !== '' && !/^\d{1,9}$/.test(count.trim())) {
        found.recipientCount = t('kasl.privacyIncidents.error.recipientCount');
      }
    } else {
      if (location.trim() === '') {
        found.postingLocation = t('kasl.privacyIncidents.error.postingLocation');
      }
      if (until === '') found.postingUntil = t('kasl.privacyIncidents.error.postingUntil');
      else if (
        at !== null &&
        Date.parse(until) < Date.parse(noticedAt.slice(0, 10)) + postingMinDays * DAY
      ) {
        found.postingUntil = t('kasl.privacyIncidents.error.postingMin', {
          days: postingMinDays,
        });
      }
    }
    if (Object.keys(found).length > 0 || source === '' || at === null) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    const optional = (value: string) => (value.trim() === '' ? null : value.trim());
    api
      .recordNotice(incident.id, {
        ...(source === 'DRAFT'
          ? { source, variant: chosen, ...(draft === null ? {} : { draftVersion: draft.version }) }
          : { source, text: text.trim(), ...(kind === '' ? {} : kindOf(kind)) }),
        channel,
        noticedAt: at,
        audience: optional(audience),
        version: incident.version,
        ...(manual
          ? {
              manualMethod: method.trim(),
              recipientCount: count.trim() === '' ? null : Number(count.trim()),
            }
          : { postingLocation: location.trim(), postingUntil: until }),
      })
      .then(
        async (updated) => {
          await saved(updated);
          onClose();
          notify(
            t(
              manual ? 'kasl.privacyIncidents.manual.saved' : 'kasl.privacyIncidents.posting.saved',
            ),
          );
        },
        async (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const fromServer: ManualErrors = {};
            for (const fieldError of error.fieldErrors) {
              const field = fieldError.field as keyof ManualErrors;
              if (MANUAL_ORDER.includes(field)) fromServer[field] ??= fieldError.message;
            }
            if (Object.keys(fromServer).length > 0) {
              show(fromServer);
              return;
            }
          }
          const reloaded = isConflict(error);
          if (hasProblemCode(error, 'preview-stale')) {
            // 그사이 통지문이 바뀌었다: 최신 통지문을 불러오고, 그 글로 알렸는지 다시 확인하게 한다
            await queryClient.invalidateQueries({ queryKey: apiKey(noticeDraftUrl(incident.id)) });
          } else if (reloaded) await reload(incident.id);
          setFailure(describeManageError(error, t, { reloaded })?.message ?? null);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const prefix = manual ? 'kasl.privacyIncidents.manual' : 'kasl.privacyIncidents.posting';
  return (
    // eslint-disable-next-line kasl/dialog-close-guard -- 이 대화상자가 스스로 묻는다(`leaving`)
    <AdminDialog
      open
      title={t(`${prefix}.title`)}
      description={t(`${prefix}.description`)}
      initialFocus={cancelRef}
      pinFooter
      onClose={close}
      footer={
        leaving ? (
          <>
            <p role="alert" className="w-full">
              {t('kasl.privacyIncidents.draft.manual.leave')}
            </p>
            <Button
              ref={keepRef}
              onClick={() => {
                setLeaving(false);
                focusAfterRender(cancelRef);
              }}
            >
              {t('kasl.privacyIncidents.draft.manual.leave.keep')}
            </Button>
            <Button variant="danger" onClick={onClose}>
              {t('kasl.privacyIncidents.draft.manual.leave.close')}
            </Button>
          </>
        ) : (
          <>
            <Button ref={cancelRef} onClick={close}>
              {t('kasl.confirm.cancel')}
            </Button>
            <Button
              type="submit"
              form={formId}
              variant="primary"
              aria-disabled={busy ? true : undefined}
            >
              {t(`${prefix}.save`)}
            </Button>
          </>
        )
      }
    >
      <AdminForm
        id={formId}
        onSubmit={submit}
        onChange={() => {
          // 다시 입력하면 계속하는 것이다: 닫을지 묻기를 거둔다
          setLeaving(false);
        }}
      >
        <DateTimeField
          label={t(
            manual
              ? 'kasl.privacyIncidents.field.noticedAt'
              : 'kasl.privacyIncidents.field.noticedAt.posting',
          )}
          help={t(
            manual
              ? 'kasl.privacyIncidents.field.noticedAt.help'
              : 'kasl.privacyIncidents.field.noticedAt.posting.help',
          )}
          basis={lawBasis(
            'pipaDecree',
            t('kasl.privacyIncidents.field.noticedAt.help.basis.article'),
            t('kasl.privacyIncidents.field.noticedAt.help.basis.summary'),
          )}
          required
          nowButton
          value={noticedAt}
          error={errors.noticedAt}
          inputRef={refFor('noticedAt')}
          onChange={setNoticedAt}
        />
        {manual ? (
          <>
            <TextField
              label={t('kasl.privacyIncidents.field.manualMethod')}
              help={t('kasl.privacyIncidents.field.manualMethod.help')}
              moreHelp={t('kasl.privacyIncidents.field.manualMethod.help.more')}
              required
              maxLength={500}
              autoComplete="off"
              value={method}
              error={errors.manualMethod}
              inputRef={refFor('manualMethod')}
              onChange={setMethod}
            />
            <NumberField
              label={t('kasl.privacyIncidents.field.recipientCount')}
              unit={t('kasl.unit.people')}
              maxDigits={9}
              help={t('kasl.privacyIncidents.field.recipientCount.help')}
              value={count}
              error={errors.recipientCount}
              inputRef={refFor('recipientCount')}
              onChange={setCount}
            />
          </>
        ) : (
          <>
            <TextField
              label={t('kasl.privacyIncidents.field.postingLocation')}
              help={t('kasl.privacyIncidents.field.postingLocation.help')}
              moreHelp={t('kasl.privacyIncidents.field.postingLocation.help.more')}
              required
              maxLength={500}
              autoComplete="off"
              value={location}
              error={errors.postingLocation}
              inputRef={refFor('postingLocation')}
              onChange={setLocation}
            />
            <TextField
              label={t('kasl.privacyIncidents.field.postingUntil')}
              help={t('kasl.privacyIncidents.field.postingUntil.help', {
                days: postingMinDays,
              })}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.field.postingUntil.help.basis.article'),
                t('kasl.privacyIncidents.field.postingUntil.help.basis.summary'),
              )}
              required
              type="date"
              autoComplete="off"
              value={until}
              error={errors.postingUntil}
              inputRef={refFor('postingUntil')}
              onChange={setUntil}
            />
          </>
        )}
        <TextField
          label={t('kasl.privacyIncidents.field.audience')}
          help={t('kasl.privacyIncidents.field.audience.help')}
          moreHelp={t('kasl.privacyIncidents.field.audience.help.more')}
          maxLength={200}
          autoComplete="off"
          value={audience}
          error={errors.audience}
          inputRef={refFor('audience')}
          onChange={setAudience}
        />
        <RadioGroupField
          label={t('kasl.privacyIncidents.draft.manual.source')}
          name="noticeSource"
          required
          value={source}
          error={errors.source}
          inputRef={refFor('source')}
          onChange={(value) => {
            setSource(value as typeof source);
          }}
          options={[
            {
              value: 'DRAFT',
              label: t(
                manual
                  ? 'kasl.privacyIncidents.draft.manual.source.draft'
                  : 'kasl.privacyIncidents.draft.manual.source.posting',
              ),
              disabled: usable.length === 0,
              ...(usable.length === 0
                ? {
                    help: t(
                      manual
                        ? 'kasl.privacyIncidents.draft.manual.source.none'
                        : 'kasl.privacyIncidents.draft.manual.source.none.posting',
                    ),
                  }
                : manual
                  ? {}
                  : { help: t('kasl.privacyIncidents.draft.posting.record.text') }),
            },
            {
              value: 'OTHER',
              label: t(
                manual
                  ? 'kasl.privacyIncidents.draft.manual.source.other'
                  : 'kasl.privacyIncidents.draft.manual.source.posting.other',
              ),
            },
          ]}
        />
        {source === 'DRAFT' && draft !== null && (
          <>
            {onlyVariant === undefined && (
              <RadioGroupField
                label={t('kasl.privacyIncidents.draft.manual.variant')}
                name="noticeVariant"
                required
                value={variant}
                error={errors.variant}
                inputRef={refFor('variant')}
                onChange={setVariant}
                options={variants.map((name) => ({
                  value: name,
                  label: t('kasl.privacyIncidents.draft.variant.group', {
                    group: t(`kasl.privacyIncidents.group.${name as IncidentGroup}`),
                  }),
                  ...(complete(name)
                    ? {}
                    : {
                        disabled: true,
                        help: t('kasl.privacyIncidents.draft.manual.source.none'),
                      }),
                }))}
              />
            )}
            <p>
              {t(`kasl.privacyIncidents.draft.kind.${kindCode(draft.kind, draft.purpose)}`)}{' '}
              <TextLink
                to={noticeDraftPath(incident.id, {
                  tab: onlyVariant ?? (variant === '' ? (variants[0] ?? VARIANT_ALL) : variant),
                })}
                newWindow
              >
                {t(
                  manual
                    ? 'kasl.privacyIncidents.draft.manual.open'
                    : 'kasl.privacyIncidents.draft.posting.open',
                )}
              </TextLink>
            </p>
          </>
        )}
        {source === 'OTHER' && (
          <>
            <RadioGroupField
              label={t('kasl.privacyIncidents.noticeKind')}
              help={t('kasl.privacyIncidents.noticeKind.recording.help')}
              moreHelp={t('kasl.privacyIncidents.noticeKind.help.more')}
              basis={lawBasis(
                'pipa',
                t('kasl.privacyIncidents.noticeKind.help.basis.article'),
                t('kasl.privacyIncidents.noticeKind.help.basis.summary'),
              )}
              name="noticeKind"
              required
              value={kind}
              error={errors.kind}
              inputRef={refFor('kind')}
              onChange={(value) => {
                setKind(value as NoticeKindCode);
              }}
              options={NOTICE_KIND_CODES.map((code) => ({
                value: code,
                label: t(`kasl.privacyIncidents.draft.kind.${code}`),
                help: t(`kasl.privacyIncidents.draft.kind.${code}.help`),
              }))}
            />
            <TextAreaField
              label={t(
                manual
                  ? 'kasl.privacyIncidents.draft.manual.source.other.text'
                  : 'kasl.privacyIncidents.draft.manual.source.posting.other.text',
              )}
              help={t(
                manual
                  ? 'kasl.privacyIncidents.draft.manual.source.other.help'
                  : 'kasl.privacyIncidents.draft.manual.source.posting.other.help',
              )}
              required
              rows={8}
              maxLength={20000}
              autoComplete="off"
              value={text}
              error={errors.text}
              inputRef={refFor('text')}
              onChange={setText}
            />
          </>
        )}
        {failure !== null && (
          <div role="alert">
            <Notice tone="danger">{failure}</Notice>
          </div>
        )}
      </AdminForm>
    </AdminDialog>
  );
}

interface CloseErrors {
  mitigation?: string;
  lateReason?: string;
  noticeCoverageConfirmed?: string;
  possibilityResultConfirmed?: string;
}
const CLOSE_ORDER = [
  'noticeCoverageConfirmed',
  'possibilityResultConfirmed',
  'mitigation',
  'lateReason',
] as const;

/**
 * 사고 종결. 피해를 줄이려고 한 조치(제34조 ③)는 꼭 적는다. 첫 통지나 신고가 기한을 넘겼으면 그 까닭도 꼭 적는다
 * (시행령 제39조 ① 단서, 제40조 ① 단서). 메일 통지가 없는 유출 대상(`uncovered`)이나 전송에 실패한 이메일이 있으면 직접 알림이나 게시로 알렸는지
 * 확인을 받는다: 그 기록이 어느 대상에게 닿았는지 셈할 수 없다. 유출 가능성을 알린 사람에게 결과를 알렸는지도 같은 까닭으로 확인받는다. 종결하면 다시 열기 전에는 통지를 더하거나 고칠 수 없다
 */
export function CloseIncidentDialog({
  incident,
  uncovered,
  undelivered,
  onClose,
}: {
  incident: PrivacyIncident;
  /** 이메일로 통지한 것으로 세지 않는 유출 대상 */
  uncovered: readonly IncidentGroup[];
  /** 그 가운데 이메일을 보냈지만 한 통도 전송되지 않은 대상. 기록은 있으므로 문구만 나눈다 */
  undelivered: readonly IncidentGroup[];
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = usePrivacyIncidentsApi();
  const notify = useNotify();
  const saved = useIncidentSaved();
  const reload = useIncidentReload();
  const [mitigation, setMitigation] = useState(incident.mitigation ?? '');
  const [lateReason, setLateReason] = useState(incident.lateReason ?? '');
  const [covered, setCovered] = useState(false);
  const [resultTold, setResultTold] = useState(false);
  const [errors, setErrors] = useFieldErrors<CloseErrors>({
    mitigation,
    lateReason,
    noticeCoverageConfirmed: covered,
    possibilityResultConfirmed: resultTold,
  });
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [elements] = useState(() => new Map<keyof CloseErrors, HTMLElement>());
  const refFor = (field: keyof CloseErrors) => (element: HTMLElement | null) => {
    if (element === null) elements.delete(field);
    else elements.set(field, element);
  };
  // 서버의 오류로 나타나는 칸이 있다: 그린 뒤에 옮긴다
  const focusAfterRender = useFocusAfterRender();
  const cancelRef = useRef<HTMLButtonElement>(null);
  const guard = useCloseGuard(busy, onClose);
  const formId = useId();
  const late = lateDuties(incident);
  // 화면의 셈과 서버의 셈이 어긋나도(경로를 불러오지 못했을 때 등) 서버가 요구한 칸은 보여야 답할 수 있다
  const [serverAsked, setServerAsked] = useState<ReadonlySet<keyof CloseErrors>>(new Set());
  const asksLate = late.length > 0 || serverAsked.has('lateReason');
  const failedMails = mailCountOf(incident, 'failed');
  /** 이메일 통지 기록이 아예 없는 대상. 모두 실패한 대상은 "전송에 실패한 사람"에 든다 */
  const unrecorded = uncovered.filter((group) => !undelivered.includes(group));
  const groupNames = (groups: readonly IncidentGroup[]) =>
    groups.map((group) => t(`kasl.privacyIncidents.group.${group}`)).join(', ');
  const pendingMails = mailCountOf(incident, 'pending');
  const asksCoverage =
    uncovered.length > 0 || failedMails > 0 || serverAsked.has('noticeCoverageConfirmed');
  const asksResult = resultUnconfirmed(incident) || serverAsked.has('possibilityResultConfirmed');
  const awaiting = incident.tally.awaitingResult;

  const show = (found: CloseErrors) => {
    setErrors(found);
    const first = CLOSE_ORDER.find((field) => found[field] !== undefined);
    if (first !== undefined) focusAfterRender(() => elements.get(first) ?? null);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setFailure(null);
    const found: CloseErrors = {};
    if (asksCoverage && !covered) {
      found.noticeCoverageConfirmed = t(
        failedMails === 0
          ? 'kasl.privacyIncidents.error.coverage'
          : unrecorded.length === 0
            ? 'kasl.privacyIncidents.error.coverage.failed'
            : 'kasl.privacyIncidents.error.coverage.both',
      );
    }
    if (asksResult && !resultTold) {
      found.possibilityResultConfirmed = t('kasl.privacyIncidents.error.result');
    }
    if (mitigation.trim() === '') found.mitigation = t('kasl.privacyIncidents.error.mitigation');
    if (asksLate && lateReason.trim() === '') {
      found.lateReason = t('kasl.privacyIncidents.error.lateReason');
    }
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .close(incident.id, {
        mitigation: mitigation.trim(),
        ...(lateReason.trim() === '' ? {} : { lateReason: lateReason.trim() }),
        ...(asksCoverage ? { noticeCoverageConfirmed: true } : {}),
        // 그 사이에 더 실패했으면 확인한 것이 아니다: 서버가 409로 알린다
        failedMailCount: failedMails,
        ...(asksResult ? { possibilityResultConfirmed: true } : {}),
        version: incident.version,
      })
      .then(
        async (updated) => {
          await saved(updated);
          onClose();
          notify(t('kasl.privacyIncidents.close.done'));
        },
        async (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const fromServer: CloseErrors = {};
            for (const fieldError of error.fieldErrors) {
              const field = CLOSE_ORDER.find((name) => name === fieldError.field);
              if (field !== undefined) fromServer[field] ??= fieldError.message;
            }
            if (Object.keys(fromServer).length > 0) {
              setServerAsked(new Set(CLOSE_ORDER.filter((name) => name in fromServer)));
              show(fromServer);
              return;
            }
          }
          const reloaded = isConflict(error);
          if (reloaded) await reload(incident.id);
          setFailure(describeManageError(error, t, { reloaded })?.message ?? null);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminDialog
      open
      role="alertdialog"
      title={t('kasl.privacyIncidents.close.title')}
      description={t('kasl.privacyIncidents.close.description')}
      initialFocus={cancelRef}
      pinFooter
      onClose={guard.close}
      closeGuard={guard}
      footer={
        <>
          <Button ref={cancelRef} aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="danger"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.privacyIncidents.close.action')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={submit}>
        {/* 피해구제 사항의 제출 기한은 종결해도 그대로 가고, 이 기록에는 제출했는지를 적는 칸이 없다 */}
        {incident.externalIntrusion !== 'NO' && incident.intrusionReportStatus === 'REPORTED' && (
          <Notice tone="info">{t('kasl.privacyIncidents.close.relief')}</Notice>
        )}
        {pendingMails > 0 && (
          <Notice tone="info">
            {t('kasl.privacyIncidents.close.mailPending', {
              count: formatNumber(pendingMails, locale),
            })}
          </Notice>
        )}
        {asksCoverage && (
          <>
            {unrecorded.length > 0 && (
              <Notice tone="warning">
                {t('kasl.privacyIncidents.close.coverage.notice', {
                  groups: groupNames(unrecorded),
                })}
              </Notice>
            )}
            {undelivered.length > 0 && (
              <Notice tone="warning">
                {t('kasl.privacyIncidents.undelivered.outside', {
                  groups: groupNames(undelivered),
                })}
              </Notice>
            )}
            {failedMails > 0 && (
              <Notice tone="warning">
                {t('kasl.privacyIncidents.close.coverage.failed', { count: failedMails })}
              </Notice>
            )}
            <CheckboxField
              label={t(
                failedMails === 0
                  ? 'kasl.privacyIncidents.close.coverage.confirm'
                  : unrecorded.length === 0
                    ? 'kasl.privacyIncidents.close.coverage.confirm.failed'
                    : 'kasl.privacyIncidents.close.coverage.confirm.both',
              )}
              required
              value={covered}
              error={errors.noticeCoverageConfirmed}
              inputRef={refFor('noticeCoverageConfirmed')}
              onChange={setCovered}
            />
          </>
        )}
        {asksResult && (
          <>
            <Notice tone="warning">
              {awaiting > 0
                ? t('kasl.privacyIncidents.close.result.awaiting', {
                    count: formatNumber(awaiting, locale),
                  })
                : t('kasl.privacyIncidents.close.result.outsideMail')}
            </Notice>
            <CheckboxField
              label={t(
                incident.kind === 'BREACH'
                  ? 'kasl.privacyIncidents.close.result.confirm'
                  : 'kasl.privacyIncidents.close.result.confirm.possibility',
              )}
              required
              value={resultTold}
              error={errors.possibilityResultConfirmed}
              inputRef={refFor('possibilityResultConfirmed')}
              onChange={setResultTold}
            />
          </>
        )}
        <TextAreaField
          label={t('kasl.privacyIncidents.field.mitigation')}
          help={t('kasl.privacyIncidents.field.mitigation.help')}
          moreHelp={t('kasl.privacyIncidents.field.mitigation.help.more')}
          basis={lawBasis(
            'pipa',
            t('kasl.privacyIncidents.field.mitigation.help.basis.article'),
            t('kasl.privacyIncidents.field.mitigation.help.basis.summary'),
          )}
          required
          rows={4}
          maxLength={1000}
          autoComplete="off"
          value={mitigation}
          error={errors.mitigation}
          inputRef={refFor('mitigation')}
          onChange={setMitigation}
        />
        {(asksLate || lateReason !== '') && (
          <TextAreaField
            label={t('kasl.privacyIncidents.field.lateReason')}
            help={(late.length === 0 ? (['breach', 'report'] as const) : late)
              .map((duty) => t(`kasl.privacyIncidents.field.lateReason.help.${duty}`))
              .join(' ')}
            moreHelp={t('kasl.privacyIncidents.field.lateReason.help.more')}
            basis={
              late.length === 1 && late[0] === 'intrusion'
                ? lawBasis(
                    'networkAct',
                    t('kasl.privacyIncidents.clock.intrusion.basis.basis.article'),
                    t('kasl.privacyIncidents.clock.intrusion.basis.basis.summary'),
                  )
                : lawBasis(
                    'pipaDecree',
                    t('kasl.privacyIncidents.field.lateReason.help.basis.article'),
                    t('kasl.privacyIncidents.field.lateReason.help.basis.summary'),
                  )
            }
            required={asksLate}
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={lateReason}
            error={errors.lateReason}
            inputRef={refFor('lateReason')}
            onChange={setLateReason}
          />
        )}
        {failure !== null && (
          <div role="alert">
            <Notice tone="danger">{failure}</Notice>
          </div>
        )}
      </AdminForm>
    </AdminDialog>
  );
}

/**
 * 종결한 사고를 다시 여는 확인. 먼저 통지한 뒤 추가로 확인되는 내용은 확인되는 즉시 통지해야 한다(시행령 제39조 ②)
 */
export function ReopenIncidentDialog({
  incident,
  onClose,
}: {
  incident: PrivacyIncident;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = usePrivacyIncidentsApi();
  const saved = useIncidentSaved();
  const reload = useIncidentReload();
  const { busy, run } = useManageAction({ onConflict: () => reload(incident.id) });
  return (
    <ConfirmDialog
      open
      title={t('kasl.privacyIncidents.reopen.title')}
      description={t('kasl.privacyIncidents.reopen.description')}
      confirmLabel={t('kasl.privacyIncidents.reopen.action')}
      busy={busy}
      onCancel={onClose}
      onConfirm={() => {
        run(async () => {
          await saved(await api.reopen(incident.id, incident.version));
          onClose();
          return t('kasl.privacyIncidents.reopen.done');
        });
      }}
    />
  );
}
