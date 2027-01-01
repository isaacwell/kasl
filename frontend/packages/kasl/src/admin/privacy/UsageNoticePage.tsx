import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import type {
  UsageNoticeForm,
  UsageNoticeMethod,
  UsageNoticeRecord,
  UsageNoticeTarget,
} from '../../api/types.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { useFieldErrors } from './field-errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { formatDate, formatNumber, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { useShowFailure } from '../Failure.tsx';
import {
  AdminForm,
  RadioGroupField,
  TextAreaField,
  NumberField,
  TextField,
} from '../AdminForm.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader, WhenSettled } from '../parts.tsx';
import {
  REVIEW_ALERTS_URL,
  USAGE_NOTICES_PATH,
  USAGE_NOTICES_URL,
  USAGE_NOTICE_FORM_URL,
  useReviewApi,
} from '../review/review-api.ts';
import { ReviewRetentionNote } from '../site/ReviewRetentionSection.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { MailPendingNotice } from './MailPendingNotice.tsx';

const RECENT = 10;
const METHODS: readonly UsageNoticeMethod[] = [
  'EMAIL',
  'WRITTEN',
  'SMS',
  'PHONE',
  'POPUP',
  'OTHER',
];
/** 작은 운영 주체가 대부분 고르는 답을 앞에 둔다 */
const TARGETS: readonly UsageNoticeTarget[] = ['NOT_TARGET', 'TARGET'];
type Fields = { noticedOn?: string; method?: string; recipientCount?: string; summary?: string };

/** 사이트의 통지 경로(회원 메일 등)로 가는 보내기 화면의 주소 */
export const usageNoticeChannelPath = (path: string) =>
  `${USAGE_NOTICES_PATH}/${encodeURIComponent(path)}`;

/**
 * 개인정보 이용·제공 내역 통지 (`/privacy/usage-notices`, 최고관리자 전용, 개인정보 보호법 제20조의2, 시행령 제15조의3).
 *
 * 위에서부터 올해 알릴 의무가 있는지의 답(해마다, 기본값 없음)과 판단을 돕는 "이 사이트가 개인정보를 보관하는 사람"의 수, 앞선 답,
 * 정보주체에게 알리기(알릴 것·방법, 보내는 경로), 지난 통지 기록(직접 알린 것은 대화상자로 추가)을 둔다. 기준은 운영 주체 전체의 수라 사이트가 대신
 * 판단하지 않는다. 대부분의 작은 운영 주체는 첫 문단에서 해당하지 않는 것을 알 수 있다. 알리기 구역은 의무가 있다고 답했을 때만 펴 둔다.
 */
export function UsageNoticePage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useReviewApi();
  const form = useQuery({
    queryKey: apiKey(USAGE_NOTICE_FORM_URL),
    queryFn: ({ signal }) => api.usageNoticeForm(signal),
  });
  const settled = useFirstLoadsSettled(!form.isPending);
  if (form.isPending) return <WhenSettled settled={false} />;
  const data = form.data;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.review.usageNotice.title')}
        description={t('kasl.review.usageNotice.description')}
        descriptionBasis={lawBasis(
          'pipa',
          t('kasl.review.usageNotice.description.basis.article'),
          t('kasl.review.usageNotice.description.basis.summary'),
        )}
      />
      {isLoadFailed(form) || data === undefined ? (
        <ErrorState error={form.error} onRetry={() => void form.refetch()} />
      ) : (
        <>
          <TargetSection form={data} />
          <TellSection form={data} />
        </>
      )}
      <NoticeRecords />
    </WhenSettled>
  );
}

/** 이메일로 보낸 통지의 전송 결과. 다시 보냈으면 앞선 통지의 실패는 할 일이 아니다: 실패는 가장 최근에 이메일로 보낸 통지만 본다 */
function mailResults(rows: readonly Pick<UsageNoticeRecord, 'mail'>[]) {
  const mails = rows.flatMap((row) => (row.mail === null ? [] : [row.mail]));
  return {
    pending: mails.reduce((sum, mail) => sum + mail.pending, 0),
    failed: mails[0]?.failed ?? 0,
  };
}

