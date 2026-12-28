import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import type { FieldError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { CheckboxField, RadioGroupField, TextField } from '../AdminForm.tsx';
import { SUBMISSION_STATUS } from '../forms/forms-api.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { LoadingState } from '../parts.tsx';
import { kstDayStart } from '../review/review-api.ts';
import { ChannelNoticeForm } from './ChannelNoticeForm.tsx';
import {
  FORM_NOTICE_CHOICES_URL,
  FORM_SUBMISSION_STATUSES,
  type FormChoice,
  type FormNoticeTarget,
  type FormSubmissionStatus,
  usePrivacyIncidentsApi,
} from './incidents-api.ts';
import { useFieldErrors } from './field-errors.ts';
import { FieldError as ErrorText } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { HelpParagraph, OptionalMark } from '../../ui/form.tsx';

interface TargetErrors {
  forms?: string;
  /** 폼 키 → 이메일 항목의 오류 */
  fields?: Record<string, string>;
  from?: string;
  until?: string;
  target?: string;
}

/** 폼에서 쓸 이메일 항목: 답변 폼은 고정, 하나뿐이면 그것, 여럿이면 고른 것(기본값 없음), 없으면 null */
function fixedFieldOf(form: FormChoice): string | null {
  if (form.fixedField !== null) return form.fixedField;
  const [only] = form.emailFields;
  return form.emailFields.length === 1 && only !== undefined ? only.name : null;
}

/**
 * 폼 제출자에게 메일로 통지 (`/privacy-incidents/:id/form-notices`, 최고관리자 전용 + 재인증).
 * 폼(여럿)과 제출 기간, 처리 상태로 대상을 고른다. 폼마다 메일을 보낼 이메일 항목이 정해진다: 답변 폼은 답변을 받을 항목으로 고정이고,
 * 이메일 항목이 여럿인 폼은 기본값 없이 고른다(본인이 아닌 주소로 보내면 통지가 아니다). 이메일 항목이 없는 폼의 제출은 연락처 모름으로 센다.
 * 미리 보기는 제출 수, 메일 수(같은 주소는 한 통), 연락처 모름 수를 보이고 주소는 보이지 않는다
 */
export function FormIncidentNoticePage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = usePrivacyIncidentsApi();
  const choices = useQuery({
    queryKey: apiKey(FORM_NOTICE_CHOICES_URL),
    queryFn: ({ signal }) => api.formChoices(signal),
    ...REAUTH_QUERY,
  });
  const [chosen, setChosen] = useState<readonly string[]>([]);
  const [fields, setFields] = useState<Readonly<Record<string, string>>>({});
  const [from, setFrom] = useState('');
  const [until, setUntil] = useState('');
  const [statuses, setStatuses] = useState<readonly FormSubmissionStatus[]>([]);
  const target = [chosen, from, until, statuses].map(String).join(' ');
  const [errors, setErrors] = useFieldErrors<TargetErrors>({
    forms: chosen,
    from,
    until: `${from} ${until}`,
    target,
  });
  const formsRef = useRef<HTMLFieldSetElement>(null);
  const fromRef = useRef<HTMLInputElement>(null);
  const untilRef = useRef<HTMLInputElement>(null);
  const fieldRefs = useRef<Record<string, HTMLInputElement | null>>({});

  if (choices.isPending) return <LoadingState />;
  const forms = choices.data ?? [];
  const selected = forms.filter((form) => chosen.includes(form.key));
  const number = (count: number) => formatNumber(count, locale);

  /** 폼마다 하나인 이메일 항목의 오류는 고친 폼의 것만 지운다 */
  const clearField = (key: string) => {
    const { [key]: _fixed, ...fieldErrors } = errors.fields ?? {};
    setErrors({ ...errors, fields: fieldErrors });
  };

  const show = (found: TargetErrors, focus: boolean) => {
    setErrors(found);
    if (!focus) return;
    const fieldKey = selected.find((form) => found.fields?.[form.key] !== undefined)?.key;
    const element =
      found.forms !== undefined || found.target !== undefined
        ? formsRef.current
        : fieldKey !== undefined
          ? (fieldRefs.current[fieldKey] ?? null)
          : found.from !== undefined
            ? fromRef.current
            : found.until !== undefined
              ? untilRef.current
              : null;
    if (element !== null) focusByCode(element);
  };

  const readTarget = (focus: boolean): FormNoticeTarget | null => {
    const found: TargetErrors = {};
    if (selected.length === 0) found.forms = t('kasl.privacyIncidents.form.error.forms');
    const missing = Object.fromEntries(
      selected
        .filter((form) => fixedFieldOf(form) === null && form.emailFields.length > 1)
        .filter((form) => (fields[form.key] ?? '') === '')
        .map((form) => [form.key, t('kasl.privacyIncidents.form.error.emailField')] as const),
    );
    if (Object.keys(missing).length > 0) found.fields = missing;
    if (from === '') found.from = t('kasl.privacyIncidents.form.error.from');
    if (until === '') found.until = t('kasl.privacyIncidents.form.error.until');
    else if (from !== '' && from > until) found.until = t('kasl.privacyIncidents.form.error.range');
    if (Object.keys(found).length > 0) {
      show(found, focus);
      return null;
    }
    setErrors({});
    return {
      forms: selected.map((form) => ({
        formKey: form.key,
        emailField: fixedFieldOf(form) ?? fields[form.key] ?? null,
      })),
      from: kstDayStart(from),
      // 끝 날짜까지 넣는다: 서버는 끝을 넣지 않으므로 다음 날 0시로 보낸다
      until: kstDayStart(until, 1),
      ...(statuses.length === 0 ? {} : { statuses: [...statuses] }),
    };
  };

  /** 서버의 대상 오류: `target.forms`, `target.forms[0].emailField`, `target.from`, `target` */
  const showTargetErrors = (fieldErrors: readonly FieldError[], focus: boolean) => {
    const found: TargetErrors = {};
    for (const error of fieldErrors) {
      const index = /^target\.forms\[(\d+)\]\.emailField$/.exec(error.field);
      const form = index === null ? undefined : selected[Number(index[1])];
      if (form !== undefined) found.fields = { ...found.fields, [form.key]: error.message };
      else if (error.field === 'target.forms') found.forms ??= error.message;
      else if (error.field === 'target.from') found.from ??= error.message;
      else if (error.field === 'target.until') found.until ??= error.message;
      else if (error.field.startsWith('target')) found.target ??= error.message;
    }
    if (Object.keys(found).length === 0) return false;
    show(found, focus);
    return true;
  };

  const targetKey = JSON.stringify([chosen, fields, from, until, statuses]);
  const targetFields = (
    <>
      <fieldset
        ref={formsRef}
        tabIndex={-1}
        aria-describedby={
          errors.forms === undefined && errors.target === undefined
            ? 'kasl-incident-forms-help'
            : 'kasl-incident-forms-help kasl-incident-forms-error'
        }
        className="border-line rounded-card flex flex-col gap-3 border p-4"
        data-kasl-incident-forms=""
      >
        <legend className="px-1 font-bold">{t('kasl.privacyIncidents.form.forms')}</legend>
        <p id="kasl-incident-forms-help">{t('kasl.privacyIncidents.form.forms.help')}</p>
        {choices.isError || forms.length === 0 ? (
          <p>{t('kasl.privacyIncidents.form.forms.none')}</p>
        ) : (
          forms.map((form) => {
            const fixed = fixedFieldOf(form);
            const checked = chosen.includes(form.key);
            return (
              <div key={form.key} className="flex flex-col gap-2">
                <CheckboxField
                  label={form.label}
                  value={checked}
                  onChange={(value) => {
                    setChosen((current) =>
                      value ? [...current, form.key] : current.filter((key) => key !== form.key),
                    );
                  }}
                />
                {checked && (
                  <div className="ms-8 flex flex-col gap-2">
                    {form.emailFields.length === 0 ? (
                      <p>{t('kasl.privacyIncidents.form.noEmail')}</p>
                    ) : fixed !== null ? (
                      <p>
                        {t(
                          form.fixedField !== null
                            ? 'kasl.privacyIncidents.form.replyField'
                            : 'kasl.privacyIncidents.form.onlyField',
                          {
                            field:
                              form.emailFields.find((field) => field.name === fixed)?.label ??
                              fixed,
                          },
                        )}
                      </p>
                    ) : (
                      <RadioGroupField
                        label={t('kasl.privacyIncidents.form.emailField', { form: form.label })}
                        help={t('kasl.privacyIncidents.form.emailField.help')}
                        name={`emailField-${form.key}`}
                        required
                        value={fields[form.key] ?? ''}
                        error={errors.fields?.[form.key]}
                        inputRef={(element) => {
                          fieldRefs.current[form.key] = element;
                        }}
                        onChange={(value) => {
                          setFields((current) => ({ ...current, [form.key]: value }));
                          clearField(form.key);
                        }}
                        options={form.emailFields.map((field) => ({
                          value: field.name,
                          label: field.label,
                        }))}
                      />
                    )}
                  </div>
                )}
              </div>
            );
          })
        )}
        {(errors.forms ?? errors.target) !== undefined && (
          <ErrorText id="kasl-incident-forms-error">{errors.forms ?? errors.target}</ErrorText>
        )}
      </fieldset>
      <fieldset className="border-line rounded-card flex flex-col gap-3 border p-4">
        <legend className="px-1 font-bold">{t('kasl.privacyIncidents.form.period')}</legend>
        <p>{t('kasl.privacyIncidents.form.period.help')}</p>
        <div className="flex flex-wrap gap-4">
          <TextField
            label={t('kasl.privacyIncidents.form.from')}
            required
            type="date"
            autoComplete="off"
            value={from}
            error={errors.from}
            inputRef={fromRef}
            onChange={setFrom}
          />
          <TextField
            label={t('kasl.privacyIncidents.form.until')}
            required
            type="date"
            autoComplete="off"
            value={until}
            error={errors.until}
            inputRef={untilRef}
            onChange={setUntil}
          />
        </div>
      </fieldset>
      <fieldset className="border-line rounded-card flex flex-col gap-3 border p-4">
        <legend className="px-1 font-bold">
          {t('kasl.privacyIncidents.form.statuses')}
          <OptionalMark />
        </legend>
        <p>{t('kasl.privacyIncidents.form.statuses.help')}</p>
        <div className="flex flex-wrap gap-x-6 gap-y-2">
          {FORM_SUBMISSION_STATUSES.map((status) => (
            <CheckboxField
              key={status}
              label={t(SUBMISSION_STATUS[status].label)}
              value={statuses.includes(status)}
              onChange={(value) => {
                setStatuses((current) =>
                  value ? [...current, status] : current.filter((item) => item !== status),
                );
              }}
            />
          ))}
        </div>
      </fieldset>
    </>
  );

  return (
    <ChannelNoticeForm
      group="FORM_SUBMITTERS"
      heading={t('kasl.privacyIncidents.formNotice.title')}
      description={t('kasl.privacyIncidents.formNotice.description')}
      targetFields={targetFields}
      targetKey={targetKey}
      readTarget={readTarget}
      showTargetErrors={showTargetErrors}
      preview={api.formPreview}
      send={api.formSend}
      mailCount={(preview) => preview.mailCount}
      renderPreview={(preview) => (
        <>
          <strong>
            {t('kasl.privacyIncidents.form.preview.count', {
              mails: number(preview.mailCount),
            })}
          </strong>
          <div data-kasl-incident-unknown={preview.unknownContactCount}>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.preview.title')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.preview.posting.basis.article'),
                t('kasl.privacyIncidents.preview.posting.basis.summary'),
              )}
            >
              {preview.unknownContactCount > 0 &&
                `${t('kasl.privacyIncidents.preview.unknown', {
                  count: number(preview.unknownContactCount),
                })} `}
              {t('kasl.privacyIncidents.preview.posting', { days: preview.postingMinimumDays })}
            </HelpParagraph>
          </div>
        </>
      )}
      noRecipients={t('kasl.privacyIncidents.form.error.noRecipients')}
      confirmBody={(kind, mails) => t('kasl.privacyIncidents.form.confirm.body', { kind, mails })}
    />
  );
}
