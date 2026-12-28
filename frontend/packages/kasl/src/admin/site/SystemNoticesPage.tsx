import { useQuery } from '@tanstack/react-query';
import {
  type ReactNode,
  type SyntheticEvent,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { NavigationType, useLocation, useNavigationType } from 'react-router';
import { apiKey } from '../../api/query.ts';
import type { NoticeData, NoticeText, ThirdPartyNotices } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { Pagination } from '../../headless/Pagination.tsx';
import { Button, LinkButton, TextLink } from '../../ui/Button.tsx';
import { PAGINATION_ARROWS, PAGINATION_CLASS_NAMES } from '../../ui/pagination.tsx';
import { AdminForm, SelectField, TextField } from '../AdminForm.tsx';
import { ListSearchForm } from '../content/list.tsx';
import { DataTable } from '../DataTable.tsx';
import { useFilterDraft } from '../filter-draft.ts';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { useManageAction } from '../manage/actions.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { usePagingState } from '../paging.ts';
import { AdminTabs, ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { pageOf } from '../review/paged-rows.ts';
import { saveBlob } from '../review/review-api.ts';
import { TAB_PARAM, tabPath, useTabParam } from '../tab-param.ts';
import {
  BROWSER_NOTICES_FILE_URL,
  SYSTEM_INFO_PATH,
  SYSTEM_NOTICE_DATA_URL,
  SYSTEM_NOTICES_PATH,
  useSiteApi,
} from './site-api.ts';

type T = ReturnType<typeof useKaslAdminT>;
type NoticeComponent = ThirdPartyNotices['components'][number];
type NoticeDataSource = ThirdPartyNotices['dataSources'][number];

/** 화면의 탭 (`?tab=`) */
const TAB = { server: 'server', browser: 'browser', data: 'data', texts: 'texts' } as const;

/** 라이선스 원문 탭에서 펼쳐 보일 원문의 id를 담는 주소 쿼리. 표의 원문 링크가 붙인다 */
const TEXT_PARAM = 'text';

/** 원문 하나의 자리(`<details>`의 id) */
const textAnchor = (id: string) => `kasl-notice-text-${id}`;

/** 원문 하나를 펼쳐 보이는 주소 */
const textPath = (id: string) =>
  `${tabPath(SYSTEM_NOTICES_PATH, TAB.texts)}&${TEXT_PARAM}=${encodeURIComponent(id)}`;

const KIND_ORDER = (kind: string) => (kind === 'NOTICE' ? 1 : kind === 'other' ? 2 : 0);

/** 라이선스 종류의 이름: SPDX 식별자는 그대로, NOTICE와 모름은 문구로 */
function kindLabel(kind: string, t: T): string {
  if (kind === 'NOTICE') return t('kasl.notices.kind.notice');
  if (kind === 'other') return t('kasl.notices.kind.other');
  return kind;
}

/** 검색어가 이름에 들어 있는지(대소문자를 가리지 않는다) */
const matches = (name: string, q: string) => name.toLowerCase().includes(q.toLowerCase());

/** 서버와 화면의 원문을 합친다. 같은 글(같은 id)은 하나로 두고 쓰는 구성 요소를 모은다 */
function mergeTexts(parts: readonly (ThirdPartyNotices | null)[]): NoticeText[] {
  const byId = new Map<string, NoticeText>();
  for (const part of parts) {
    for (const text of part?.texts ?? []) {
      const found = byId.get(text.id);
      byId.set(
        text.id,
        found === undefined
          ? text
          : { ...found, owners: [...new Set([...found.owners, ...text.owners])] },
      );
    }
  }
  return [...byId.values()];
}

/**
 * 오픈소스 고지 (`/system-info/notices`, 최고관리자). 빌드가 평문 고지 파일과 같은 원본에서 쓴 구조(JSON)를
 * 탭으로 나누어 그린다: 서버 구성 요소, 브라우저 구성 요소, 데이터 출처, 라이선스 원문. 있는 것만 탭이 된다.
 * 법적 고지의 원본인 평문 파일은 탭 위에서 내려받는다(서버는 관리자 API, 브라우저는 공개 주소 `/assets/licenses.txt`).
 *
 * 표의 원문 링크는 주소(`?tab=texts&text=<id>`)로 간다: 라이선스 원문 탭을 열어 그 원문을 펼치고 초점을 옮긴다. 뒤로 가기는
 * 누른 링크로 돌아온다(표의 검색어와 쪽은 탭이 감춰져도 남는다).
 */
export function SystemNoticesPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const notices = useQuery({
    queryKey: apiKey(SYSTEM_NOTICE_DATA_URL),
    queryFn: ({ signal }) => api.systemNoticeData(signal),
  });

  return (
    <>
      <PageHeader
        title={t('kasl.systemInfo.notices')}
        description={t('kasl.systemInfo.noticesDescription')}
        parent={{ label: t('kasl.systemInfo.title'), to: SYSTEM_INFO_PATH }}
      />
      {notices.isPending ? (
        <LoadingState />
      ) : notices.isError ? (
        <ErrorState onRetry={() => void notices.refetch()} />
      ) : (
        <NoticesBody data={notices.data} />
      )}
    </>
  );
}

function NoticesBody({ data }: { data: NoticeData }) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const { busy, run } = useManageAction();
  const tabParam = useTabParam();
  const { server, browser } = data;
  const dataSources = [...(server?.dataSources ?? []), ...(browser?.dataSources ?? [])];
  const texts = useMemo(() => mergeTexts([server, browser]), [server, browser]);
  const kindOf = new Map(texts.map((text) => [text.id, text.kind]));

  const downloadServer = () => {
    run(async () => {
      const file = await api.systemNotices();
      const name = file.filename ?? 'THIRD-PARTY-NOTICES.txt';
      saveBlob(file.blob, name);
      return t('kasl.notices.downloaded', { name });
    });
  };

  const textLinks = (ids: readonly string[]) => (
    <TextLinks ids={ids} kindOf={(id) => kindOf.get(id) ?? 'other'} />
  );

  const tabs = [
    ...(server === null
      ? []
      : [
          {
            id: TAB.server,
            label: t('kasl.notices.server'),
            panel: (
              <ComponentTable
                caption={t('kasl.notices.server')}
                summary={t('kasl.notices.serverSummary', { count: server.components.length })}
                components={server.components}
                textLinks={textLinks}
              />
            ),
          },
        ]),
    ...(browser === null
      ? []
      : [
          {
            id: TAB.browser,
            label: t('kasl.notices.browser'),
            panel: (
              <ComponentTable
                caption={t('kasl.notices.browser')}
                summary={t('kasl.notices.browserSummary', { count: browser.components.length })}
                components={browser.components}
                textLinks={textLinks}
              />
            ),
          },
        ]),
    ...(dataSources.length === 0
      ? []
      : [
          {
            id: TAB.data,
            label: t('kasl.notices.dataSources'),
            panel: <DataSources sources={dataSources} textLinks={textLinks} />,
          },
        ]),
    ...(texts.length === 0
      ? []
      : [
          {
            id: TAB.texts,
            label: t('kasl.notices.texts'),
            panel: <LicenseTexts texts={texts} />,
          },
        ]),
  ];
  const selected = tabParam.selected(tabs.map((tab) => tab.id));

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-col gap-3">
        <p>{t('kasl.notices.files')}</p>
        <div className="flex flex-wrap gap-2">
          {server !== null && (
            <Button onClick={downloadServer} aria-disabled={busy ? true : undefined}>
              {t('kasl.notices.downloadServer')}
            </Button>
          )}
          {browser !== null && (
            <LinkButton href={BROWSER_NOTICES_FILE_URL} download="licenses.txt">
              {t('kasl.notices.downloadBrowser')}
            </LinkButton>
          )}
        </div>
        {server === null && <p className="text-text-muted">{t('kasl.notices.missingServer')}</p>}
        {browser === null && <p className="text-text-muted">{t('kasl.notices.missingBrowser')}</p>}
      </div>
      {selected !== undefined && (
        <AdminTabs
          label={t('kasl.notices.tabs')}
          value={selected}
          onChange={tabParam.select}
          items={tabs}
        />
      )}
    </div>
  );
}

