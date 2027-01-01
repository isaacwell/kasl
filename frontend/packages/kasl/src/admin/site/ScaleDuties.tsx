import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { ScaleDuty, ScaleDutyStatus, ScaleDutyView } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, RadioGroupField } from '../AdminForm.tsx';
import { Button, TextLink } from '../Button.tsx';
import { Notice } from '../Notice.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { OFFICIAL_SITES } from '../official-sites.ts';
import { ErrorState } from '../parts.tsx';
import { useFieldErrors } from '../privacy/field-errors.ts';
import {
  REVIEW_ALERTS_URL,
  SCALE_DUTIES_URL,
  USAGE_NOTICES_PATH,
  useReviewApi,
} from '../review/review-api.ts';
import { MsitReportPlace } from './MsitReportPlace.tsx';
import { ReviewRetentionNote } from './ReviewRetentionSection.tsx';

const STATUSES: readonly ScaleDutyStatus[] = ['DONE', 'NOT_YET'];
/** 의무마다 문구의 키 */
const DUTY_KEY = { DAMAGE_GUARANTEE: 'damageGuarantee', CISO: 'ciso' } as const satisfies Record<
  ScaleDuty,
  string
>;

/** 규모가 커지거나 업종에 해당하면 생기는 의무와 근거 법령. 이용·제공 내역 통지만 기록하는 화면이 있다 */
const SCALE_GUIDES = [
  { key: 'usageNotice', law: 'pipaDecree' },
  { key: 'dpo', law: 'pipa' },
  { key: 'transfer', law: 'pipa' },
  { key: 'networkBlock', law: 'safetyStandard' },
  { key: 'youth', law: 'networkAct' },
  { key: 'isms', law: 'networkAct' },
  { key: 'termsNotice', law: 'electronicFinanceAct' },
] as const;

/**
 * 의무를 이행한 기록: 질문 5·6(손해배상책임 보장, 정보보호 최고책임자)이 대상일 때만 그 의무를 했는지 묻는다.
 * 내부 관리계획의 이행 점검과 다른 조문의 의무이고, 내부 관리계획을 생략한 기관도 대상일 수 있어 이 화면에 둔다.
 * 의무마다 따로 저장한다: 하나를 마친 날 다른 하나까지 다시 답하지 않게 한다. 대상인 의무가 없으면 구역을 보이지 않는다.
 */
export function ScaleDutyRecords() {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const duties = useQuery({
    queryKey: apiKey(SCALE_DUTIES_URL),
    queryFn: ({ signal }) => api.scaleDuties(signal),
  });
  if (duties.isPending) return null;
  if (!isLoadFailed(duties) && duties.data.length === 0) return null;
  return (
    <section
      aria-labelledby="kasl-legal-duties"
      className="mt-10 flex max-w-3xl flex-col gap-4"
      data-kasl-scale-duties=""
    >
      <h2 id="kasl-legal-duties" className="text-xl font-bold">
        {t('kasl.legal.duty.title')}
      </h2>
      {isLoadFailed(duties) ? (
        <ErrorState
          description={t('kasl.legal.duty.failed')}
          onRetry={() => void duties.refetch()}
        />
      ) : (
        <>
          <p>{t('kasl.legal.duty.lead')}</p>
          <ReviewRetentionNote />
          {duties.data.map((view) => (
            <DutyForm key={view.duty} view={view} />
          ))}
        </>
      )}
    </section>
  );
}

