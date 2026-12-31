import { useQuery } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, TextField } from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { paginationOf, usePagingState } from '../paging.ts';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { PersonalDataNotice } from '../PersonalDataNotice.tsx';
import { retentionHoldNewPathFor } from '../retention/retention-api.ts';
import {
  TRADE_RECORD_HOLD_TYPE,
  TRADE_RECORD_MIN_QUERY,
  tradeRecordUrl,
  tradeRecordsUrl,
  useTradeRecordsApi,
} from './trade-records-api.ts';

const DETAIL_ID = 'kasl-trade-record-detail';
const RELATED_ID = 'kasl-trade-record-related';

/**
 * 분리 보관한 거래 기록 (`/trade-records`, 최고관리자 전용 + 재인증, 물건이나 유료 서비스를 파는 사이트에만 있다).
 *
 * 탈퇴한 구매자와 가입하지 않은 구매자의 끝난 거래의 기록은 법이 정한 기간 동안 다른 정보와 따로 보관한다(전자상거래법 제6조, 개인정보 보호법 제21조 ③).
 *
 * - 찾는 말을 넣어야 보인다. 전체를 훑어보는 목록이 없다: 구매자 본인의 요청이나 분쟁의 대상인 기록만 연다.
 * - 찾는 말은 구매자의 이름이나 연락처라서 화면의 주소(`?q=`)에 두지 않는다: 브라우저의 방문 기록에 남지 않게.
 * - 수정과 삭제가 없다. 보존 기간이 지나면 시스템이 지우고, 분쟁으로 더 두어야 하면 법적 보류를 등록한다.
 */
export function TradeRecordsPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useTradeRecordsApi();
  const lawBasis = useLawBasis();
  const paging = usePagingState();
  const [draft, setDraft] = useState('');
  const [query, setQuery] = useState('');
  const [error, setError] = useState<string | undefined>(undefined);
  const [selected, setSelected] = useState<number | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const resultRef = useRef<HTMLHeadingElement>(null);
  const focusAfterRender = useFocusAfterRender();

  const records = useQuery({
    queryKey: apiKey(tradeRecordsUrl(query, paging.page, paging.size)),
    queryFn: ({ signal }) => api.search(query, paging.page, paging.size, signal),
    enabled: query !== '',
    ...REAUTH_QUERY,
  });

  const search = (event: SyntheticEvent) => {
    event.preventDefault();
    const next = draft.trim();
    if (next.length < TRADE_RECORD_MIN_QUERY) {
      setError(t('kasl.tradeRecords.search.tooShort', { min: TRADE_RECORD_MIN_QUERY }));
      if (inputRef.current !== null) focusByCode(inputRef.current);
      return;
    }
    setError(undefined);
    setSelected(null);
    paging.setPage(1);
    if (next === query) void records.refetch();
    else setQuery(next);
  };

  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  const data = records.data;
  return (
    <>
      <PageHeader
        title={t('kasl.tradeRecords.title')}
        description={t('kasl.tradeRecords.description')}
        descriptionBasis={lawBasis(
          'ecommerceAct',
          t('kasl.tradeRecords.description.basis.article'),
          t('kasl.tradeRecords.description.basis.summary'),
        )}
      />
      <PersonalDataNotice />

      <AdminForm role="search" className="mb-8" onSubmit={search}>
        <FilterBar>
          <TextField
            label={t('kasl.tradeRecords.search.label')}
            help={t('kasl.tradeRecords.search.help')}
            type="search"
            autoComplete="off"
            maxLength={100}
            value={draft}
            onChange={setDraft}
            inputRef={inputRef}
            error={error}
          />
          <FilterBarControls>
            <Button type="submit">{t('kasl.content.list.search')}</Button>
          </FilterBarControls>
        </FilterBar>
      </AdminForm>

      {query !== '' && (
        <section aria-labelledby="kasl-trade-record-result" className="mb-8">
          <h2
            id="kasl-trade-record-result"
            ref={resultRef}
            tabIndex={-1}
            className="mb-3 text-xl font-bold"
          >
            {t('kasl.tradeRecords.result.title')}
          </h2>
          {records.isPending && <LoadingState />}
          {isLoadFailed(records) && (
            <ErrorState
              description={
                isReauthRequired(records.error)
                  ? t('kasl.manage.reauthNeeded')
                  : describeAuthError(records.error, t)
              }
              onRetry={() => void records.refetch()}
            />
          )}
          {data !== undefined && (
            <DataTable
              caption={t('kasl.tradeRecords.list.caption')}
              summary={t('kasl.tradeRecords.list.summary', { total: data.totalItems })}
              empty={t('kasl.tradeRecords.list.empty')}
              columns={[
                {
                  id: 'reference',
                  header: t('kasl.tradeRecords.field.reference'),
                  rowHeader: true,
                  cell: (record) => record.reference,
                },
                {
                  id: 'name',
                  header: t('kasl.tradeRecords.field.name'),
                  cell: (record) => record.name ?? t('kasl.tradeRecords.noName'),
                },
                {
                  id: 'kinds',
                  header: t('kasl.tradeRecords.field.kinds'),
                  cell: (record) => record.kinds.join(', '),
                },
                {
                  id: 'completedOn',
                  nowrap: true,
                  header: t('kasl.tradeRecords.field.completedOn'),
                  cell: (record) => day(record.completedOn),
                },
                {
                  id: 'expiresOn',
                  nowrap: true,
                  header: t('kasl.tradeRecords.field.expiresOn'),
                  cell: (record) => day(record.expiresOn),
                },
              ]}
              rows={data.items}
              getRowId={(record) => String(record.id)}
              getRowName={(record) => record.reference}
              rowActions={(record) => [
                {
                  id: 'open',
                  label: t('kasl.tradeRecords.open'),
                  onSelect: () => {
                    setSelected(record.id);
                    // 내용은 목록 아래에 펼쳐진다. 제목으로 옮기지 않으면 열린 것을 화면 낭독기 사용자가 알 수 없다
                    focusAfterRender(() => document.getElementById(DETAIL_ID));
                  },
                },
              ]}
              pagination={paginationOf(paging, data)}
            />
          )}
        </section>
      )}

      {selected !== null && (
        <TradeRecordDetail
          key={selected}
          id={selected}
          day={day}
          onOpen={(id) => {
            setSelected(id);
            // 누른 단추가 있던 내용이 다른 기록의 내용으로 바뀐다
            focusAfterRender(() => document.getElementById(DETAIL_ID));
          }}
          onClose={() => {
            setSelected(null);
            // 누른 [닫기]가 사라진다. 초점이 문서 처음으로 떨어지지 않게 결과의 제목으로 옮긴다
            focusAfterRender(resultRef);
          }}
        />
      )}
    </>
  );
}