/** 원문으로 가는 링크들. 뒤로 가기로 돌아오면 누른 링크가 다시 초점을 받는다 */
function TextLinks({ ids, kindOf }: { ids: readonly string[]; kindOf: (id: string) => string }) {
  const t = useKaslAdminT();
  if (ids.length === 0) {
    return <span className="text-text-muted">{t('kasl.notices.noText')}</span>;
  }
  // 링크는 24px 높이(min-h-6)이고 줄이 바뀌어도 위아래가 떨어져 누르기 쉽다 (WCAG 2.5.8)
  return (
    <span className="flex flex-wrap gap-x-3 gap-y-1">
      {ids.map((id) => (
        <TextLink key={id} to={textPath(id)} data-kasl-notice-link={id}>
          {t('kasl.notices.textLink', { kind: kindLabel(kindOf(id), t) })}
        </TextLink>
      ))}
    </span>
  );
}

/** 오픈소스 표 하나: 이름 검색과 쪽 이동. 한 화면에 표가 여럿이라 검색어와 쪽은 주소가 아니라 화면 상태로 쥔다 */
function ComponentTable({
  caption,
  summary,
  components,
  textLinks,
}: {
  caption: string;
  summary: string;
  components: readonly NoticeComponent[];
  textLinks: (ids: readonly string[]) => ReactNode;
}) {
  const t = useKaslAdminT();
  const [q, setQ] = useState('');
  const paging = usePagingState();
  const found = components.filter((component) => matches(component.name, q));
  return (
    <>
      <ListSearchForm
        label={t('kasl.notices.search')}
        q={q}
        onSearch={(next) => {
          setQ(next.trim());
          paging.setPage(1);
        }}
      />
      <DataTable
        caption={caption}
        summary={q === '' ? summary : t('kasl.notices.found', { q, count: found.length })}
        columns={[
          {
            id: 'name',
            header: t('kasl.notices.column.name'),
            rowHeader: true,
            cell: (row: NoticeComponent) => <span className="wrap-anywhere">{row.name}</span>,
          },
          {
            id: 'version',
            header: t('kasl.notices.column.version'),
            nowrap: true,
            cell: (row: NoticeComponent) => row.version,
          },
          {
            id: 'license',
            header: t('kasl.notices.column.license'),
            cell: (row: NoticeComponent) => row.license,
          },
          {
            id: 'text',
            header: t('kasl.notices.column.text'),
            cell: (row: NoticeComponent) => textLinks(row.texts),
          },
        ]}
        {...pageOf(paging, found)}
        getRowId={(row) => `${row.name}@${row.version}`}
        getRowName={(row) => row.name}
        empty={t('kasl.notices.emptySearch', { q })}
      />
    </>
  );
}