function DutyForm({ view }: { view: ScaleDutyView }) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  const [answer, setAnswer] = useState<ScaleDutyStatus | ''>('');
  const [errors, setErrors] = useFieldErrors<{ status?: string }>({ status: answer });
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  const inputRef = useRef<HTMLInputElement>(null);
  const key = DUTY_KEY[view.duty];
  const answerText = (value: ScaleDutyStatus) => t(`kasl.legal.duty.${key}.${value}`);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (answer === '') {
      setErrors({ status: t(`kasl.legal.duty.${key}.required`) });
      if (inputRef.current !== null) focusByCode(inputRef.current);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .saveScaleDuty({ duty: view.duty, status: answer })
      .then(
        async () => {
          setAnswer('');
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [SCALE_DUTIES_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          status.succeed((time) =>
            t('kasl.legal.duty.saved', { time, answer: answerText(answer) }),
          );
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
    <AdminForm
      className="border-line rounded-card border p-4"
      onSubmit={submit}
      data-kasl-scale-duty={key}
    >
      <RadioGroupField
        label={t(`kasl.legal.duty.${key}`)}
        help={t(`kasl.legal.duty.${key}.help`)}
        moreHelp={t(`kasl.legal.duty.${key}.help.more`)}
        basis={lawBasis(
          key === 'ciso' ? 'networkAct' : 'pipa',
          t(`kasl.legal.duty.${key}.help.basis.article`),
          t(`kasl.legal.duty.${key}.help.basis.summary`),
        )}
        name={`scale-duty-${key}`}
        required
        value={answer}
        error={errors.status}
        inputRef={inputRef}
        onChange={(value) => {
          status.reset();
          setAnswer(value as ScaleDutyStatus);
        }}
        options={STATUSES.map((value) => ({
          value,
          label: answerText(value),
          help: t(`kasl.legal.duty.${key}.${value}.help`),
        }))}
      />
      {key === 'ciso' && answer === 'NOT_YET' && (
        <p>
          <MsitReportPlace duty="ciso" />
        </p>
      )}
      {answer === 'NOT_YET' && <NotTargetGuide duty={key} />}
      <p data-kasl-scale-duty-last="">
        {view.last === null
          ? t('kasl.legal.duty.last.none')
          : t('kasl.legal.duty.last', {
              date: formatDate(view.last.recordedAt, locale),
              status: answerText(view.last.status),
              name: view.last.recordedByName,
            })}
      </p>
      <div>
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {t(`kasl.legal.duty.save.${key}`)}
        </Button>
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}

/**
 * "아직 하지 않음"을 고르면 보이는 안내: 대상이 아니라고 판단했을 때 할 일. 질문의 답은 사이트의 구성 파일에 있어
 * 관리자가 바꿀 수 없으므로, 무엇을 확인하고 무엇을 남기고 누구에게 무엇을 요청하는지 화면에서 알린다.
 */
function NotTargetGuide({ duty }: { duty: (typeof DUTY_KEY)[ScaleDuty] }) {
  const t = useKaslAdminT();
  return (
    <Notice tone="info" title={t('kasl.legal.duty.notTarget.title')}>
      <ol className="flex list-decimal flex-col gap-1 ps-6">
        <li>{t(`kasl.legal.duty.${duty}.notTarget.check`)}</li>
        <li>{t(`kasl.legal.duty.${duty}.notTarget.record`)}</li>
        <li>{t(`kasl.legal.duty.${duty}.notTarget.request`)}</li>
        <li>{t('kasl.legal.duty.notTarget.after')}</li>
      </ol>
    </Notice>
  );
}

/**
 * 규모가 커지면 더 생기는 의무: 이용·제공 내역 통지, 보호책임자의 지정 절차와 신고, 개인정보 전송 요구, 인터넷망 차단,
 * 청소년 보호 책임자, ISMS 인증, 약관을 변경할 때 직접 알려야 하는 업종. 통지 밖의 것은 이 사이트가 기록하지 않으므로 입력란·기록·알림 없이 접는 안내만 둔다.
 * 공공시스템운영기관은 지원하지 않으므로 적지 않는다.
 */
export function ScaleDutiesGuide() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <details
      className="border-line rounded-card mt-10 max-w-3xl border p-4"
      data-kasl-scale-guide=""
    >
      <summary className="cursor-pointer font-bold">{t('kasl.legal.scale.title')}</summary>
      <div className="mt-3 flex flex-col gap-4">
        <p>{t('kasl.legal.scale.lead')}</p>
        {SCALE_GUIDES.map(({ key, law }) => (
          <section key={key} aria-labelledby={`kasl-legal-scale-${key}`}>
            <h3 id={`kasl-legal-scale-${key}`} className="font-bold">
              {t(`kasl.legal.scale.${key}.title`)}
            </h3>
            <HelpParagraph
              subject={t(`kasl.legal.scale.${key}.title`)}
              moreHelp={t(`kasl.legal.scale.${key}.body.more`)}
              basis={lawBasis(
                law,
                t(`kasl.legal.scale.${key}.body.basis.article`),
                t(`kasl.legal.scale.${key}.body.basis.summary`),
              )}
              after={
                key === 'dpo' ? (
                  <TextLink href={OFFICIAL_SITES.privacyPortal} newWindow>
                    {t('kasl.legal.scale.dpo.place.link')}
                  </TextLink>
                ) : key === 'usageNotice' ? (
                  <TextLink to={USAGE_NOTICES_PATH}>
                    {t('kasl.legal.scale.usageNotice.link')}
                  </TextLink>
                ) : undefined
              }
            >
              {t(`kasl.legal.scale.${key}.body`)}
            </HelpParagraph>
          </section>
        ))}
      </div>
    </details>
  );
}