function TradeRecordDetail({
  id,
  day,
  onOpen,
  onClose,
}: {
  id: number;
  day: (value: string) => string;
  onOpen: (id: number) => void;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useTradeRecordsApi();
  const record = useQuery({
    queryKey: apiKey(tradeRecordUrl(id)),
    queryFn: ({ signal }) => api.open(id, signal),
    ...REAUTH_QUERY,
  });
  const data = record.data;
  const none = t('kasl.tradeRecords.notCollected');
  const rows: [string, string][] =
    data === undefined
      ? []
      : [
          [t('kasl.tradeRecords.field.reference'), data.reference],
          [t('kasl.tradeRecords.field.name'), data.name ?? none],
          [t('kasl.tradeRecords.field.email'), data.email ?? none],
          [t('kasl.tradeRecords.field.phone'), data.phone ?? none],
          [t('kasl.tradeRecords.field.address'), data.address ?? none],
          ...data.fields.map((field): [string, string] => [field.label, field.value]),
          [t('kasl.tradeRecords.field.completedOn'), day(data.completedOn)],
          [t('kasl.tradeRecords.field.separatedOn'), day(data.separatedOn)],
          [t('kasl.tradeRecords.field.bases'), data.bases.join('\n')],
          [t('kasl.tradeRecords.field.expiresOn'), day(data.expiresOn)],
        ];
  return (
    <section aria-labelledby={DETAIL_ID} className="border-line border-t pt-8">
      <h2 id={DETAIL_ID} tabIndex={-1} className="mb-3 text-xl font-bold">
        {t('kasl.tradeRecords.detail.title')}
      </h2>
      {record.isPending && <LoadingState />}
      {isLoadFailed(record) && (
        <ErrorState
          description={
            isReauthRequired(record.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(record.error, t)
          }
          onRetry={() => void record.refetch()}
        />
      )}
      {data !== undefined && (
        <>
          <div className="mb-4">
            <Notice tone="info">
              {data.held ? (
                t('kasl.tradeRecords.held')
              ) : (
                <>
                  {t('kasl.tradeRecords.expiry')}{' '}
                  <TextLink to={retentionHoldNewPathFor(TRADE_RECORD_HOLD_TYPE, id)}>
                    {t('kasl.tradeRecords.hold.link')}
                  </TextLink>
                </>
              )}
            </Notice>
          </div>
          <dl className="mb-6 flex flex-col gap-2">
            {rows.map(([label, value], index) => (
              <div key={`${label}-${String(index)}`}>
                <dt className="font-bold">{label}</dt>
                <dd className="break-words whitespace-pre-wrap">{value}</dd>
              </div>
            ))}
          </dl>
          {data.related.length > 0 && (
            <section aria-labelledby={RELATED_ID} className="mb-6">
              <h3 id={RELATED_ID} className="mb-2 text-lg font-bold">
                {t('kasl.tradeRecords.related.title')}
              </h3>
              <p className="mb-3">{t('kasl.tradeRecords.related.description')}</p>
              <ul className="flex flex-col items-start gap-2">
                {data.related.map((other) => (
                  <li key={other.id}>
                    <Button
                      onClick={() => {
                        onOpen(other.id);
                      }}
                    >
                      {t('kasl.tradeRecords.related.open', {
                        kinds: other.kinds.join(', '),
                        date: day(other.completedOn),
                      })}
                    </Button>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </>
      )}
      <Button onClick={onClose}>{t('kasl.tradeRecords.close')}</Button>
    </section>
  );
}
