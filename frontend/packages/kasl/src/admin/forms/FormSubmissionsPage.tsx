import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import type { SyntheticEvent } from 'react';
import { useParams, useSearchParams } from 'react-router';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { FormListColumn, FormSubmissionSummary } from '../../api/types.ts';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, SelectField } from '../AdminForm.tsx';
import { ForbiddenPage } from '../auth/pages.tsx';
import { LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { PersonalDataNotice } from '../PersonalDataNotice.tsx';
import {
  BackLink,
  EmptyState,
  ErrorState,
  LoadingState,
  PageHeader,
  type ParentPage,
} from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  FORMS_PATH,
  FORMS_URL,
  SUBMISSION_STATUS,
  SUBMISSION_STATUSES,
  formPath,
  submissionPath,
  submissionsUrl,
  useFormsApi,
} from './forms-api.ts';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { keepSize, paginationOf, usePagingParams } from '../paging.ts';
import { useFilterDraft } from '../filter-draft.ts';

/** 상태 필터의 "전체" */
const ALL = '';

/**
 * 폼의 접수 목록 (`/forms/:key`). 최근에 받은 것부터 보인다.
 *
 * 목록에는 폼 정의가 고른 항목(문의 종류·제목 등, `asListColumn()`)만 보인다: 접수를 구분하는 데 필요한 항목만
 * 출력한다(안전성 확보조치 기준 제12조 ①). 이름·연락처·본문은 상세에서만 본다. 서버가 가린 값(개인정보로 보이는
 * 내용, 관리자가 가린 제목)은 "가린 제목 (까닭)"처럼 글로 알린다(색만으로 구분하지 않는다). 개인정보를 받는 폼이면
 * 이 목록을 본 것도 감사 로그에 남는다는 것을 화면에 알린다. 상태 필터는 고르기만 해서는 바뀌지 않고 [적용]을
 * 눌러야 바뀐다 (7.2.1).
 */