function DataSources({
  sources,
  textLinks,
}: {
  sources: readonly NoticeDataSource[];
  textLinks: (ids: readonly string[]) => ReactNode;
}) {
  const t = useKaslAdminT();
  return (
    <div className="flex flex-col gap-4">
      <p className="text-text-muted">{t('kasl.notices.dataSourcesSummary')}</p>
      {sources.map((source) => (
        <article
          key={`${source.provider}/${source.name}`}
          className="border-line rounded-card flex flex-col gap-3 border p-4"
        >
          <h2 className="text-lg font-bold">{source.name}</h2>
          <dl className="flex flex-col gap-3">
            <div className="flex flex-col gap-1">
              <dt className="text-text-muted text-sm">{t('kasl.notices.provider')}</dt>
              <dd className="wrap-anywhere">{source.provider}</dd>
            </div>
            {source.description !== '' && (
              <div className="flex flex-col gap-1">
                <dt className="text-text-muted text-sm">{t('kasl.notices.details')}</dt>
                <dd className="wrap-anywhere whitespace-pre-line">{source.description}</dd>
              </div>
            )}
            <div className="flex flex-col gap-1">
              <dt className="text-text-muted text-sm">{t('kasl.notices.column.text')}</dt>
              <dd>{textLinks(source.texts)}</dd>
            </div>
          </dl>
        </article>
      ))}
    </div>
  );
}

