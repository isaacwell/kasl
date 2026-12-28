import { useKaslAdminT } from '../messages/index.ts';
import { type ReactNode, useId } from 'react';
import type { InstantString } from '../../api/types.ts';
import type { RenderedHtml } from '../../api/rendered-html.ts';
import { BodyHtml } from '../../site/BodyHtml.tsx';
import { formatDate, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { PageHeading } from '../../routing/RouterShell.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { Status } from '../StatusBadge.tsx';
import { useFormatBytes } from '../upload/parts.tsx';
import { toKnownStatus } from './list.tsx';
import type { PublishStatus } from './types.ts';

const STATUS_NOTE = {
  DRAFT: 'kasl.content.preview.note.draft',
  SCHEDULED: 'kasl.content.preview.note.scheduled',
  PUBLISHED: 'kasl.content.preview.note.published',
  HIDDEN: 'kasl.content.preview.note.hidden',
} as const satisfies Record<PublishStatus, string>;

export interface PreviewFrameProps {
  /** 편집 화면의 경로(관리자 주소 아래). [편집 화면으로 돌아가기] 링크가 간다 */
  editTo: string;
  /** 지금의 공개 상태. 주면 띠에 상태와 "방문자에게 보이는지"를 글로 적는다 */
  status?: PublishStatus | undefined;
  /** [새로 고침]: 미리보기 데이터를 다시 받는다(만료된 이미지·첨부 주소를 새로 받는다). 없으면 버튼을 그리지 않는다 */
  onRefresh?: (() => void) | undefined;
  /**
   * 미리보기 내용. 사이트의 공개 상세 화면 부품을 넣는다. 공개 화면 부품이 없으면 `PreviewContent`를 쓴다.
   * 내용이 페이지 제목(`<h1>`, `PageHeading`)을 갖춰야 한다.
   */
  children: ReactNode;
}

/**
 * 관리자 화면 안의 미리보기 틀 (`docs/recipes/admin-screen.md` "미리보기").
 *
 * - 화면 위에 "미리보기"임을 **글자로** 알리는 띠를 둔다. 지금 상태(임시·예약·공개·숨김)와, 이미지·첨부의 주소가
 *   서명된 임시 주소라 시간이 지나면 만료된다는 안내, 편집 화면으로 돌아가는 링크가 있다.
 * - 띠는 이름이 있는 구역(`region`)이고 내용은 그 뒤에 온다. 내용의 제목 구조(`h1` → 본문의 `h2`…)는 공개 화면과 같다.
 *
 * 데이터는 기능이 `GET /api/admin/<기능>/{id}/preview`에서 받아 넘긴다(공개 상세와 같은 모양).
 */
export function PreviewFrame({ editTo, status, onRefresh, children }: PreviewFrameProps) {
  const t = useKaslAdminT();
  const labelId = useId();
  return (
    <>
      <section
        aria-labelledby={labelId}
        className="border-info bg-info-surface rounded-card mb-6 flex flex-col gap-2 border p-3"
        data-kasl-preview-banner=""
      >
        <p className="flex flex-wrap items-center gap-2">
          <strong id={labelId} className="text-lg">
            {t('kasl.content.preview.label')}
          </strong>
          {status !== undefined && <Status status={toKnownStatus(status)} />}
        </p>
        <p>
          {t('kasl.content.preview.body')}
          {status !== undefined && ` ${t(STATUS_NOTE[status])}`}
        </p>
        <p className="text-text-muted">{t('kasl.content.preview.expiry')}</p>
        <div className="flex flex-wrap gap-2">
          <LinkButton to={editTo} size="sm">
            {t('kasl.content.preview.back')}
          </LinkButton>
          {onRefresh !== undefined && (
            <Button size="sm" onClick={onRefresh}>
              {t('kasl.content.preview.refresh')}
            </Button>
          )}
        </div>
      </section>
      <div data-kasl-preview-content="">{children}</div>
    </>
  );
}

/** 미리보기 응답의 첨부 문서 (`PublicDocument`). 미리보기에서는 `url`이 서명된 임시 주소다 */
export interface PreviewDocument {
  name: string;
  url: string;
  sizeBytes: number;
  contentType: string;
}

export interface PreviewContentProps {
  title: string;
  /** 본문의 출력본 (미리보기 응답의 `renderedHtml`) */
  renderedHtml: RenderedHtml;
  /** 게시 시각. 아직 공개한 적이 없으면 null */
  publishedAt?: InstantString | null | undefined;
  attachments?: readonly PreviewDocument[];
  /** 글의 언어가 관리자 화면의 언어와 다를 때 (WCAG 3.1.2) */
  lang?: string;
}

/**
 * 미리보기의 기본 내용: 제목, 게시일, 본문, 첨부 파일.
 * 사이트에 공개 상세 화면 부품이 없을 때 쓴다. 있으면 그 부품을 `PreviewFrame` 안에 넣는다.
 */
export function PreviewContent({
  title,
  renderedHtml,
  publishedAt,
  attachments = [],
  lang,
}: PreviewContentProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const formatBytes = useFormatBytes();
  const attachmentsId = useId();
  return (
    <article lang={lang} className="flex flex-col gap-4">
      <header className="border-line flex flex-col gap-1 border-b pb-4">
        <PageHeading className="text-2xl font-bold">{title}</PageHeading>
        {publishedAt !== null && publishedAt !== undefined && (
          <p className="text-text-muted">
            <time dateTime={isoDate(publishedAt)}>{formatDate(publishedAt, locale)}</time>
          </p>
        )}
      </header>
      <BodyHtml html={renderedHtml} />
      {attachments.length > 0 && (
        <section aria-labelledby={attachmentsId} className="border-line border-t pt-4">
          <h2 id={attachmentsId} className="mb-2 text-lg font-bold">
            {t('kasl.content.preview.attachments')}
          </h2>
          <ul className="flex flex-col gap-1">
            {attachments.map((attachment) => (
              <li key={attachment.url}>
                <a href={attachment.url} className="text-link underline" download={attachment.name}>
                  {attachment.name}
                </a>
                <span className="text-text-muted">{` (${formatBytes(attachment.sizeBytes)})`}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </article>
  );
}
