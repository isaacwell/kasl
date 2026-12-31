import { useQuery } from '@tanstack/react-query';
import { useId } from 'react';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { apiKey } from '../../api/query.ts';
import { REPORT_REGISTRATION_URL, useReportsAdminApi } from './api.ts';
import { useReportsAdminT } from './messages/index.ts';

/**
 * 사이트 설정의 "신고 처리" 탭 맨 위 구역(읽기 전용): 불법촬영물 등 신고를 접수해도 자동으로 숨김 처리하지 않는 종류와 이유. 사이트의 코드가
 * 정한 것이라 변경하는 입력란이 없다. 그런 종류가 없으면 아무것도 그리지 않는다.
 */
export function AlertOnReceiptSection() {
  return useCan('reports:VIEW') ? <AlertOnReceiptTypes /> : null;
}

function AlertOnReceiptTypes() {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  const heading = useId();
  const registration = useQuery({
    queryKey: apiKey(REPORT_REGISTRATION_URL),
    queryFn: ({ signal }) => api.reportRegistration({ signal }),
  });
  const types = registration.data?.alertOnReceiptTypes ?? [];
  if (types.length === 0) return null;
  return (
    <section
      aria-labelledby={heading}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-alert-on-receipt=""
    >
      <h2 id={heading} className="text-lg font-bold">
        {t('kasl.reports.alertOnReceipt.settings.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.reports.alertOnReceipt.settings.body')}</p>
      {registration.data?.alertRecipients === false && (
        <Notice tone="warning">{t('kasl.reports.alertOnReceipt.settings.noRecipients')}</Notice>
      )}
      <ul className="flex flex-col gap-3">
        {types.map((each) => (
          <li key={each.type}>
            <strong>{each.name}</strong>
            <p>{t('kasl.reports.alertOnReceipt.reason', { reason: each.reason })}</p>
          </li>
        ))}
      </ul>
    </section>
  );
}
