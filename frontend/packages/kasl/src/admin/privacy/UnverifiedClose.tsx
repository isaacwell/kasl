import { type ReactNode, type RefObject, type SyntheticEvent, useRef, useState } from 'react';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { useFocusAfterRender, useRemovedItemFocus } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph, labelClass } from '../../ui/form.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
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
import { Button } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import {
  daysBetween,
  type PrivacyRequestDetail,
  type PrivacyRequestKind,
  type PrivacyRequestProfile,
  usePrivacyRequestsApi,
  VERIFICATION_CHANNELS,
  type VerificationChannel,
  UNVERIFIED_REASONS,
  type UnverifiedReason,
} from './requests-api.ts';

/*
 * 본인(대리인) 확인이 되지 않아 닫기 (시행령 제46조 ①·제45조 ②, 표준 개인정보 보호지침 제34조).
 *
 * 거절이 아닌 따로 된 결과다: 거절 근거 목록을 보이지 않고 근거는 정해져 있다. 확인을 요청한 기록(날짜·경로·방법, 여럿),
 * 확인되지 않은 사유, 이의제기 방법, 지금 종결하는 사유, 알린 날·방법을 받고 한 번에 종결한다(이름·연락처 원문을 지운다).
 * 기다리는 기간이나 재요청 횟수는 법에 없어 두지 않는다: 법정 기한과 확인 요청 뒤 지난 날만 보이고 관리자가 판단한다.
 * 요구한 사람에게 보낼 통지문(고시 별지 제9호·제10호의 사유·이의제기방법 칸에 맞춤)을 화면이 만들어 보인다.
 */

type T = ReturnType<typeof useKaslAdminT>;

interface RequestRow {
  key: number;
  requestedOn: string;
  channel: VerificationChannel | '';
  method: string;
}

interface Values {
  requests: RequestRow[];
  reason: UnverifiedReason | '';
  objectionMethod: string;
  closingNote: string;
  acknowledged: boolean;
  notifiedOn: string;
  noticeMethod: string;
}

type ErrorKey =
  | 'acknowledged'
  | 'verificationRequests'
  | 'unverifiedReason'
  | 'objectionMethod'
  | 'closingNote'
  | 'notifiedOn'
  | 'noticeMethod';

interface Errors {
  fields: Partial<Record<ErrorKey, string>>;
  /** 확인 요청 기록의 칸별 오류(`verificationRequests[i].requestedOn` 등) */
  rows: Record<string, string>;
}

const NO_ERRORS: Errors = { fields: {}, rows: {} };

/** 확인 요청 기록 한 칸의 이름(서버의 칸 이름과 같다) */
type RowField = 'requestedOn' | 'channel' | 'method';
const rowField = (index: number, field: RowField) =>
  `verificationRequests[${String(index)}].${field}`;

/** 확인을 요청한 방법의 길이(서버 `PrivacyRequests.VERIFICATION_METHOD_MAX`) */
export const VERIFICATION_METHOD_MAX = 200;

/** 화면에 보이는 한국 날짜 */
function useDay(): (value: string) => string {
  const locale = useLocale();
  return (value) => formatDate(`${value}T00:00:00+09:00`, locale);
}

/** 근거 문구: 본인은 시행령 제46조 ①, 대리인이면 제45조 ②도 */
export function unverifiedBasisText(t: T, relation: PrivacyRequestDetail['relation']): string {
  return t(
    relation === 'SELF'
      ? 'kasl.privacyRequests.unverified.basis.self'
      : 'kasl.privacyRequests.unverified.basis.representative',
  );
}

/**
 * 요구한 사람에게 보낼 통지문 (고시 별지 제9호·제10호의 "사유"·"이의제기방법" 칸에 맞춤). 정보가 있는지와 개인정보를 넣지
 * 않는다: 요구 내용은 종류만, 받은 날, 확인을 요청한 날·경로·방법, 다시 요구할 수 있다는 것, 이의제기 방법, 근거
 */