export function FormSubmissionsPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useFormsApi();
  const key = useParams()['key'] ?? '';
  const [params, setParams] = useSearchParams();
  const requested = params.get('status') ?? ALL;
  const status = (SUBMISSION_STATUSES as readonly string[]).includes(requested) ? requested : ALL;
  const paging = usePagingParams();
  const { draft: chosen, setDraft: setChosen, willApply } = useFilterDraft(status, status);

  const forms = useQuery({
    queryKey: apiKey(FORMS_URL),
    queryFn: ({ signal }) => api.forms(signal),
  });
  const form = forms.data?.find((candidate) => candidate.key === key);
  const list = useQuery({
    queryKey: apiKey(submissionsUrl(key, status, paging.page, paging.size)),
    queryFn: ({ signal }) => api.submissions(key, status, paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
  });

  const back: ParentPage = { to: FORMS_PATH, label: t('kasl.forms.title') };
  if (isApiError(list.error, 'forbidden')) return <ForbiddenPage />;
  if (isApiError(list.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.forms.notFound.title')}
          description={t('kasl.forms.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (list.isPending || forms.isPending) return <LoadingState />;
  // 폼 목록을 받지 못했으면 이름 자리에 내부 키만 보이지 않는다
  const unnamed = forms.data === undefined ? t('kasl.state.nameUnavailable', { key }) : key;
  const title = t('kasl.forms.submissions.heading', { form: form?.label ?? unnamed });
  if (isLoadFailed(list)) {
    return (
      <>
        <PageHeader title={title} parent={back} />
        <ErrorState onRetry={() => void list.refetch()} />
      </>
    );
  }
  const data = list.data;
  const name = (item: FormSubmissionSummary) => t('kasl.forms.submission.name', { id: item.id });
  const listColumns = form?.listColumns ?? [];

  const applyFilter = (event: SyntheticEvent) => {
    event.preventDefault();
    willApply(chosen);
    setParams({ ...(chosen === ALL ? {} : { status: chosen }), ...keepSize(params) });
  };

  return (
    <>
      <PageHeader
        title={title}
        description={
          form === undefined ? undefined : t('kasl.forms.retention', { retention: form.retention })
        }
        parent={back}
      />
      {form?.personalData === true && <PersonalDataNotice />}
      {listColumns.some((column) => column.type === 'TEXT') && (
        <p className="text-text-muted mb-4">{t('kasl.forms.list.note')}</p>
      )}
      <AdminForm role="search" className="mb-4" onSubmit={applyFilter}>
        <FilterBar>
          <SelectField
            label={t('kasl.forms.filter.label')}
            value={chosen}
            onChange={setChosen}
            options={[
              { value: ALL, label: t('kasl.forms.filter.all') },
              ...SUBMISSION_STATUSES.map((value) => ({
                value,
                label: t(SUBMISSION_STATUS[value].label),
              })),
            ]}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {data.totalItems === 0 ? (
        <EmptyState
          title={
            status === ALL
              ? t('kasl.forms.submissions.empty')
              : t('kasl.forms.submissions.emptyStatus')
          }
          description={status === ALL ? t('kasl.forms.submissions.empty.body') : undefined}
          action={
            status === ALL ? undefined : (
              <LinkButton to={formPath(key)}>{t('kasl.forms.filter.showAll')}</LinkButton>
            )
          }
        />
      ) : (
        <DataTable
          busy={list.isPlaceholderData}
          caption={t('kasl.forms.submissions.caption')}
          summary={t('kasl.forms.submissions.summary', { total: data.totalItems })}
          columns={[
            {
              id: 'id',
              header: t('kasl.forms.column.submission'),
              rowHeader: true,
              cell: (item) => <TextLink to={submissionPath(key, item.id)}>{name(item)}</TextLink>,
            },
            ...listColumns.map((column) => ({
              id: `list-${column.name}`,
              header: column.label,
              cell: (item: FormSubmissionSummary) => <ListValue item={item} column={column} />,
            })),
            {
              id: 'status',
              nowrap: true,
              align: 'center',
              header: t('kasl.forms.column.status'),
              cell: (item) => (
                <StatusBadge tone={SUBMISSION_STATUS[item.status].tone}>
                  {t(SUBMISSION_STATUS[item.status].label)}
                </StatusBadge>
              ),
            },
            {
              id: 'receivedAt',
              nowrap: true,
              header: t('kasl.forms.column.receivedAt'),
              cell: (item) => formatDateTime(item.receivedAt, locale),
            },
            {
              id: 'handledAt',
              nowrap: true,
              header: t('kasl.forms.column.handledAt'),
              cell: (item) =>
                item.handledAt === null
                  ? t('kasl.forms.notHandled')
                  : formatDateTime(item.handledAt, locale),
            },
            {
              id: 'purgeAt',
              nowrap: true,
              header: t('kasl.forms.column.purgeAt'),
              cell: (item) => formatDate(item.purgeAt, locale),
            },
          ]}
          rows={data.items}
          getRowId={(item) => String(item.id)}
          getRowName={name}
          pagination={paginationOf(paging, data)}
        />
      )}
    </>
  );
}

/**
 * 목록에 보이는 항목 값 하나. 가린 값은 까닭을 글로 알리고, 예/아니요 항목은 예·아니요로 읽는다.
 */
function ListValue({ item, column }: { item: FormSubmissionSummary; column: FormListColumn }) {
  const t = useKaslAdminT();
  const shown = item.listValues.find((value) => value.name === column.name);
  const hidden = shown?.hidden ?? null;
  if (hidden !== null) {
    return (
      <span className="text-text-muted" data-kasl-list-hidden={hidden}>
        {t(`kasl.forms.list.hidden.${hidden}`, { label: column.label })}
      </span>
    );
  }
  const value = shown?.value ?? null;
  if (value === null) return <span className="text-text-muted">{t('kasl.forms.value.empty')}</span>;
  if (column.type === 'CHECKBOX') {
    return <>{value === 'true' ? t('kasl.forms.value.yes') : t('kasl.forms.value.no')}</>;
  }
  return <span className="break-words">{value}</span>;
}
