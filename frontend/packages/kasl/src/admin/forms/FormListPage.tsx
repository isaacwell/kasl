import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { apiKey } from '../../api/query.ts';
import { TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { EmptyState, ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { FORMS_URL, formPath, useFormsApi } from './forms-api.ts';

/**
 * 폼 접수 (`/forms`). 이 관리자가 조회 권한을 가진 공개 폼과 상태별 접수 수를 보인다.
 * 폼은 사이트의 코드가 정의하므로 여기서 만들거나 지우지 않는다. 이 목록에는 접수 내용이 없어 열람 기록이 남지 않는다.
 */
export function FormListPage() {
  const t = useKaslAdminT();
  const api = useFormsApi();
  const forms = useQuery({
    queryKey: apiKey(FORMS_URL),
    queryFn: ({ signal }) => api.forms(signal),
  });

  if (forms.isPending) return <LoadingState />;
  const header = (
    <PageHeader title={t('kasl.forms.title')} description={t('kasl.forms.description')} />
  );
  if (forms.isError) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void forms.refetch()} />
      </>
    );
  }
  return (
    <>
      {header}
      {forms.data.length === 0 ? (
        <EmptyState title={t('kasl.forms.empty')} description={t('kasl.forms.empty.body')} />
      ) : (
        <DataTable
          caption={t('kasl.forms.caption')}
          summary={t('kasl.forms.summary')}
          columns={[
            {
              id: 'label',
              header: t('kasl.forms.column.form'),
              rowHeader: true,
              cell: (form) => (
                <span className="flex flex-wrap items-center gap-2">
                  <TextLink to={formPath(form.key)}>{form.label}</TextLink>
                  {form.personalData && (
                    <StatusBadge tone="warning">{t('kasl.forms.personalData')}</StatusBadge>
                  )}
                  {form.preContract && <StatusBadge>{t('kasl.forms.preContract')}</StatusBadge>}
                </span>
              ),
            },
            {
              id: 'received',
              nowrap: true,
              align: 'end',
              header: t('kasl.forms.status.received'),
              cell: (form) => t('kasl.forms.count', { count: form.received }),
            },
            {
              id: 'inProgress',
              nowrap: true,
              align: 'end',
              header: t('kasl.forms.status.inProgress'),
              cell: (form) => t('kasl.forms.count', { count: form.inProgress }),
            },
            // "답변 완료"는 답변하는 폼(1:1 문의)이 하나라도 있을 때만 칸을 둔다
            ...(forms.data.some((form) => form.replyable)
              ? [
                  {
                    id: 'answered',
                    nowrap: true,
                    align: 'end' as const,
                    header: t('kasl.forms.status.answered'),
                    cell: (form: (typeof forms.data)[number]) =>
                      form.replyable
                        ? t('kasl.forms.count', { count: form.answered })
                        : t('kasl.forms.answered.none'),
                  },
                ]
              : []),
            {
              id: 'closed',
              nowrap: true,
              align: 'end',
              header: t('kasl.forms.status.closed'),
              cell: (form) => t('kasl.forms.count', { count: form.closed }),
            },
            {
              id: 'retention',
              nowrap: true,
              header: t('kasl.forms.column.retention'),
              cell: (form) => form.retention,
            },
          ]}
          rows={forms.data}
          getRowId={(form) => form.key}
          getRowName={(form) => form.label}
        />
      )}
    </>
  );
}
