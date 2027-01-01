import { useState } from 'react';
import { fieldErrorsFromApi, saveBlob } from '@isaacwell/kasl/api';
import { announce, useForm, useT } from '@isaacwell/kasl/headless';
import { usePublicWrite } from '@isaacwell/kasl/site';
import { PageTitle } from '@isaacwell/kasl/site-ui';
import {
  Button,
  FieldError,
  Form,
  Notice,
  RadioGroupField,
  TextAreaField,
  TextField,
} from '@isaacwell/kasl/ui';
import type { components } from '../../generated/site-api.ts';
import { i18n } from '../../i18n.ts';
import { ESTIMATE_SHEET_URL } from './api.ts';

const WORKS = [
  'NEW_SITE',
  'RENEWAL',
  'MAINTENANCE',
] as const satisfies readonly components['schemas']['EstimateSheetRequest']['work'][];

/**
 * 비회원이 답을 보내고 그 자리에서 파일을 받는 화면의 견본. 백엔드의 `@PublicWrite`(NOT_STORED)와 한 쌍이다.
 * 담당자가 받아 답해야 하거나 개인정보를 받는 화면이면 이것이 아니라 공개 폼(`PublicForm`)으로 만든다.
 */
export function EstimateSheetPage() {
  const t = useT(i18n);
  const write = usePublicWrite(ESTIMATE_SHEET_URL);
  const [saved, setSaved] = useState<string | null>(null);
  const form = useForm({
    initialValues: { project: '', work: '', details: '' },
    validate: ({ project, work }) => ({
      ...(project.trim() === '' && { project: t('site.estimate-sheet.project.required') }),
      ...(work === '' && { work: t('site.estimate-sheet.work.required') }),
    }),
    onSubmit: async (values) => {
      setSaved(null);
      try {
        const file = await write.download(values);
        const name = file.filename ?? 'estimate.txt';
        saveBlob(file.blob, name);
        const done = t('site.estimate-sheet.done', { name });
        setSaved(done);
        // 초점은 버튼에 남으므로 결과를 화면 낭독기에도 알린다
        announce(done);
        return undefined;
      } catch (error) {
        // 서버가 막은 칸이 있으면 그 칸 옆에, 나머지(한도 초과, 연결 실패)는 `submitError`로 폼 끝에 보인다
        const fields = fieldErrorsFromApi<typeof values>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  const failure = write.failureText(form.submitError);
  return (
    <article>
      <PageTitle lead={t('site.estimate-sheet.lead')}>{t('site.estimate-sheet.title')}</PageTitle>
      <Form onSubmit={form.handleSubmit}>
        <p>{t('site.estimate-sheet.notStored')}</p>
        <TextField
          label={t('site.estimate-sheet.project')}
          required
          maxLength={100}
          autoComplete="off"
          {...form.field('project')}
        />
        <RadioGroupField
          label={t('site.estimate-sheet.work')}
          required
          options={WORKS.map((work) => ({
            value: work,
            label: t(`site.estimate-sheet.work.${work}`),
          }))}
          {...form.field('work')}
        />
        <TextAreaField
          label={t('site.estimate-sheet.details')}
          optional
          rows={6}
          maxLength={2000}
          {...form.field('details')}
        />
        {failure !== null && <FieldError role="alert">{failure}</FieldError>}
        <div>
          <Button type="submit" variant="primary" aria-disabled={write.sending}>
            {write.sending ? t('site.estimate-sheet.sending') : t('site.estimate-sheet.submit')}
          </Button>
        </div>
      </Form>
      {saved !== null && (
        <div className="mt-6">
          <Notice tone="success">{saved}</Notice>
        </div>
      )}
    </article>
  );
}
