import { useKaslAdminT } from '../messages/index.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { type SyntheticEvent, useLayoutEffect, useRef, useState } from 'react';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { isApiError } from '../../api/errors.ts';
import type {
  RetentionConsentItem,
  RetentionConsentNotice,
  RetentionDisclosure,
  RetentionHoldBasis,
  RetentionHoldRequest,
  RetentionHoldTypeView,
  RetentionProfileView,
  RetentionReasonType,
  RetentionSnapshotPreview,
} from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import {
  AdminForm,
  CheckboxField,
  FieldRow,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { kstLocalInstant } from '../content/kst.ts';
import { DateTimeField } from '../DateTimeField.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { Button } from '../Button.tsx';
import { useRetentionApi } from './retention-api.ts';
import { TargetPicker } from '../TargetPicker.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { formatBytes } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';

/** 보류의 근거. 앞의 둘(영장·법원 명령, 법령상 보존 의무)은 등록하는 순간 대상의 사본을 따로 보관한다 */
const BASES: readonly RetentionHoldBasis[] = ['COURT_ORDER', 'STATUTORY', 'OTHER'];
const REASON_TYPES: readonly RetentionReasonType[] = [
  'INVESTIGATION',
  'LITIGATION',
  'MEDIATION_COMPLAINT',
  'RIGHTS_INFRINGEMENT',
];
/** 회원 모듈이 받는 동의 묶음. 광고성 정보 수신 동의는 그것을 받는 모듈이 맡는다 */
const CONSENT_ITEMS: readonly RetentionConsentItem[] = ['SENSITIVE', 'OPTIONAL'];
const DISCLOSURES: readonly RetentionDisclosure[] = [
  'HIDE_WHILE_HELD',
  'HIDE_AFTER_RELEASE',
  'NOTIFY',
];
const CONSENT_NOTICES: readonly RetentionConsentNotice[] = ['NONE', 'GENERIC'];
const ACCESS_LOG_TYPE = 'access-log';
const COMMENT_TYPE = 'comment';
const MEMBER_TYPE = 'member';

/** 오류를 보일 칸. 서버의 입력 검증 오류도 같은 이름으로 온다. 초점은 이 순서로 첫 칸에 간다 */
const FIELDS = [
  'targetId',
  'logFrom',
  'logTo',
  'logIp',
  'periodFrom',
  'periodTo',
  'basis',
  'reasonType',
  'legalBasis',
  'reference',
  'issuedOn',
  'secrecy',
  'scope',
  'accessHandling',
  'noticePlan',
  'releaseContactRequested',
  'consentItems',
  'disclosure',
  'consentNotice',
  'choiceReason',
  'noticeAnswer',
  'noticeRecord',
  'reason',
  'expiresOn',
] as const;
type Field = (typeof FIELDS)[number];
type Errors = Partial<Record<Field, string>>;

type Values = {
  targetId: string;
  logFrom: string;
  logTo: string;
  /** 접속 로그를 모두(`all`) 보존할지, IP 하나만(`one`) 보존할지 */
  logIpMode: 'all' | 'one';
  logIp: string;
  /** 회원이 지금까지 쓴 것 전부(`all`)를 덮을지, 정한 기간(`range`)만 덮을지. 기간은 오늘까지다 */
  periodMode: 'all' | 'range';
  periodFrom: string;
  periodTo: string;
  basis: string;
  reasonType: string;
  legalBasis: string;
  reference: string;
  issuedOn: string;
  secrecy: string;
  scope: string;
  accessHandling: string;
  noticePlan: string;
  releaseContactRequested: boolean;
  consentItems: readonly RetentionConsentItem[];
  disclosure: string;
  consentNotice: string;
  choiceReason: string;
  noticeAnswer: string;
  noticePermitted: boolean;
  noticeRecord: string;
  reason: string;
  expiresOn: string;
};

const EMPTY: Values = {
  targetId: '',
  logFrom: '',
  logTo: '',
  logIpMode: 'all',
  logIp: '',
  periodMode: 'all',
  periodFrom: '',
  periodTo: '',
  basis: '',
  reasonType: '',
  legalBasis: '',
  reference: '',
  issuedOn: '',
  secrecy: '',
  scope: '',
  accessHandling: '',
  noticePlan: '',
  releaseContactRequested: false,
  consentItems: [],
  disclosure: '',
  consentNotice: '',
  choiceReason: '',
  noticeAnswer: '',
  noticePermitted: false,
  noticeRecord: '',
  reason: '',
  expiresOn: '',
};

const text = (value: string): string | undefined => {
  const trimmed = value.trim();
  return trimmed === '' ? undefined : trimmed;
};

/** 비어 있지 않을 때만 칸을 넣는다(빈 칸은 보내지 않는다) */
function optional<K extends string>(key: K, value: string): Partial<Record<K, string>> {
  const trimmed = value.trim();
  return trimmed === '' ? {} : ({ [key]: trimmed } as Record<K, string>);
}

/**
 * 새 보류 등록의 폼. 보류 목록과 따로 `/retention-holds/new` 화면에 놓인다.
 *
 * 근거마다 받는 것이 다르다.
 * - 기타: 진행 중인 사유의 유형(장래 대비 금지)과 근거 법령(있으면). 만료일은 90일 뒤로 채워 둔다.
 * - 영장·법원 명령: 번호나 발부일, 비밀유지 요청 여부. 비밀유지 요청이 없으면 본인 통지의 기록.
 * - 법령상 보존 의무: 근거 조항이나 요청서 번호, 법이 정하지 않은 자리의 선택(본인에게 드러낼지, 동의 철회 때 알릴지)과 그 까닭.
 *   선택에는 기본값이 없다. 영리 목적이 아닌 사이트에는 보전요청의 대상이 아닐 수 있다고 알린다.
 * - 영장·법원 명령과 법령상 보존 의무는 수사기관과 맞춘 것(보전 범위, 열람·탈퇴 요구의 처리, 통지 예정 시기, 끝나면 알려 달라는 요청)을 꼭 받는다.
 * - 영장·법원 명령과 법령상 보존 의무는 등록하는 순간 대상의 사본을 따로 보관한다. 처음 누르면 보관할 내용(종류별 수, 파일 수·크기)을
 *   보여 주고, 확인한 뒤 다시 눌러 등록한다. 입력을 바꾸면 다시 확인한다.
 * - 회원 보류의 기간은 오늘까지다(그 뒤의 자료는 새 보류).
 */
export function RetentionRegisterForm({
  types,
  profile,
  today,
  onAdded,
  initialTarget,
}: {
  types: readonly RetentionHoldTypeView[];
  profile: RetentionProfileView | undefined;
  today: string;
  /** 등록한 뒤. 등록한 대상의 이름을 받는다(보류 목록으로 돌아가며 알린다) */
  onAdded: (target: string) => Promise<unknown>;
  /** 대상 상세에서 온 종류와 번호. 그 종류가 목록에 있으면 고른 채로 연다 */
  initialTarget?: { type: string; id: number } | undefined;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useRetentionApi();
  const presetTarget =
    initialTarget !== undefined && types.some((each) => each.type === initialTarget.type)
      ? initialTarget
      : undefined;
  const [type, setType] = useState(presetTarget?.type ?? types[0]?.type ?? '');
  const [values, setValuesRaw] = useState<Values>(
    presetTarget === undefined ? EMPTY : { ...EMPTY, targetId: String(presetTarget.id) },
  );
  // 보관할 내용의 미리 보기. 입력을 바꾸면 지우고 다시 확인하게 한다
  const [preview, setPreview] = useState<RetentionSnapshotPreview | null>(null);
  const previewHeading = useRef<HTMLHeadingElement>(null);
  const locale = useLocale();
  const setValues = (next: Values | ((current: Values) => Values)) => {
    setValuesRaw(next);
    setPreview(null);
  };
  const [errors, setErrors] = useFieldErrors<Errors>({
    ...values,
    targetId: `${type} ${values.targetId}`,
    // 다른 칸에 따라 달라지는 오류는 그 칸의 값과 함께 비교한다
    logTo: `${values.logFrom} ${values.logTo}`,
    logIp: `${values.logIpMode} ${values.logIp}`,
    periodFrom: `${values.periodMode} ${values.periodFrom}`,
    periodTo: `${values.periodMode} ${values.periodFrom} ${values.periodTo}`,
    legalBasis: `${values.basis} ${values.legalBasis} ${values.reference}`,
    reference: `${values.basis} ${values.reference} ${values.issuedOn}`,
  });
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  // 칸의 요소는 렌더링에 쓰지 않으므로 처음 한 번 만든 Map에 모은다
  const [refs] = useState(() => new Map<Field, HTMLElement | null>());
  const chosen = types.find((each) => each.type === type);
  const accessLog = type === ACCESS_LOG_TYPE;
  const memberScope = chosen?.memberScope === true;
  const basis = BASES.find((each) => each === values.basis);
  const investigation = basis === 'COURT_ORDER' || basis === 'STATUTORY';
  const consentKept = basis !== undefined && investigation && type === MEMBER_TYPE;
  const secrecy =
    basis === 'STATUTORY'
      ? values.disclosure === ''
        ? undefined
        : values.disclosure !== 'NOTIFY'
      : values.secrecy === ''
        ? undefined
        : values.secrecy === 'yes';
  const noticeFields = investigation && secrecy === false;
  // 사본을 뜨는 보류: 등록 전에 보관할 내용을 보여 주고 확인받는다
  const snapshots = investigation && !accessLog;

  useLayoutEffect(() => {
    if (preview !== null && previewHeading.current !== null) focusByCode(previewHeading.current);
  }, [preview]);

  const set =
    <K extends keyof Values>(key: K) =>
    (value: Values[K]) => {
      setValues((current) => ({ ...current, [key]: value }));
    };
  const bind = (field: Field) => (element: HTMLElement | null) => {
    refs.set(field, element);
  };

  const chooseBasis = (next: string) => {
    setValues((current) => ({
      ...current,
      basis: next,
      // "기타"는 90일 뒤를 채워 둔다. 이미 고른 만료일은 건드리지 않는다
      expiresOn:
        next === 'OTHER' && current.expiresOn === '' && profile !== undefined
          ? profile.otherDefaultExpiresOn
          : current.expiresOn,
    }));
  };

  const show = (found: Errors) => {
    setErrors(found);
    const first = FIELDS.find((field) => found[field] !== undefined);
    const target = first === undefined ? null : (refs.get(first) ?? null);
    if (target !== null) focusByCode(target);
  };

  /** 화면에서 먼저 보는 것. 나머지(글자 수, 범위)는 서버가 본다 */
  const check = (): Errors => {
    const found: Errors = {};
    const required = t('kasl.retention.field.text.required');
    if (accessLog) {
      const from = kstLocalInstant(values.logFrom);
      const to = kstLocalInstant(values.logTo);
      if (from === null) found.logFrom = t('kasl.retention.field.log.required');
      if (to === null || (from !== null && from >= to)) {
        found.logTo = t('kasl.retention.field.log.required');
      }
      if (values.logIpMode === 'one' && text(values.logIp) === undefined) {
        found.logIp = t('kasl.retention.field.logIp.required');
      }
    } else {
      const id = Number(values.targetId.trim());
      if (!/^[0-9]+$/.test(values.targetId.trim()) || !Number.isSafeInteger(id) || id < 1) {
        found.targetId = t('kasl.retention.search.choose');
      }
    }
    if (memberScope && values.periodMode === 'range') {
      if (values.periodFrom === '') found.periodFrom = t('kasl.retention.field.period.required');
      else if (values.periodTo === '') found.periodTo = t('kasl.retention.field.period.required');
      else if (values.periodFrom > values.periodTo) {
        found.periodTo = t('kasl.retention.field.period.order');
      } else if (values.periodTo > today) {
        found.periodTo = t('kasl.retention.field.period.future');
      }
    }
    if (basis === undefined) {
      found.basis = t('kasl.retention.field.basis.required');
    }
    if (basis === 'OTHER') {
      if (values.reasonType === '')
        found.reasonType = t('kasl.retention.field.reasonType.required');
    }
    if (basis === 'COURT_ORDER') {
      if (text(values.reference) === undefined && values.issuedOn === '') {
        found.reference = t('kasl.retention.field.courtOrder.required');
      }
      if (values.secrecy === '') found.secrecy = t('kasl.retention.field.secrecy.required');
    }
    if (basis === 'STATUTORY') {
      if (text(values.legalBasis) === undefined && text(values.reference) === undefined) {
        found.legalBasis = t('kasl.retention.field.legalBasis.statutory');
      }
      if (values.disclosure === '')
        found.disclosure = t('kasl.retention.field.disclosure.required');
      if (consentKept && values.consentItems.length > 0 && values.consentNotice === '') {
        found.consentNotice = t('kasl.retention.field.consentNotice.required');
      }
      if (text(values.choiceReason) === undefined) found.choiceReason = required;
    }
    if (investigation) {
      if (text(values.scope) === undefined) found.scope = required;
      if (text(values.accessHandling) === undefined) found.accessHandling = required;
      if (text(values.noticePlan) === undefined) found.noticePlan = required;
      if (!values.releaseContactRequested) {
        found.releaseContactRequested = t('kasl.retention.field.releaseContact.required');
      }
    }
    if (text(values.reason) === undefined) found.reason = t('kasl.reason.required');
    if (values.expiresOn === '' || values.expiresOn < today) {
      found.expiresOn = t('kasl.retention.field.expiresOn.required');
    }
    return found;
  };

  const body = (chosenBasis: RetentionHoldBasis): RetentionHoldRequest => {
    const consentItems = consentKept ? values.consentItems : [];
    const reasonType = REASON_TYPES.find((each) => each === values.reasonType);
    const disclosure = DISCLOSURES.find((each) => each === values.disclosure);
    const consentNotice = CONSENT_NOTICES.find((each) => each === values.consentNotice);
    return {
      targetType: type,
      ...(accessLog
        ? {
            logFrom: kstLocalInstant(values.logFrom),
            logTo: kstLocalInstant(values.logTo),
            ...(values.logIpMode === 'one' ? optional('logIp', values.logIp) : {}),
          }
        : { targetId: Number(values.targetId.trim()) }),
      ...(memberScope && values.periodMode === 'range'
        ? { periodFrom: values.periodFrom, periodTo: values.periodTo }
        : {}),
      basis: chosenBasis,
      reason: values.reason.trim(),
      ...optional('reference', values.reference),
      ...(chosenBasis === 'OTHER' && reasonType !== undefined ? { reasonType } : {}),
      ...(chosenBasis === 'COURT_ORDER' ? {} : optional('legalBasis', values.legalBasis)),
      ...(chosenBasis === 'COURT_ORDER'
        ? {
            secrecy: values.secrecy === 'yes',
            ...(values.issuedOn === '' ? {} : { issuedOn: values.issuedOn }),
          }
        : {}),
      ...(chosenBasis === 'OTHER'
        ? {}
        : {
            scope: values.scope.trim(),
            accessHandling: values.accessHandling.trim(),
            noticePlan: values.noticePlan.trim(),
            releaseContactRequested: values.releaseContactRequested,
            ...(consentItems.length > 0 ? { consentItems: [...consentItems] } : {}),
          }),
      ...(chosenBasis === 'STATUTORY'
        ? {
            ...(disclosure === undefined ? {} : { disclosure }),
            ...(consentItems.length > 0 && consentNotice !== undefined ? { consentNotice } : {}),
            choiceReason: values.choiceReason.trim(),
          }
        : {}),
      ...(noticeFields
        ? {
            noticePermitted: values.noticePermitted,
            ...optional('noticeAnswer', values.noticeAnswer),
            ...optional('noticeRecord', values.noticeRecord),
          }
        : {}),
      expiresOn: values.expiresOn,
    };
  };

  const guard = useFormGuard();
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy || chosen === undefined) return;
    const found = check();
    if (basis === undefined || Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start(t('kasl.content.working'));
    if (snapshots && preview === null) {
      // 처음 누르면 보관할 내용을 세어 보여 준다. 확인한 뒤 다시 눌러 등록한다
      api
        .previewSnapshots(body(basis))
        .then(
          (found) => {
            status.reset();
            setPreview(found);
          },
          (error: unknown) => {
            const fields = fieldErrorsFromApi<Errors>(error);
            if (fields !== undefined && FIELDS.some((field) => fields[field] !== undefined)) {
              show(fields);
              status.failAtField({ as: 'action' });
              return;
            }
            status.fail(error, { as: 'action' });
          },
        )
        .finally(() => {
          setBusy(false);
        });
      return;
    }
    const name = accessLog
      ? chosen.label
      : t('kasl.retention.target', { typeName: chosen.label, id: Number(values.targetId.trim()) });
    api
      .register(body(basis))
      .then(
        async () => {
          // 보류 목록으로 돌아가며 알린다
          status.reset();
          guard.saved();
          await onAdded(name);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<Errors>(error);
          if (fields !== undefined && FIELDS.some((field) => fields[field] !== undefined)) {
            show(fields);
            status.failAtField({ as: 'action' });
            return;
          }
          status.fail(error, { as: 'action' });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const textArea = (
    field: 'scope' | 'accessHandling' | 'noticePlan' | 'choiceReason',
    label: string,
    help: string,
    max: number,
  ) => (
    <TextAreaField
      label={label}
      help={help}
      required
      rows={2}
      maxLength={max}
      value={values[field]}
      error={errors[field]}
      inputRef={bind(field)}
      onChange={set(field)}
    />
  );

  return (
    <AdminForm guardLeave={guard} onSubmit={submit}>
      <SelectField
        label={t('kasl.retention.field.type')}
        help={t('kasl.retention.field.type.help')}
        moreHelp={t('kasl.retention.field.type.help.more')}
        value={type}
        onChange={(next) => {
          setType(next);
          // 고른 대상은 그 종류의 것이다. 종류를 바꾸면 다시 찾는다
          setValues((current) => ({ ...current, targetId: '' }));
        }}
        options={types.map((each) => ({ value: each.type, label: each.label }))}
      />
      {/* 접속 로그 보전을 지키는 서버 작업이 없는 구성(자체 프록시 등)이면 종류가 없다: 어디에 요청할지 알린다 */}
      {!types.some((each) => each.type === ACCESS_LOG_TYPE) && (
        <p className="text-text-muted">{t('kasl.retention.type.access-log.unavailable')}</p>
      )}
      {type === COMMENT_TYPE && (
        <p className="text-text-muted">{t('kasl.retention.type.comment.note')}</p>
      )}
      {accessLog ? (
        <>
          <p className="text-text-muted">{t('kasl.retention.type.access-log.note')}</p>
          <DateTimeField
            label={t('kasl.retention.field.logFrom')}
            help={t('kasl.retention.field.log.help')}
            required
            value={values.logFrom}
            error={errors.logFrom}
            inputRef={bind('logFrom')}
            onChange={set('logFrom')}
          />
          <DateTimeField
            label={t('kasl.retention.field.logTo')}
            required
            value={values.logTo}
            error={errors.logTo}
            inputRef={bind('logTo')}
            onChange={set('logTo')}
          />
          <RadioGroupField
            label={t('kasl.retention.field.logIpMode')}
            help={t('kasl.retention.field.logIpMode.help')}
            name="kasl-retention-log-ip"
            value={values.logIpMode}
            onChange={(next) => {
              set('logIpMode')(next === 'one' ? 'one' : 'all');
            }}
            options={[
              { value: 'all', label: t('kasl.retention.field.logIpMode.all') },
              { value: 'one', label: t('kasl.retention.field.logIpMode.one') },
            ]}
          />
          {values.logIpMode === 'one' && (
            <TextField
              label={t('kasl.retention.field.logIp')}
              help={t('kasl.retention.field.logIp.help')}
              required
              autoComplete="off"
              maxLength={45}
              characterCount={false}
              value={values.logIp}
              error={errors.logIp}
              inputRef={bind('logIp')}
              onChange={set('logIp')}
            />
          )}
        </>
      ) : (
        <TargetPicker
          key={type}
          type={type}
          typeName={chosen?.label ?? type}
          label={t('kasl.retention.search.query')}
          required
          value={values.targetId === '' ? [] : [values.targetId]}
          error={errors.targetId}
          inputRef={bind('targetId')}
          onChange={(ids) => {
            set('targetId')(ids[0] ?? '');
          }}
          search={(...request) => api.searchTargets(type, ...request)}
          // 대상 상세에서 온 번호의 이름을 보인다
          describe={(id) =>
            api.target(type, id).catch((failure: unknown) => {
              if (isApiError(failure, 'not-found')) return null;
              throw failure;
            })
          }
        />
      )}
      {memberScope && (
        <>
          <RadioGroupField
            label={t('kasl.retention.field.periodMode')}
            help={t('kasl.retention.field.period.help')}
            name="kasl-retention-period"
            value={values.periodMode}
            onChange={(next) => {
              setValues((current) => ({
                ...current,
                periodMode: next === 'range' ? 'range' : 'all',
                // 기간을 정하면 끝 날짜에 오늘을 채워 둔다
                periodTo: next === 'range' && current.periodTo === '' ? today : current.periodTo,
              }));
            }}
            options={[
              { value: 'all', label: t('kasl.retention.field.periodMode.all') },
              { value: 'range', label: t('kasl.retention.field.periodMode.range') },
            ]}
          />
          {values.periodMode === 'range' && (
            <FieldRow>
              <TextField
                label={t('kasl.retention.field.periodFrom')}
                width="sm"
                required
                type="date"
                autoComplete="off"
                max={today}
                value={values.periodFrom}
                error={errors.periodFrom}
                inputRef={bind('periodFrom')}
                onChange={set('periodFrom')}
              />
              <TextField
                label={t('kasl.retention.field.periodTo')}
                width="sm"
                required
                type="date"
                autoComplete="off"
                max={today}
                value={values.periodTo}
                error={errors.periodTo}
                inputRef={bind('periodTo')}
                onChange={set('periodTo')}
              />
            </FieldRow>
          )}
        </>
      )}
      <RadioGroupField
        label={t('kasl.retention.field.basis')}
        help={t('kasl.retention.field.basis.help')}
        moreHelp={t('kasl.retention.field.basis.help.more')}
        basis={lawBasis(
          'pipa',
          t('kasl.retention.field.basis.help.basis.article'),
          t('kasl.retention.field.basis.help.basis.summary'),
        )}
        required
        name="kasl-retention-basis"
        value={values.basis}
        error={errors.basis}
        inputRef={bind('basis')}
        onChange={chooseBasis}
        options={BASES.map((each) => ({
          value: each,
          label: t(`kasl.retention.basis.${each}`),
          help: t(`kasl.retention.basis.${each}.help`),
        }))}
      />

      {basis === 'OTHER' && (
        <>
          <RadioGroupField
            label={t('kasl.retention.field.reasonType')}
            help={t('kasl.retention.field.reasonType.help')}
            moreHelp={t('kasl.retention.field.reasonType.help.more')}
            basis={lawBasis(
              'pipa',
              t('kasl.retention.field.reasonType.help.basis.article'),
              t('kasl.retention.field.reasonType.help.basis.summary'),
            )}
            required
            name="kasl-retention-reason-type"
            value={values.reasonType}
            error={errors.reasonType}
            inputRef={bind('reasonType')}
            onChange={set('reasonType')}
            options={REASON_TYPES.map((each) => ({
              value: each,
              label: t(`kasl.retention.reasonType.${each}`),
            }))}
          />
          <TextField
            label={t('kasl.retention.field.legalBasis')}
            help={t('kasl.retention.field.legalBasis.help')}
            autoComplete="off"
            maxLength={200}
            value={values.legalBasis}
            error={errors.legalBasis}
            inputRef={bind('legalBasis')}
            onChange={set('legalBasis')}
          />
          <p className="text-text-muted">{t('kasl.retention.other.period')}</p>
        </>
      )}

      {basis === 'COURT_ORDER' && (
        <>
          <HelpParagraph
            className="text-text-muted"
            subject={t('kasl.retention.basis.COURT_ORDER')}
            basis={lawBasis(
              'criminalProcedureAct',
              t('kasl.retention.courtOrder.help.basis.article'),
              t('kasl.retention.courtOrder.help.basis.summary'),
            )}
          >
            {t('kasl.retention.courtOrder.help')}
          </HelpParagraph>
          <FieldRow>
            <TextField
              label={t('kasl.retention.field.reference.courtOrder')}
              help={t('kasl.retention.field.reference.help')}
              autoComplete="off"
              maxLength={200}
              value={values.reference}
              error={errors.reference}
              inputRef={bind('reference')}
              onChange={set('reference')}
            />
            <TextField
              label={t('kasl.retention.field.issuedOn')}
              width="sm"
              help={t('kasl.retention.field.issuedOn.help')}
              type="date"
              autoComplete="off"
              max={today}
              value={values.issuedOn}
              error={errors.issuedOn}
              inputRef={bind('issuedOn')}
              onChange={set('issuedOn')}
            />
          </FieldRow>
          <RadioGroupField
            label={t('kasl.retention.field.secrecy')}
            help={t('kasl.retention.field.secrecy.help')}
            required
            name="kasl-retention-secrecy"
            value={values.secrecy}
            error={errors.secrecy}
            inputRef={bind('secrecy')}
            onChange={set('secrecy')}
            options={[
              { value: 'yes', label: t('kasl.retention.secrecy.yes') },
              { value: 'no', label: t('kasl.retention.secrecy.no') },
            ]}
          />
        </>
      )}

      {basis === 'STATUTORY' && (
        <>
          {profile?.preservationRequestWarning === true && (
            <div className="border-warning bg-warning-surface text-text rounded-card border p-3">
              <HelpParagraph
                subject={t('kasl.retention.basis.STATUTORY')}
                basis={lawBasis(
                  'criminalProcedureAct',
                  t('kasl.retention.statutory.nonCommercial.basis.article'),
                  t('kasl.retention.statutory.nonCommercial.basis.summary'),
                )}
              >
                {t('kasl.retention.statutory.nonCommercial')}
              </HelpParagraph>
            </div>
          )}
          <HelpParagraph
            className="text-text-muted"
            subject={t('kasl.retention.basis.STATUTORY')}
            basis={lawBasis(
              'criminalProcedureAct',
              t('kasl.retention.statutory.help.basis.article'),
              t('kasl.retention.statutory.help.basis.summary'),
            )}
          >
            {t('kasl.retention.statutory.help')}
          </HelpParagraph>
          <TextField
            label={t('kasl.retention.field.legalBasis')}
            help={t('kasl.retention.field.legalBasis.statutory')}
            autoComplete="off"
            maxLength={200}
            value={values.legalBasis}
            error={errors.legalBasis}
            inputRef={bind('legalBasis')}
            onChange={set('legalBasis')}
          />
          <TextField
            label={t('kasl.retention.field.reference')}
            help={t('kasl.retention.field.reference.help')}
            autoComplete="off"
            maxLength={200}
            value={values.reference}
            error={errors.reference}
            inputRef={bind('reference')}
            onChange={set('reference')}
          />
        </>
      )}

      {investigation && (
        <fieldset className="border-line flex flex-col gap-4 rounded border p-4">
          <legend className="px-1 font-bold">{t('kasl.retention.investigation.title')}</legend>
          <p className="text-text-muted">{t('kasl.retention.investigation.help')}</p>
          {textArea(
            'scope',
            t('kasl.retention.field.scope'),
            t('kasl.retention.field.scope.help'),
            500,
          )}
          {textArea(
            'accessHandling',
            t('kasl.retention.field.accessHandling'),
            t('kasl.retention.field.accessHandling.help'),
            500,
          )}
          {textArea(
            'noticePlan',
            t('kasl.retention.field.noticePlan'),
            t('kasl.retention.field.noticePlan.help'),
            200,
          )}
          <CheckboxField
            label={t('kasl.retention.field.releaseContact')}
            help={t('kasl.retention.field.releaseContact.help')}
            required
            value={values.releaseContactRequested}
            error={errors.releaseContactRequested}
            inputRef={bind('releaseContactRequested')}
            onChange={set('releaseContactRequested')}
          />
          {consentKept && (
            <fieldset className="flex flex-col gap-2">
              <legend className="font-bold">{t('kasl.retention.field.consentItems')}</legend>
              <p className="text-text-muted text-sm">
                {t('kasl.retention.field.consentItems.help')}
              </p>
              {CONSENT_ITEMS.map((item, index) => (
                <CheckboxField
                  key={item}
                  label={t(`kasl.retention.consentItem.${item}`)}
                  value={values.consentItems.includes(item)}
                  {...(index === 0
                    ? { error: errors.consentItems, inputRef: bind('consentItems') }
                    : {})}
                  onChange={(checked) => {
                    setValues((current) => ({
                      ...current,
                      consentItems: checked
                        ? [...current.consentItems, item]
                        : current.consentItems.filter((each) => each !== item),
                    }));
                  }}
                />
              ))}
            </fieldset>
          )}
        </fieldset>
      )}

      {basis === 'STATUTORY' && (
        <fieldset className="border-line flex flex-col gap-4 rounded border p-4">
          <legend className="px-1 font-bold">{t('kasl.retention.choice.title')}</legend>
          <p className="text-text-muted">{t('kasl.retention.choice.intro')}</p>
          <RadioGroupField
            label={t('kasl.retention.field.disclosure')}
            help={t('kasl.retention.disclosure.law')}
            moreHelp={t('kasl.retention.disclosure.law.more')}
            required
            name="kasl-retention-disclosure"
            value={values.disclosure}
            error={errors.disclosure}
            inputRef={bind('disclosure')}
            onChange={set('disclosure')}
            options={DISCLOSURES.map((each) => ({
              value: each,
              label: t(`kasl.retention.disclosure.${each}`),
              help: t(`kasl.retention.disclosure.${each}.help`),
            }))}
          />
          {consentKept && values.consentItems.length > 0 && (
            <RadioGroupField
              label={t('kasl.retention.field.consentNotice')}
              help={t('kasl.retention.consentNotice.law')}
              moreHelp={t('kasl.retention.consentNotice.law.more')}
              required
              name="kasl-retention-consent-notice"
              value={values.consentNotice}
              error={errors.consentNotice}
              inputRef={bind('consentNotice')}
              onChange={set('consentNotice')}
              options={CONSENT_NOTICES.map((each) => ({
                value: each,
                label: t(`kasl.retention.consentNotice.${each}`),
                help: t(`kasl.retention.consentNotice.${each}.help`),
              }))}
            />
          )}
          {textArea(
            'choiceReason',
            t('kasl.retention.field.choiceReason'),
            t('kasl.retention.field.choiceReason.help'),
            500,
          )}
        </fieldset>
      )}

      {noticeFields && (
        <fieldset className="border-line flex flex-col gap-4 rounded border p-4">
          <legend className="px-1 font-bold">{t('kasl.retention.notice.title')}</legend>
          <p className="text-text-muted">{t('kasl.retention.notice.help')}</p>
          <TextAreaField
            label={t('kasl.retention.field.noticeAnswer')}
            help={t('kasl.retention.field.noticeAnswer.help')}
            rows={2}
            maxLength={500}
            value={values.noticeAnswer}
            error={errors.noticeAnswer}
            inputRef={bind('noticeAnswer')}
            onChange={set('noticeAnswer')}
          />
          <CheckboxField
            label={t('kasl.retention.field.noticePermitted')}
            value={values.noticePermitted}
            onChange={set('noticePermitted')}
          />
          <TextAreaField
            label={t('kasl.retention.field.noticeRecord')}
            help={t('kasl.retention.field.noticeRecord.help')}
            rows={2}
            maxLength={500}
            value={values.noticeRecord}
            error={errors.noticeRecord}
            inputRef={bind('noticeRecord')}
            onChange={set('noticeRecord')}
          />
        </fieldset>
      )}

      {basis !== 'COURT_ORDER' && basis !== 'STATUTORY' && (
        <TextField
          label={t('kasl.retention.field.reference')}
          help={t('kasl.retention.field.reference.help')}
          autoComplete="off"
          maxLength={200}
          value={values.reference}
          error={errors.reference}
          inputRef={bind('reference')}
          onChange={set('reference')}
        />
      )}
      <TextAreaField
        label={t('kasl.reason.label')}
        help={t('kasl.retention.field.reason.help')}
        required
        rows={3}
        maxLength={500}
        value={values.reason}
        error={errors.reason}
        inputRef={bind('reason')}
        onChange={set('reason')}
      />
      <TextField
        label={t('kasl.retention.field.expiresOn')}
        help={t('kasl.retention.field.expiresOn.help')}
        required
        type="date"
        autoComplete="off"
        min={today}
        {...(profile === undefined ? {} : { max: profile.maxExpiresOn })}
        value={values.expiresOn}
        error={errors.expiresOn}
        inputRef={bind('expiresOn')}
        onChange={set('expiresOn')}
      />
      {preview !== null && (
        <section
          aria-labelledby="kasl-retention-preview"
          className="border-line flex flex-col gap-3 rounded border p-4"
          data-kasl-retention-preview=""
        >
          <h2
            id="kasl-retention-preview"
            ref={previewHeading}
            tabIndex={-1}
            className="text-lg font-bold"
          >
            {t('kasl.retention.preview.title')}
          </h2>
          <p>{t('kasl.retention.preview.lead')}</p>
          <ul className="list-disc pl-6">
            {preview.counts.map((each) => (
              <li key={each.type}>
                {t('kasl.retention.preview.count', { typeName: each.label, count: each.count })}
              </li>
            ))}
            <li>
              {preview.files === 0
                ? t('kasl.retention.preview.noFiles')
                : t('kasl.retention.preview.files', {
                    count: preview.files,
                    size: formatBytes(preview.bytes, locale),
                  })}
            </li>
          </ul>
          <HelpParagraph
            subject={t('kasl.retention.preview.title')}
            moreHelp={t('kasl.retention.preview.why.more')}
          >
            {t('kasl.retention.preview.why')}
          </HelpParagraph>
        </section>
      )}
      <div>
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {t(
            snapshots && preview === null
              ? 'kasl.retention.add.check'
              : 'kasl.retention.add.action',
          )}
        </Button>
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}
