import { useLayoutEffect } from 'react';
import type { ApiClient } from '../api/client.ts';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { useField, useForm } from '../headless/form.ts';
import { useSubmitWhenReady } from '../headless/hydrated.ts';
import { FieldErrorIcon } from '../ui/form.tsx';
import { usePublicCount } from '../ui/public-count.tsx';
import { createReportApi } from './api.ts';
import { useReportT } from './messages/index.ts';
import { FailureAlert, type ReportClassNames } from './parts.tsx';

/** 의견의 글자 수 상한 (백엔드 `ReportObjections.MAX_LENGTH`) */
const BODY_MAX = 2000;

/** 의견을 제출하는 조치: 이메일의 링크에 있는 일회용 값이거나, 로그인한 회원이 등록한 글 */
export type ObjectionOf = { token: string } | { targetType: string; targetId: number };

/** 게시자의 의견 입력란과 버튼. 의견 제출 화면과 대화상자가 함께 사용한다. 무엇으로 신고되었는지는 어디에도 표시하지 않는다 */
export function ObjectionForm({
  of,
  classNames,
  client,
  onProgress,
  onSubmitted,
  onCancel,
}: {
  of: ObjectionOf;
  classNames: ReportClassNames;
  client: ApiClient | undefined;
  /** 보내는 중인지, 제출하지 않은 의견이 있는지 */
  onProgress: (progress: { busy: boolean; unfinished: boolean }) => void;
  onSubmitted: () => void;
  /** 대화상자이면 [취소]를 둔다 */
  onCancel?: () => void;
}) {
  const t = useReportT();
  const ready = useSubmitWhenReady();
  const form = useForm<{ body: string }>({
    initialValues: { body: '' },
    validate: ({ body }) =>
      body.trim() === '' ? { body: t('kasl.report.objection.error.body') } : {},
    onSubmit: async ({ body }) => {
      const api = createReportApi(client);
      const text = body.trim();
      try {
        await ('token' in of
          ? api.objection({ token: of.token, body: text })
          : api.memberObjection({ ...of, body: text }));
      } catch (error) {
        const fields = fieldErrorsFromApi<{ body: string }>(error);
        // 링크를 사용할 수 없는 이유(`token`)처럼 입력란이 없는 오류는 폼이 버튼 위의 안내에 표시한다
        if (fields !== undefined) return fields;
        throw error;
      }
      onSubmitted();
      return undefined;
    },
  });
  const { submitting, changed } = form;
  useLayoutEffect(() => {
    onProgress({ busy: submitting, unfinished: changed });
  }, [onProgress, submitting, changed]);
  const { inputRef, error } = form.field('body');
  const field = useField({ error, hasHelp: true, required: true });
  const count = usePublicCount({
    value: form.values.body,
    max: BODY_MAX,
    controlProps: field.controlProps,
    inputRef,
    multiline: true,
    errorClassName: classNames.error,
  });
  return (
    <form
      noValidate
      className={classNames.form}
      onSubmit={form.handleSubmit}
      data-kasl-report-objection=""
    >
      <div className={classNames.field}>
        <label {...field.labelProps} className={classNames.label}>
          {t('kasl.report.objection.body')}
          <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
        </label>
        <textarea
          {...count.inputProps}
          name="body"
          rows={8}
          value={form.values.body}
          className={classNames.input}
          onChange={(event) => {
            form.setValue('body', event.target.value);
          }}
        />
        <p {...field.helpProps} className={classNames.help}>
          {t('kasl.report.objection.bodyHelp')}
        </p>
        {count.notes}
        {error !== undefined && (
          <p {...field.errorProps} className={classNames.error}>
            <FieldErrorIcon />
            {error}
          </p>
        )}
      </div>
      <FailureAlert error={form.submitError} classNames={classNames} />
      <p
        className={
          onCancel === undefined
            ? classNames.actions
            : (classNames.dialogActions ?? classNames.actions)
        }
      >
        {onCancel !== undefined && (
          <>
            <button
              type="button"
              className={classNames.secondaryButton}
              aria-disabled={submitting ? true : undefined}
              onClick={onCancel}
            >
              {t('kasl.report.cancel')}
            </button>{' '}
          </>
        )}
        <button
          type="submit"
          {...ready}
          className={classNames.button}
          aria-disabled={submitting ? true : undefined}
          onClick={(event) => {
            if (submitting) event.preventDefault();
          }}
        >
          {t('kasl.report.objection.submit')}
        </button>
      </p>
    </form>
  );
}