/** 지난 통지 기록: 목록과 [통지 기록 추가]. 사이트가 보낸 통지는 보낼 때 자동으로 더해진다 */
function NoticeRecords() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const [adding, setAdding] = useState(false);
  const status = useActionStatus();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const records = useQuery({
    queryKey: apiKey(`${USAGE_NOTICES_URL}?page=1&size=${RECENT}`),
    queryFn: ({ signal }) => api.usageNotices(1, RECENT, signal),
  });
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  const { pending, failed } = mailResults(records.data?.items ?? []);
  return (
    <section aria-labelledby="kasl-usage-notice-records" className="mt-10 flex flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2
          id="kasl-usage-notice-records"
          ref={headingRef}
          tabIndex={-1}
          className="text-xl font-bold outline-none"
        >
          {t('kasl.review.usageNotice.records')}
        </h2>
        <Button
          onClick={() => {
            status.reset();
            setAdding(true);
          }}
        >
          {t('kasl.review.usageNotice.add')}
        </Button>
      </div>
      {/* 저장하면 초점이 위의 제목으로 온다. 결과를 그 아래에 보인다 */}
      <ActionStatus state={status.state} />
      {/* 불러오는 중이나 실패를 "기록 없음"으로 보이지 않는다: 통지를 하지 않은 것으로 읽고 다시 할 수 있다 */}
      {records.isError ? (
        <ErrorState
          title={t('kasl.review.records.failed', { name: t('kasl.review.usageNotice.records') })}
          error={records.error}
          onRetry={() => void records.refetch()}
        />
      ) : records.data === undefined ? (
        <LoadingState />
      ) : records.data.items.length === 0 ? (
        <p>{t('kasl.review.records.none')}</p>
      ) : (
        <DataTable
          caption={t('kasl.review.usageNotice.records')}
          summary={t('kasl.review.records.recent', { count: RECENT })}
          columns={[
            {
              id: 'on',
              nowrap: true,
              header: t('kasl.review.usageNotice.noticedOn'),
              rowHeader: true,
              cell: (row) => day(row.noticedOn),
            },
            {
              id: 'method',
              header: t('kasl.review.usageNotice.method'),
              cell: (row) =>
                row.channel === null
                  ? t(`kasl.review.usageNotice.method.${row.method}`)
                  : t('kasl.review.usageNotice.method.channel', {
                      method: t(`kasl.review.usageNotice.method.${row.method}`),
                    }),
            },
            {
              id: 'count',
              header: t('kasl.review.usageNotice.people'),
              // 사이트가 보낸 이메일은 대상의 수가 곧 전송된 수가 아니므로 전송 결과를 함께 보인다
              cell: (row) =>
                [
                  t('kasl.privacyIncidents.people', {
                    count: formatNumber(row.recipientCount, locale),
                  }),
                  ...(['pending', 'sent', 'failed'] as const)
                    .filter((state) => (row.mail?.[state] ?? 0) > 0)
                    .map((state) =>
                      t(`kasl.review.usageNotice.mail.${state}`, {
                        count: formatNumber(row.mail?.[state] ?? 0, locale),
                      }),
                    ),
                ].join(' · '),
            },
            {
              id: 'summary',
              header: t('kasl.review.usageNotice.summary'),
              cell: (row) => row.summary,
            },
            {
              id: 'recorder',
              header: t('kasl.review.training.column.recorder'),
              cell: (row) => `${row.recordedByName} (${row.recordedByRole})`,
            },
          ]}
          rows={records.data.items}
          getRowId={(row) => String(row.id)}
          getRowName={(row) => day(row.noticedOn)}
        />
      )}
      <MailPendingNotice
        pending={pending}
        refresh={async () =>
          mailResults((await records.refetch({ throwOnError: true })).data?.items ?? [])
        }
      >
        {t('kasl.review.usageNotice.mailPending', { count: formatNumber(pending, locale) })}
      </MailPendingNotice>
      {failed > 0 && (
        <div data-kasl-usage-notice-mail-failed={failed}>
          <Notice tone="warning">
            {t('kasl.review.usageNotice.mailFailed', { count: formatNumber(failed, locale) })}
          </Notice>
        </div>
      )}
      <ReviewRetentionNote />
      {adding && (
        <NoticeDialog
          onClose={() => {
            setAdding(false);
          }}
          onSaved={() => {
            setAdding(false);
            focusAfterRender(headingRef);
            status.succeed((time) => t('kasl.review.usageNotice.saved', { time }));
          }}
        />
      )}
    </section>
  );
}