export function unverifiedNoticeText(
  t: T,
  day: (value: string) => string,
  data: Pick<PrivacyRequestDetail, 'kinds' | 'receivedOn' | 'relation'>,
  requests: readonly { requestedOn: string; channel: VerificationChannel | ''; method: string }[],
  objectionMethod: string,
): string {
  const kinds = data.kinds
    .map((kind: PrivacyRequestKind) => t(`kasl.privacyRequests.unverified.notice.kind.${kind}`))
    .join('·');
  const blank = t('kasl.privacyRequests.unverified.notice.blank');
  const lines = [...requests]
    .sort((left, right) => left.requestedOn.localeCompare(right.requestedOn))
    .map((request) =>
      t('kasl.privacyRequests.unverified.notice.request', {
        date: request.requestedOn === '' ? blank : day(request.requestedOn),
        channel:
          request.channel === ''
            ? blank
            : t(`kasl.privacyRequests.unverified.channel.${request.channel}`),
        method: request.method.trim() === '' ? blank : request.method.trim(),
      }),
    );
  return [
    t('kasl.privacyRequests.unverified.notice.title'),
    '',
    t('kasl.privacyRequests.unverified.notice.request.kinds', {
      kinds,
      date: day(data.receivedOn),
    }),
    t('kasl.privacyRequests.unverified.notice.result'),
    '',
    t(
      data.relation === 'SELF'
        ? 'kasl.privacyRequests.unverified.notice.reason.self'
        : 'kasl.privacyRequests.unverified.notice.reason.representative',
    ),
    ...lines,
    t('kasl.privacyRequests.unverified.notice.again'),
    '',
    t('kasl.privacyRequests.unverified.notice.objection', {
      method: objectionMethod.trim() === '' ? blank : objectionMethod.trim(),
    }),
    t('kasl.privacyRequests.unverified.notice.basis', {
      basis: unverifiedBasisText(t, data.relation),
    }),
  ].join('\n');
}

/** 닫은 요구의 기록 줄(결정 구역 안의 `dl`에 넣는다). 줄 모양은 상세 화면의 것을 받는다 */
export function UnverifiedRows({
  data,
  Row,
}: {
  data: PrivacyRequestDetail;
  Row: (props: { label: string; children: ReactNode }) => ReactNode;
}) {
  const t = useKaslAdminT();
  const day = useDay();
  if (data.outcome !== 'UNVERIFIED') return null;
  return (
    <>
      <Row label={t('kasl.privacyRequests.unverified.field.basis')}>
        {unverifiedBasisText(t, data.relation)}
      </Row>
      <Row label={t('kasl.privacyRequests.unverified.field.requests')}>
        <ul className="flex flex-col gap-1" data-kasl-verification-requests="">
          {data.verificationRequests.map((request, index) => (
            <li key={index}>
              {t('kasl.privacyRequests.unverified.request.text', {
                date: day(request.requestedOn),
                channel: t(`kasl.privacyRequests.unverified.channel.${request.channel}`),
                method: request.method,
              })}
            </li>
          ))}
        </ul>
      </Row>
      {data.unverifiedReason !== null && (
        <Row label={t('kasl.privacyRequests.unverified.field.reason')}>
          {t(`kasl.privacyRequests.unverified.reason.${data.unverifiedReason}`)}
        </Row>
      )}
    </>
  );
}

/**
 * 결정 구역의 안내와 [확인되지 않아 닫기]. 결과를 정하기 전에만 보인다. 본인의 요구에 본인 확인 방법이 적혀 있으면
 * 확인이 된 요구라 보이지 않는다(서버도 409)
 */
export function UnverifiedCloseOffer({
  data,
  buttonRef,
  onStart,
}: {
  data: PrivacyRequestDetail;
  /** 폼을 닫으면 초점이 돌아올 버튼 */
  buttonRef: RefObject<HTMLButtonElement | null>;
  onStart: () => void;
}) {
  const t = useKaslAdminT();
  if (data.outcome !== null || (data.relation === 'SELF' && data.identityCheck !== null)) {
    return null;
  }
  return (
    <div
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-unverified-offer=""
    >
      <h3 className="text-lg font-bold">{t('kasl.privacyRequests.unverified.offer.title')}</h3>
      <p>{t('kasl.privacyRequests.unverified.offer.body')}</p>
      <div>
        <Button ref={buttonRef} onClick={onStart}>
          {t('kasl.privacyRequests.unverified.action')}
        </Button>
      </div>
    </div>
  );
}