interface TextFilter {
  /** 라이선스 종류. 빈 글이면 모든 종류 */
  kind: string;
  q: string;
}

const NO_FILTER: TextFilter = { kind: '', q: '' };
const filterKey = (filter: TextFilter) => `${filter.kind}\n${filter.q}`;

/**
 * 라이선스 원문. 종류와 오픈소스 이름으로 거르고 스무 개씩 접어 보인다. 주소가 원문 하나를 가리키면(`?text=`) 그 종류만 거르고
 * 그 원문이 있는 쪽을 열어 펼친 뒤 초점을 준다.
 */
function LicenseTexts({ texts }: { texts: readonly NoticeText[] }) {
  const t = useKaslAdminT();
  const location = useLocation();
  const navigationType = useNavigationType();
  const listRef = useRef<HTMLDivElement>(null);
  const kindName = (kind: string) => kindLabel(kind, t);
  const kinds = [...new Set(texts.map((text) => text.kind))].sort(
    (a, b) => KIND_ORDER(a) - KIND_ORDER(b) || a.localeCompare(b),
  );
  const [filter, setFilter] = useState(NO_FILTER);
  const paging = usePagingState();
  const { draft, setDraft, willApply } = useFilterDraft(filter, filterKey(filter));

  const params = new URLSearchParams(location.search);
  const target =
    params.get(TAB_PARAM) === TAB.texts
      ? texts.find((text) => text.id === params.get(TEXT_PARAM))
      : undefined;
  const sorted = kinds.flatMap((kind) => texts.filter((text) => text.kind === kind));
  const shownBy = ({ kind, q }: TextFilter) =>
    sorted.filter(
      (text) =>
        (kind === '' || text.kind === kind) &&
        (q === '' || text.owners.some((owner) => matches(owner, q))),
    );

  // 원문을 가리키는 주소로 올 때마다(이동마다 key가 다르다) 거르기를 그 원문의 종류로, 쪽을 그 원문이 있는 쪽으로 바꾼다
  const [arrived, setArrived] = useState<string | null>(null);
  if (target !== undefined && arrived !== location.key) {
    const next = { kind: target.kind, q: '' };
    setArrived(location.key);
    setFilter(next);
    paging.setPage(Math.floor(shownBy(next).indexOf(target) / paging.size) + 1);
  }
  const targetId = target?.id;
  const lastTarget = useRef<string | null>(null);
  useLayoutEffect(() => {
    if (targetId !== undefined) {
      lastTarget.current = targetId;
      const details = document.getElementById(textAnchor(targetId));
      if (!(details instanceof HTMLDetailsElement)) return;
      details.open = true;
      const summary = details.querySelector('summary');
      if (summary !== null) focusByCode(summary);
      return;
    }
    const left = lastTarget.current;
    lastTarget.current = null;
    if (left === null || navigationType !== NavigationType.Pop) return;
    // 뒤로 가기로 표에 돌아왔다: 떠난 원문의 링크 가운데 보이는 첫 링크. 스크롤은 라우터의 감싸개가 되돌린다
    const link = [
      ...document.querySelectorAll<HTMLElement>(`[data-kasl-notice-link="${CSS.escape(left)}"]`),
    ].find((element) => element.closest('[hidden]') === null);
    if (link !== undefined) focusByCode(link, { preventScroll: true });
    // 이동마다 한 번만 한다. key가 이동을 대표한다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.key]);

  const found = shownBy(filter);
  const { rows, pagination } = pageOf(paging, found);
  const groups = kinds
    .map((kind) => ({
      kind,
      count: found.filter((text) => text.kind === kind).length,
      texts: rows.filter((text) => text.kind === kind),
    }))
    .filter((group) => group.texts.length > 0);

  const setAll = (open: boolean) => {
    for (const details of listRef.current?.querySelectorAll('details') ?? []) details.open = open;
  };

  return (
    <div className="flex flex-col gap-4">
      <p className="text-text-muted">{t('kasl.notices.textsSummary')}</p>
      <AdminForm
        role="search"
        onSubmit={(event: SyntheticEvent) => {
          event.preventDefault();
          const next = { kind: draft.kind, q: draft.q.trim() };
          willApply(filterKey(next));
          setFilter(next);
          paging.setPage(1);
          announce(t('kasl.notices.textsFound', { count: shownBy(next).length }));
        }}
      >
        <FilterBar>
          <SelectField
            label={t('kasl.notices.kind.label')}
            value={draft.kind}
            onChange={(kind) => {
              setDraft((current) => ({ ...current, kind }));
            }}
            options={[
              { value: '', label: t('kasl.notices.kind.all') },
              ...kinds.map((kind) => ({
                value: kind,
                label: t('kasl.notices.kindCount', {
                  kind: kindName(kind),
                  count: texts.filter((text) => text.kind === kind).length,
                }),
              })),
            ]}
          />
          <TextField
            label={t('kasl.notices.search')}
            type="search"
            autoComplete="off"
            value={draft.q}
            onChange={(q) => {
              setDraft((current) => ({ ...current, q }));
            }}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {found.length === 0 ? (
        <p>{t('kasl.notices.emptyTexts')}</p>
      ) : (
        <>
          <div className="flex flex-wrap items-center gap-2">
            <p className="text-text-muted me-auto">
              {t('kasl.notices.textsFound', { count: found.length })}
            </p>
            <Button
              size="sm"
              onClick={() => {
                setAll(true);
              }}
            >
              {t('kasl.notices.expandAll')}
            </Button>
            <Button
              size="sm"
              onClick={() => {
                setAll(false);
              }}
            >
              {t('kasl.notices.collapseAll')}
            </Button>
          </div>
          <div ref={listRef} className="flex flex-col gap-6">
            {groups.map((group) => (
              <div key={group.kind} className="flex flex-col gap-2">
                <h2 className="text-lg font-bold">
                  {t('kasl.notices.kindCount', { kind: kindName(group.kind), count: group.count })}
                </h2>
                {group.texts.map((text) => (
                  <LicenseText key={text.id} text={text} />
                ))}
              </div>
            ))}
          </div>
          {pagination.pageCount > 1 && (
            <Pagination
              page={pagination.page}
              pageCount={pagination.pageCount}
              onPageChange={(next) => {
                paging.setPage(next);
                announce(t('kasl.table.pageChanged', { page: next }));
              }}
              {...PAGINATION_ARROWS}
              classNames={{ ...PAGINATION_CLASS_NAMES, nav: 'flex justify-center' }}
            />
          )}
        </>
      )}
    </div>
  );
}

/** 원문 하나. 접힌 줄에는 이 원문이 적용되는 오픈소스를 보인다 */
function LicenseText({ text }: { text: NoticeText }) {
  const t = useKaslAdminT();
  return (
    <details id={textAnchor(text.id)} className="border-line rounded-card border">
      <summary className="hover:kasl-overlay-fill min-h-10 cursor-pointer px-4 py-2 wrap-anywhere">
        {text.owners.length > 1
          ? t('kasl.notices.ownerMore', {
              owner: text.owners[0] ?? '',
              count: text.owners.length - 1,
            })
          : (text.owners[0] ?? '')}
      </summary>
      <div className="border-line flex flex-col gap-3 border-t p-4">
        <div>
          <p className="text-text-muted text-sm">
            {t('kasl.notices.owners', { count: text.owners.length })}
          </p>
          <ul className="list-disc ps-6 text-sm">
            {text.owners.map((owner) => (
              <li key={owner} className="wrap-anywhere">
                {owner}
              </li>
            ))}
          </ul>
        </div>
        {/* 긴 줄은 접어 가로 스크롤이 생기지 않게 한다(스크롤 영역이 아니라 키보드 초점이 필요 없다) */}
        <pre className="text-sm wrap-anywhere whitespace-pre-wrap">{text.text}</pre>
      </div>
    </details>
  );
}