/** 올해 알릴 의무가 있는지: 질문과 답 둘, 이 사이트가 개인정보를 보관하는 사람의 수, 앞선 답 */
function TargetSection({ form }: { form: UsageNoticeForm }) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  // 올해 저장한 답이 있으면 선택된 채로 보인다: 저장한 뒤에 선택이 풀리면 저장되지 않은 것으로 읽힌다
  const [target, setTarget] = useState<UsageNoticeTarget | ''>(form.currentTarget ?? '');
  const [errors, setErrors] = useFieldErrors<{ target?: string }>({ target });
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  const targetRef = useRef<HTMLInputElement>(null);
  // 숫자로 넣으면 자릿점이 붙는다
  const year = String(form.year);
  const answerText = (value: UsageNoticeTarget) => t(`kasl.review.usageNotice.target.${value}`);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (target === '') {
      setErrors({ target: t('kasl.review.usageNotice.target.required') });
      if (targetRef.current !== null) focusByCode(targetRef.current);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .saveUsageNoticeTarget({ forYear: form.year, target })
      .then(
        async () => {
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [USAGE_NOTICE_FORM_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          status.succeed((time) => t('kasl.review.usageNotice.target.saved', { time, year }));
        },
        (error: unknown) => {
          status.fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <section
      aria-labelledby="kasl-usage-notice-target"
      className="mb-10 flex flex-col gap-4"
      data-kasl-usage-notice-target=""
    >
      <h2 id="kasl-usage-notice-target" className="text-xl font-bold">
        {t('kasl.review.usageNotice.target.title', { year })}
      </h2>
      {form.internalPlanOmitted && (
        <p className="max-w-2xl" data-kasl-usage-notice-omitted="">
          {t('kasl.review.usageNotice.omitted')}
        </p>
      )}
      <SubjectCounts form={form} />
      <AdminForm onSubmit={submit}>
        <RadioGroupField
          label={t('kasl.review.usageNotice.target.question', { year: String(form.year - 1) })}
          subject={t('kasl.review.usageNotice.target.subject')}
          lead={t('kasl.review.usageNotice.target.lead', { year })}
          moreHelp={t('kasl.review.usageNotice.target.more')}
          basis={lawBasis(
            'pipaDecree',
            t('kasl.review.usageNotice.target.lead.basis.article'),
            t('kasl.review.usageNotice.target.lead.basis.summary'),
          )}
          name="usageNoticeTarget"
          required
          value={target}
          error={errors.target}
          inputRef={targetRef}
          onChange={(value) => {
            status.reset();
            setTarget(value as UsageNoticeTarget);
          }}
          options={TARGETS.map((value) => ({
            value,
            label: answerText(value),
            help: t(`kasl.review.usageNotice.target.${value}.help`, { year }),
          }))}
        />
        {form.currentTarget !== null && (
          <p data-kasl-usage-notice-current="">
            {t('kasl.review.usageNotice.target.current', {
              year,
              answer: answerText(form.currentTarget),
            })}
          </p>
        )}
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.review.usageNotice.target.save', { year })}
          </Button>
        </div>
        <ActionStatus state={status.state} />
      </AdminForm>
      {form.answers.length > 0 && (
        <DataTable
          caption={t('kasl.review.usageNotice.target.answers')}
          columns={[
            {
              id: 'year',
              nowrap: true,
              header: t('kasl.review.usageNotice.target.year'),
              rowHeader: true,
              cell: (row) => String(row.forYear),
            },
            {
              id: 'answer',
              header: t('kasl.review.usageNotice.target.answer'),
              cell: (row) => answerText(row.target),
            },
            {
              id: 'by',
              header: t('kasl.review.usageNotice.target.answeredBy'),
              cell: (row) => `${row.recordedByName} (${row.recordedByRole})`,
            },
            {
              id: 'at',
              nowrap: true,
              header: t('kasl.review.usageNotice.target.answeredAt'),
              cell: (row) => formatDate(row.recordedAt, locale),
            },
          ]}
          rows={form.answers}
          getRowId={(row) => String(row.id)}
          getRowName={(row) => String(row.forYear)}
        />
      )}
    </section>
  );
}

/** 이 사이트가 개인정보를 보관하는 사람: 종류마다의 수와 합계(최대). 관리자 계정은 세지 않는다 */
function SubjectCounts({ form }: { form: UsageNoticeForm }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  if (form.counts.length === 0) {
    return <p className="max-w-2xl">{t('kasl.review.usageNotice.counts.none')}</p>;
  }
  return (
    <div className="flex max-w-2xl flex-col gap-2" data-kasl-usage-notice-counts="">
      <table className="w-full border-collapse text-start">
        <caption className="mb-2 text-start font-bold">
          {t('kasl.review.usageNotice.counts.title')}
        </caption>
        <thead>
          <tr>
            <th scope="col" className="border-line border-b p-2 text-start">
              {t('kasl.review.usageNotice.counts.kind')}
            </th>
            <th scope="col" className="border-line border-b p-2 text-start">
              {t('kasl.review.usageNotice.counts.count')}
            </th>
          </tr>
        </thead>
        <tbody>
          {form.counts.map((kind) => (
            <tr key={kind.type}>
              <th scope="row" className="border-line border-b p-2 text-start font-normal">
                {kind.label}
              </th>
              <td className="border-line border-b p-2">
                {t(`kasl.review.usageNotice.counts.${kind.unit}`, {
                  count: formatNumber(kind.count, locale),
                })}
              </td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <th scope="row" className="p-2 text-start font-bold">
              {t('kasl.review.usageNotice.counts.total')}
            </th>
            <td className="p-2 font-bold">
              {t('kasl.review.usageNotice.counts.total.value', {
                count: formatNumber(form.countedTotal, locale),
              })}
            </td>
          </tr>
        </tfoot>
      </table>
      <p className="text-text-muted text-help">{t('kasl.review.usageNotice.counts.note')}</p>
    </div>
  );
}

/** 정보주체에게 알리기: 알릴 것·방법의 안내와 보내는 경로. 의무가 있다고 답했을 때만 펴 둔다 */
function TellSection({ form }: { form: UsageNoticeForm }) {
  const t = useKaslAdminT();
  const target = form.lastTarget === 'TARGET';
  return (
    <section aria-labelledby="kasl-usage-notice-tell" data-kasl-usage-notice="">
      <h2 id="kasl-usage-notice-tell" className="mb-2 text-xl font-bold">
        {t('kasl.review.usageNotice.tell.title')}
      </h2>
      {target ? (
        <TellBody form={form} />
      ) : (
        <>
          <p className="mb-3 max-w-2xl">{t('kasl.review.usageNotice.tell.notTarget')}</p>
          <details className="border-line rounded-card max-w-3xl border">
            <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2 font-medium">
              {t('kasl.review.usageNotice.tell.open')}
            </summary>
            <div className="px-4 pb-4">
              <TellBody form={form} />
            </div>
          </details>
        </>
      )}
    </section>
  );
}

function TellBody({ form }: { form: UsageNoticeForm }) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <>
      {/* 알릴 것·방법·알리지 않아도 되는 사람은 알릴 때 펴 보는 안내다 */}
      <details
        className="border-line rounded-card mb-4 max-w-2xl border"
        data-kasl-usage-notice-guide=""
      >
        <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2 font-medium">
          {t('kasl.review.usageNotice.guide.summary')}
        </summary>
        <ul className="max-w-2xl list-disc px-4 pb-4 pl-10">
          <li>
            <HelpParagraph
              subject={t('kasl.review.usageNotice.title')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.review.usageNotice.guide.items.basis.article'),
                t('kasl.review.usageNotice.guide.items.basis.summary'),
              )}
            >
              {t('kasl.review.usageNotice.guide.items')}
            </HelpParagraph>
          </li>
          <li>{t('kasl.review.usageNotice.guide.method')}</li>
          <li>{t('kasl.review.usageNotice.guide.excluded')}</li>
          <li>
            <HelpParagraph
              subject={t('kasl.review.usageNotice.title')}
              basis={lawBasis(
                'pipa',
                t('kasl.review.usageNotice.guide.noContact.basis.article'),
                t('kasl.review.usageNotice.guide.noContact.basis.summary'),
              )}
            >
              {t('kasl.review.usageNotice.guide.noContact')}
            </HelpParagraph>
          </li>
        </ul>
      </details>
      {form.channels.length === 0 ? (
        <Notice tone="info">
          <HelpParagraph
            subject={t('kasl.review.usageNotice.tell.title')}
            basis={lawBasis(
              'pipaDecree',
              t('kasl.review.usageNotice.tell.noChannel.basis.article'),
              t('kasl.review.usageNotice.tell.noChannel.basis.summary'),
            )}
          >
            {t('kasl.review.usageNotice.tell.noChannel')}
          </HelpParagraph>
        </Notice>
      ) : (
        form.lastTarget === 'TARGET' && (
          <p className="mb-6 flex flex-wrap gap-3">
            {form.channels.map((channel) => (
              <LinkButton key={channel.key} to={usageNoticeChannelPath(channel.path)}>
                {t('kasl.review.usageNotice.channel', { channel: channel.label })}
              </LinkButton>
            ))}
          </p>
        )
      )}
    </>
  );
}

/** 직접 한 통지의 기록을 추가하는 대화상자. 목록 화면이 저장한 결과를 알린다 */
function NoticeDialog({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const showFailure = useShowFailure();
  const formId = useId();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  const [today] = useState(() => isoDate(Date.now()));
  const [noticedOn, setNoticedOn] = useState(today);
  const [method, setMethod] = useState<UsageNoticeMethod | ''>('');
  const [recipientCount, setRecipientCount] = useState('');
  const [summary, setSummary] = useState('');
  const [errors, setErrors] = useFieldErrors<Fields>({
    noticedOn,
    method,
    recipientCount,
    summary,
  });
  const [busy, setBusy] = useState(false);
  const dateRef = useRef<HTMLInputElement>(null);
  const methodRef = useRef<HTMLInputElement>(null);
  const countRef = useRef<HTMLInputElement>(null);
  const summaryRef = useRef<HTMLTextAreaElement>(null);

  const show = (found: Fields) => {
    setErrors(found);
    const element =
      found.noticedOn !== undefined
        ? dateRef.current
        : found.method !== undefined
          ? methodRef.current
          : found.recipientCount !== undefined
            ? countRef.current
            : summaryRef.current;
    if (element !== null) focusByCode(element);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Fields = {};
    if (noticedOn === '') found.noticedOn = t('kasl.review.usageNotice.noticedOn.required');
    else if (noticedOn > today) {
      found.noticedOn = t('kasl.review.usageNotice.noticedOn.future');
    }
    if (method === '') found.method = t('kasl.review.usageNotice.method.required');
    if (!/^[0-9]{1,9}$/.test(recipientCount.trim())) {
      found.recipientCount = t('kasl.review.usageNotice.recipientCount.invalid');
    }
    if (summary.trim() === '') found.summary = t('kasl.review.usageNotice.summary.required');
    if (method === '' || Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .saveUsageNotice({
        noticedOn,
        method,
        recipientCount: Number(recipientCount.trim()),
        summary: summary.trim(),
      })
      .then(
        async () => {
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [USAGE_NOTICES_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          onSaved();
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<Fields>>(error);
          if (
            fields !== undefined &&
            (fields.noticedOn ?? fields.method ?? fields.recipientCount ?? fields.summary) !==
              undefined
          ) {
            show(fields);
            return;
          }
          showFailure(error);
        },
      )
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
      title={t('kasl.review.usageNotice.add.title')}
      description={t('kasl.review.usageNotice.manual.description')}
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
            {t('kasl.review.usageNotice.save')}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate className="flex flex-col gap-4" onSubmit={submit}>
        <TextField
          label={t('kasl.review.usageNotice.noticedOn')}
          help={t('kasl.review.usageNotice.noticedOn.help')}
          type="date"
          autoComplete="off"
          required
          max={today}
          value={noticedOn}
          error={errors.noticedOn}
          inputRef={dateRef}
          onChange={setNoticedOn}
        />
        <RadioGroupField
          label={t('kasl.review.usageNotice.method')}
          help={t('kasl.review.usageNotice.method.help')}
          basis={lawBasis(
            'pipaDecree',
            t('kasl.review.usageNotice.method.help.basis.article'),
            t('kasl.review.usageNotice.method.help.basis.summary'),
          )}
          name="usageNoticeMethod"
          required
          value={method}
          error={errors.method}
          inputRef={methodRef}
          onChange={(value) => {
            setMethod(value as UsageNoticeMethod);
          }}
          options={METHODS.map((value) => ({
            value,
            label: t(`kasl.review.usageNotice.method.${value}`),
          }))}
        />
        <NumberField
          label={t('kasl.review.usageNotice.recipientCount')}
          unit={t('kasl.unit.people')}
          maxDigits={9}
          help={t('kasl.review.usageNotice.recipientCount.help')}
          required
          value={recipientCount}
          error={errors.recipientCount}
          inputRef={countRef}
          onChange={setRecipientCount}
        />
        <TextAreaField
          label={t('kasl.review.usageNotice.summary')}
          help={t('kasl.review.usageNotice.summary.help')}
          moreHelp={t('kasl.review.usageNotice.summary.help.more')}
          required
          rows={4}
          maxLength={4000}
          value={summary}
          error={errors.summary}
          inputRef={summaryRef}
          onChange={setSummary}
        />
        <p>{t('kasl.review.training.recorder')}</p>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </form>
    </AdminDialog>
  );
}