let nextRowKey = 1;
const emptyRow = (requestedOn: string): RequestRow => {
  nextRowKey += 1;
  return { key: nextRowKey, requestedOn, channel: '', method: '' };
};

/** [확인되지 않아 닫기]의 폼 */
export function UnverifiedCloseForm({
  data,
  profile,
  canDefer,
  onDefer,
  onSaved,
  onFailed,
  onEdit,
  onCancel,
}: {
  data: PrivacyRequestDetail;
  profile: PrivacyRequestProfile;
  /** 열람 요구이고 연기하지 않았으면 열람 연기로 잇는다 */
  canDefer: boolean;
  onDefer: () => void;
  onSaved: (next: PrivacyRequestDetail) => Promise<unknown>;
  onFailed: (error: unknown) => Promise<unknown>;
  /** 칸에 입력했다. 닫거나 다른 폼으로 바꾸기 전에 묻는 일은 화면이 맡는다 */
  onEdit: () => void;
  onCancel: () => void;
}) {
  const t = useKaslAdminT();
  const day = useDay();
  const lawBasis = useLawBasis();
  const api = usePrivacyRequestsApi();
  /** 확인을 요청할 수 있었던 날이 하루뿐이면(오늘 받은 요구) 그날을 채운다. 아니면 실제로 요청한 날을 적게 비워 둔다 */
  const onlyDay = data.receivedOn === profile.today ? profile.today : '';
  const [values, setValues] = useState<Values>({
    requests: [emptyRow(onlyDay)],
    reason: '',
    objectionMethod: data.objectionMethod ?? '',
    closingNote: '',
    acknowledged: false,
    // 통지문을 보내고 바로 적는 일이 많아 오늘을 채워 둔다
    notifiedOn: profile.today,
    noticeMethod: '',
  });
  const [errors, setErrors] = useState<Errors>(NO_ERRORS);
  /** 고친 칸의 오류를 지운다 */
  const clear = (fields: readonly ErrorKey[], rows: readonly string[] = []) => {
    const without = <T extends object>(all: T, keys: readonly string[]) =>
      Object.fromEntries(Object.entries(all).filter(([key]) => !keys.includes(key))) as T;
    setErrors((current) => ({
      fields: without(current.fields, fields),
      rows: without(current.rows, rows),
    }));
  };
  const [confirming, setConfirming] = useState(false);
  const focusAfterRender = useFocusAfterRender();
  const guard = useFormGuard();
  const [busy, setBusy] = useState(false);
  const acknowledgedRef = useRef<HTMLInputElement>(null);
  const {
    listRef: requestsRef,
    fallbackRef: addRequestRef,
    focusNext,
  } = useRemovedItemFocus<HTMLFieldSetElement>('[data-kasl-verification-request]');
  const reasonRef = useRef<HTMLInputElement>(null);
  const objectionRef = useRef<HTMLTextAreaElement>(null);
  const noteRef = useRef<HTMLTextAreaElement>(null);
  const notifiedOnRef = useRef<HTMLInputElement>(null);
  const noticeMethodRef = useRef<HTMLInputElement>(null);
  const rowRefs = useRef(new Map<string, HTMLElement>());

  const set = <K extends keyof Values>(key: K, value: Values[K]) => {
    setValues((current) => ({ ...current, [key]: value }));
    clear([
      key === 'reason' ? 'unverifiedReason' : key === 'requests' ? 'verificationRequests' : key,
    ]);
  };
  const setRow = (index: number, change: Partial<RequestRow>) => {
    setValues((current) => ({
      ...current,
      requests: current.requests.map((row, at) => (at === index ? { ...row, ...change } : row)),
    }));
    // 알린 날은 마지막으로 요청한 날에 달렸다
    clear(
      change.requestedOn === undefined
        ? ['verificationRequests']
        : ['verificationRequests', 'notifiedOn'],
      (Object.keys(change) as RowField[]).map((field) => rowField(index, field)),
    );
  };

  const fieldRefs: Record<ErrorKey, RefObject<HTMLElement | null>> = {
    acknowledged: acknowledgedRef,
    verificationRequests: requestsRef,
    unverifiedReason: reasonRef,
    objectionMethod: objectionRef,
    closingNote: noteRef,
    notifiedOn: notifiedOnRef,
    noticeMethod: noticeMethodRef,
  };
  // 화면 순서대로 첫 오류에 초점을 둔다
  const ORDER: ErrorKey[] = [
    'acknowledged',
    'verificationRequests',
    'unverifiedReason',
    'objectionMethod',
    'closingNote',
    'notifiedOn',
    'noticeMethod',
  ];

  const show = (found: Errors) => {
    setErrors(found);
    // 서버의 오류는 확인 대화상자를 닫으면서 보인다: 대화상자가 초점을 연 버튼으로 되돌린 뒤에 옮긴다
    const firstRow = Object.keys(found.rows)[0];
    const ack = found.fields.acknowledged;
    if (ack === undefined && firstRow !== undefined) {
      const target = rowRefs.current.get(firstRow);
      if (target !== undefined) {
        focusAfterRender(() => target);
        return;
      }
    }
    const first = ORDER.find((key) => found.fields[key] !== undefined);
    const target = first === undefined ? null : fieldRefs[first].current;
    if (target !== null) focusAfterRender(() => target);
  };

  const latest = values.requests
    .map((row) => row.requestedOn)
    .filter((value) => value !== '')
    .sort()
    .at(-1);
  const earliest = values.requests
    .map((row) => row.requestedOn)
    .filter((value) => value !== '')
    .sort()
    .at(0);

  const check = (): Errors => {
    const found: Errors = { fields: {}, rows: {} };
    if (!values.acknowledged) {
      found.fields.acknowledged = t('kasl.privacyRequests.unverified.error.acknowledged');
    }
    values.requests.forEach((row, index) => {
      if (
        row.requestedOn === '' ||
        row.requestedOn < data.receivedOn ||
        row.requestedOn > profile.today
      ) {
        found.rows[rowField(index, 'requestedOn')] = t(
          'kasl.privacyRequests.unverified.error.requestedOn',
        );
      }
      if (row.channel === '') {
        found.rows[rowField(index, 'channel')] = t('kasl.privacyRequests.unverified.error.channel');
      }
      if (row.method.trim() === '') {
        found.rows[rowField(index, 'method')] = t('kasl.privacyRequests.unverified.error.method');
      }
    });
    if (values.reason === '') {
      found.fields.unverifiedReason = t('kasl.privacyRequests.unverified.error.reason');
    }
    if (values.objectionMethod.trim() === '') {
      found.fields.objectionMethod = t('kasl.privacyRequests.error.objectionMethod');
    }
    if (values.closingNote.trim() === '') {
      found.fields.closingNote = t('kasl.privacyRequests.unverified.error.closingNote');
    }
    if (
      values.notifiedOn === '' ||
      values.notifiedOn > profile.today ||
      values.notifiedOn < (latest ?? data.receivedOn)
    ) {
      found.fields.notifiedOn = t('kasl.privacyRequests.unverified.error.notifiedOn');
    }
    if (values.noticeMethod.trim() === '') {
      found.fields.noticeMethod = t('kasl.privacyRequests.error.noticeMethod');
    }
    return found;
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = check();
    if (Object.keys(found.fields).length > 0 || Object.keys(found.rows).length > 0) {
      show(found);
      return;
    }
    setErrors(NO_ERRORS);
    setConfirming(true);
  };

  const send = () => {
    if (busy) return;
    setBusy(true);
    api
      .closeUnverified(data.id, {
        verificationRequests: values.requests.map((row) => ({
          requestedOn: row.requestedOn,
          channel: row.channel === '' ? null : row.channel,
          method: row.method.trim(),
        })),
        reason: values.reason === '' ? null : values.reason,
        objectionMethod: values.objectionMethod.trim(),
        closingNote: values.closingNote.trim(),
        acknowledged: values.acknowledged,
        notifiedOn: values.notifiedOn,
        noticeMethod: values.noticeMethod.trim(),
        version: data.version,
      })
      .then(
        async (next) => {
          guard.saved();
          setConfirming(false);
          await onSaved(next);
        },
        async (error: unknown) => {
          setConfirming(false);
          const fields = fieldErrorsFromApi<Record<string, string>>(error);
          if (fields !== undefined) {
            const found: Errors = { fields: {}, rows: {} };
            for (const [field, message] of Object.entries(fields)) {
              if (message === undefined) continue;
              if (field.startsWith('verificationRequests[')) {
                found.rows[field] = message;
              } else if ((ORDER as string[]).includes(field)) {
                found.fields[field as ErrorKey] = message;
              }
            }
            if (Object.keys(found.fields).length > 0 || Object.keys(found.rows).length > 0) {
              show(found);
              return;
            }
          }
          await onFailed(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const left = daysBetween(profile.today, data.dueOn);
  const noticeText = unverifiedNoticeText(t, day, data, values.requests, values.objectionMethod);

  return (
    <>
      <AdminForm guardLeave={guard} onEdit={onEdit} onSubmit={submit} data-kasl-unverified-form="">
        <h3 className="text-lg font-bold">{t('kasl.privacyRequests.unverified.form.title')}</h3>
        <HelpParagraph
          subject={t('kasl.privacyRequests.unverified.form.title')}
          basis={lawBasis(
            'pipaDecree',
            t('kasl.privacyRequests.unverified.form.description.basis.article'),
            t('kasl.privacyRequests.unverified.form.description.basis.summary'),
          )}
        >
          {t('kasl.privacyRequests.unverified.form.description')}
        </HelpParagraph>

        <Notice tone="warning" title={t('kasl.privacyRequests.unverified.documents.title')}>
          <HelpParagraph
            subject={t('kasl.privacyRequests.unverified.documents.title.short')}
            basis={lawBasis(
              'privacyGuideline',
              t('kasl.privacyRequests.unverified.documents.basis.article'),
              t('kasl.privacyRequests.unverified.documents.basis.summary'),
            )}
            moreHelp={t('kasl.privacyRequests.unverified.documents.more')}
          >
            {t('kasl.privacyRequests.unverified.documents.body')}
          </HelpParagraph>
        </Notice>
        <CheckboxField
          label={t('kasl.privacyRequests.unverified.field.acknowledged')}
          required
          value={values.acknowledged}
          error={errors.fields.acknowledged}
          inputRef={acknowledgedRef}
          onChange={(value) => {
            set('acknowledged', value);
          }}
        />

        <div className="flex flex-col gap-1" data-kasl-unverified-timing="">
          <p>
            {left < 0
              ? t('kasl.privacyRequests.unverified.timing.overdue', {
                  date: day(data.dueOn),
                  days: -left,
                })
              : t('kasl.privacyRequests.unverified.timing.left', {
                  date: day(data.dueOn),
                  days: left,
                })}
          </p>
          {earliest !== undefined && latest !== undefined && (
            <p data-kasl-unverified-elapsed="">
              {t('kasl.privacyRequests.unverified.timing.elapsed', {
                first: Math.max(0, daysBetween(earliest, profile.today)),
                last: Math.max(0, daysBetween(latest, profile.today)),
              })}
            </p>
          )}
          <p className="text-text-muted">{t('kasl.privacyRequests.unverified.timing.noWait')}</p>
          {canDefer && (
            <p className="flex flex-wrap items-center gap-2" data-kasl-unverified-defer="">
              <span>{t('kasl.privacyRequests.unverified.timing.defer')}</span>
              <Button size="sm" onClick={onDefer}>
                {t('kasl.privacyRequests.defer.action')}
              </Button>
            </p>
          )}
        </div>

        <fieldset
          ref={requestsRef}
          tabIndex={-1}
          className="border-line rounded-card flex flex-col gap-4 border p-4"
          data-kasl-verification-request-list=""
        >
          <legend className="px-1 font-bold">
            {t('kasl.privacyRequests.unverified.field.requests')}
          </legend>
          <p className="text-text-muted">
            {t('kasl.privacyRequests.unverified.field.requests.help')}
          </p>
          {values.requests.map((row, index) => {
            const number = index + 1;
            return (
              <fieldset
                key={row.key}
                className="flex flex-col gap-3"
                data-kasl-verification-request=""
              >
                <legend className={labelClass}>
                  {t('kasl.privacyRequests.unverified.request.legend', { number })}
                </legend>
                <FieldRow>
                  <TextField
                    label={t('kasl.privacyRequests.unverified.field.requestedOn', { number })}
                    width="sm"
                    required
                    type="date"
                    autoComplete="off"
                    min={data.receivedOn}
                    max={profile.today}
                    value={row.requestedOn}
                    error={errors.rows[rowField(index, 'requestedOn')]}
                    inputRef={(element: HTMLInputElement | null) => {
                      if (element === null) rowRefs.current.delete(rowField(index, 'requestedOn'));
                      else rowRefs.current.set(rowField(index, 'requestedOn'), element);
                    }}
                    onChange={(value) => {
                      setRow(index, { requestedOn: value });
                    }}
                  />
                  <SelectField
                    label={t('kasl.privacyRequests.unverified.field.channel', { number })}
                    width="md"
                    required
                    value={row.channel}
                    options={[
                      { value: '', label: t('kasl.privacyRequests.unverified.channel.choose') },
                      ...VERIFICATION_CHANNELS.map((channel) => ({
                        value: channel,
                        label: t(`kasl.privacyRequests.unverified.channel.${channel}`),
                      })),
                    ]}
                    error={errors.rows[rowField(index, 'channel')]}
                    inputRef={(element: HTMLElement | null) => {
                      if (element === null) rowRefs.current.delete(rowField(index, 'channel'));
                      else rowRefs.current.set(rowField(index, 'channel'), element);
                    }}
                    onChange={(value) => {
                      setRow(index, { channel: value as VerificationChannel | '' });
                    }}
                  />
                </FieldRow>
                <TextField
                  label={t('kasl.privacyRequests.unverified.field.method', { number })}
                  help={t('kasl.privacyRequests.unverified.field.method.help')}
                  required
                  maxLength={VERIFICATION_METHOD_MAX}
                  autoComplete="off"
                  value={row.method}
                  error={errors.rows[rowField(index, 'method')]}
                  inputRef={(element: HTMLInputElement | null) => {
                    if (element === null) rowRefs.current.delete(rowField(index, 'method'));
                    else rowRefs.current.set(rowField(index, 'method'), element);
                  }}
                  onChange={(value) => {
                    setRow(index, { method: value });
                  }}
                />
                {values.requests.length > 1 && (
                  <div>
                    <Button
                      size="sm"
                      onClick={() => {
                        setValues((current) => ({
                          ...current,
                          requests: current.requests.filter((_, at) => at !== index),
                        }));
                        setErrors(NO_ERRORS);
                        focusNext(index);
                      }}
                    >
                      {t('kasl.privacyRequests.unverified.request.remove', { number })}
                    </Button>
                  </div>
                )}
              </fieldset>
            );
          })}
          {errors.fields.verificationRequests !== undefined && (
            <p className="text-danger" role="alert">
              {errors.fields.verificationRequests}
            </p>
          )}
          {values.requests.length < profile.verificationRequestsMax && (
            <div>
              <Button
                ref={addRequestRef}
                size="sm"
                onClick={() => {
                  setValues((current) => ({
                    ...current,
                    requests: [...current.requests, emptyRow(onlyDay)],
                  }));
                }}
              >
                {t('kasl.privacyRequests.unverified.request.add')}
              </Button>
            </div>
          )}
        </fieldset>

        <RadioGroupField
          name="kasl-unverified-reason"
          label={t('kasl.privacyRequests.unverified.field.reason')}
          help={t('kasl.privacyRequests.unverified.field.reason.help')}
          required
          value={values.reason}
          options={UNVERIFIED_REASONS.map((reason) => ({
            value: reason,
            label: t(`kasl.privacyRequests.unverified.reason.${reason}`),
            help: t(`kasl.privacyRequests.unverified.reason.${reason}.help`),
          }))}
          error={errors.fields.unverifiedReason}
          inputRef={reasonRef}
          onChange={(value) => {
            set('reason', value as UnverifiedReason);
          }}
        />

        <div className="flex flex-col gap-1">
          <p className="font-medium">{t('kasl.privacyRequests.unverified.field.basis')}</p>
          <p data-kasl-unverified-basis="">{unverifiedBasisText(t, data.relation)}</p>
          <p className="text-text-muted">{t('kasl.privacyRequests.unverified.basis.help')}</p>
        </div>

        <TextAreaField
          label={t('kasl.privacyRequests.field.objectionMethod')}
          help={t('kasl.privacyRequests.unverified.field.objectionMethod.help')}
          required
          rows={2}
          maxLength={500}
          autoComplete="off"
          value={values.objectionMethod}
          error={errors.fields.objectionMethod}
          inputRef={objectionRef}
          onChange={(value) => {
            set('objectionMethod', value);
          }}
        />
        <TextAreaField
          label={t('kasl.privacyRequests.unverified.field.closingNote')}
          help={t('kasl.privacyRequests.unverified.field.closingNote.help')}
          required
          rows={2}
          maxLength={500}
          autoComplete="off"
          value={values.closingNote}
          error={errors.fields.closingNote}
          inputRef={noteRef}
          onChange={(value) => {
            set('closingNote', value);
          }}
        />

        <section
          className="border-line rounded-card flex flex-col gap-3 border p-4"
          aria-labelledby="kasl-unverified-notice-title"
          data-kasl-unverified-notice=""
        >
          <h4 id="kasl-unverified-notice-title" className="font-bold">
            {t('kasl.privacyRequests.unverified.notice.heading')}
          </h4>
          <HelpParagraph
            subject={t('kasl.privacyRequests.unverified.notice.heading')}
            basis={lawBasis(
              'pipaDecree',
              t('kasl.privacyRequests.unverified.notice.help.basis.article'),
              t('kasl.privacyRequests.unverified.notice.help.basis.summary'),
            )}
          >
            {t('kasl.privacyRequests.unverified.notice.help')}
          </HelpParagraph>
          <p data-kasl-unverified-contact="">
            {t('kasl.privacyRequests.unverified.notice.contact', {
              contact: data.requesterContact ?? t('kasl.privacyRequests.none'),
            })}
          </p>
          <TextAreaField
            label={t('kasl.privacyRequests.unverified.notice.text')}
            help={t('kasl.privacyRequests.unverified.notice.text.help')}
            rows={14}
            readOnly
            value={noticeText}
            onChange={() => {}}
          />
        </section>

        <FieldRow>
          <TextField
            label={t('kasl.privacyRequests.field.notifiedOn')}
            width="sm"
            help={t('kasl.privacyRequests.unverified.field.notifiedOn.help')}
            required
            type="date"
            autoComplete="off"
            min={latest ?? data.receivedOn}
            max={profile.today}
            value={values.notifiedOn}
            error={errors.fields.notifiedOn}
            inputRef={notifiedOnRef}
            onChange={(value) => {
              set('notifiedOn', value);
            }}
          />
          <TextField
            label={t('kasl.privacyRequests.field.noticeMethod')}
            width="md"
            help={t('kasl.privacyRequests.field.noticeMethod.help')}
            required
            maxLength={200}
            autoComplete="off"
            value={values.noticeMethod}
            error={errors.fields.noticeMethod}
            inputRef={noticeMethodRef}
            onChange={(value) => {
              set('noticeMethod', value);
            }}
          />
        </FieldRow>
        <div className="flex flex-wrap gap-2">
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.privacyRequests.unverified.submit')}
          </Button>
          <Button
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              if (!busy) onCancel();
            }}
          >
            {t('kasl.privacyRequests.cancel')}
          </Button>
        </div>
      </AdminForm>
      <ConfirmDialog
        open={confirming}
        title={t('kasl.privacyRequests.unverified.confirm.title')}
        description={t('kasl.privacyRequests.unverified.confirm.body')}
        confirmLabel={t('kasl.privacyRequests.unverified.confirm.action')}
        danger
        busy={busy}
        onConfirm={send}
        onCancel={() => {
          if (!busy) setConfirming(false);
        }}
      />
    </>
  );
}
