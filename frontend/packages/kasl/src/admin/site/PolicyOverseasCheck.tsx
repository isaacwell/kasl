import { useId } from 'react';
import type { PolicyOverseasView } from '../../api/types.ts';
import { Table } from '../../ui/Table.tsx';
import { TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { policyQuestionsPath } from './site-api.ts';

/** 국외 이전의 첫 질문. 링크로 도우미를 열면 이 질문으로 간다 */
export const OVERSEAS_FIRST = 'overseas-backup';

/**
 * 처리방침을 시행하면 공개 양식이 방문자에게 안내할 국외 이전. 보이기만 하고 확인은 받지 않는다. 본문의 국외 이전 항목이 이와 같은지 서버가
 * 판정하지 못했을 때만 그 질문 안에 두어 비교하게 한다(`inQuestion`)
 */
export function PolicyOverseasCheck({
  overseas,
  documentId,
  inQuestion = false,
}: {
  overseas: PolicyOverseasView;
  documentId: number;
  inQuestion?: boolean;
}) {
  const t = useKaslAdminT();
  const headingId = useId();
  const { transfers, forms } = overseas;
  const body = (
    <>
      <p>
        {t(
          transfers.length === 0
            ? 'kasl.policy.enforce.overseas.none'
            : forms.length === 0
              ? 'kasl.policy.enforce.overseas.noForms'
              : 'kasl.policy.enforce.overseas.transfers',
        )}
      </p>
      {transfers.length > 0 && <Transfers transfers={transfers} />}
      {forms.length > 0 && (
        <ul className="list-disc pl-5">
          {forms.map((form) => (
            <li key={form.name} className="wrap-anywhere">
              {t(
                form.consent
                  ? 'kasl.policy.enforce.overseas.form.consent'
                  : 'kasl.policy.enforce.overseas.form.notice',
                { name: form.name },
              )}
            </li>
          ))}
        </ul>
      )}
      <p>
        <TextLink to={policyQuestionsPath('PRIVACY_POLICY', documentId, OVERSEAS_FIRST)}>
          {t('kasl.policy.enforce.overseas.link')}
        </TextLink>
      </p>
    </>
  );
  const data = { 'data-kasl-policy-overseas-check': transfers.length === 0 ? 'none' : 'transfers' };
  if (inQuestion) {
    return (
      <div className="flex flex-col gap-2" {...data}>
        {body}
      </div>
    );
  }
  return (
    <section aria-labelledby={headingId} className="mb-8 flex flex-col gap-2" {...data}>
      <h2 id={headingId} className="text-xl font-bold">
        {t('kasl.policy.enforce.overseas.title')}
      </h2>
      {body}
    </section>
  );
}

function Transfers({ transfers }: Pick<PolicyOverseasView, 'transfers'>) {
  const t = useKaslAdminT();
  return (
    <Table
      caption={t('kasl.policy.enforce.overseas.caption')}
      columns={[
        {
          key: 'use',
          header: t('kasl.policy.enforce.overseas.column.use'),
          cell: (row: PolicyOverseasView['transfers'][number]) =>
            t(`kasl.policy.enforce.overseas.use.${row.use as OverseasUse}`),
        },
        {
          key: 'recipient',
          header: t('kasl.policy.enforce.overseas.column.recipient'),
          cell: (row) => `${row.recipient} (${row.contact})`,
        },
        {
          key: 'country',
          header: t('kasl.policy.enforce.overseas.column.country'),
          cell: (row) => row.country,
        },
        {
          key: 'whenHow',
          header: t('kasl.policy.enforce.overseas.column.whenHow'),
          cell: (row) => row.whenHow,
        },
        {
          key: 'purpose',
          header: t('kasl.policy.enforce.overseas.column.purpose'),
          cell: (row) => row.purpose,
        },
        {
          key: 'retention',
          header: t('kasl.policy.enforce.overseas.column.retention'),
          cell: (row) => row.retention,
        },
      ]}
      rows={transfers}
      getRowKey={(_, index) => index}
    />
  );
}

/** 국외 이전의 용도(서버 `OverseasTransfer.Purpose`) */
type OverseasUse = 'backup' | 'records' | 'hosting' | 'relay' | 'mail' | 'other';
