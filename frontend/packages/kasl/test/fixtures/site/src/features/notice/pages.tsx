import { apiQuery } from '@isaacwell/kasl/api';
import { formatDate, isoDate, useLocale, useT } from '@isaacwell/kasl/headless';
import { PageHeading, useLocalePath } from '@isaacwell/kasl/site';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { i18n } from '../../i18n.ts';

export interface Notice {
  id: number;
  title: string;
  publishedAt: string;
}

export const noticeApi = {
  list: () => '/api/public/notices',
  detail: (id: string | undefined) => `/api/public/notices/${id ?? ''}`,
};

export function NoticeListPage() {
  const t = useT(i18n);
  const to = useLocalePath();
  const { data } = useQuery(apiQuery<Notice[]>(noticeApi.list()));
  if (data === undefined) return <p role="status">{t('notice.loading')}</p>;
  return (
    <>
      <PageHeading>{t('notice.title')}</PageHeading>
      <p aria-live="polite">{t('notice.count', { count: data.length })}</p>
      <ul>
        {data.map((notice) => (
          <li key={notice.id}>
            <Link to={to(`/notices/${notice.id}`)}>{notice.title}</Link>
          </li>
        ))}
      </ul>
    </>
  );
}

export function NoticeDetailPage() {
  const t = useT(i18n);
  const locale = useLocale();
  const { id } = useParams();
  const { data } = useQuery(apiQuery<Notice>(noticeApi.detail(id)));
  if (data === undefined) return <p role="status">{t('notice.loading')}</p>;
  return (
    <article>
      <PageHeading>{data.title}</PageHeading>
      <time dateTime={isoDate(data.publishedAt)}>{formatDate(data.publishedAt, locale)}</time>
    </article>
  );
}
