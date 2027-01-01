import { isApiError } from '../api/errors.ts';
import {
  Pagination,
  formatDate,
  formatBytes,
  isoDate,
  useKaslT,
  useLocale,
} from '../headless/index.ts';
import { type ReactNode, useId } from 'react';
import { Link } from 'react-router';
import { useSiteUiT } from './messages/index.ts';
import { buttonClass as uiButtonClass } from '../ui/Button.tsx';
import { controlClass } from '../ui/form.tsx';
import { PAGINATION_ARROWS, PAGINATION_CLASS_NAMES } from '../ui/pagination.tsx';
import type { RenderedHtml } from '../api/rendered-html.ts';
import { BodyHtml } from '../site/BodyHtml.tsx';
import { useInSiteMenu } from '../site/context.tsx';
import { PageHeading, useLocalePath, usePageTitle } from '../routing/RouterShell.tsx';
import { pageNavState } from '../routing/page-nav.ts';

/*
 * 공개 화면의 기본 부품 (`@isaacwell/kasl/site-ui`). 사이트의 기능 화면과 고정 페이지가 가져다 쓴다.
 * 모양을 바꾸는 순서: ① 토큰 값(`src/ui/tokens.css`에 바꿀 변수만) → ② 규칙 더하기(`src/ui/site.css`) →
 * ③ 부품 꺼내기(`./kasl site customize parts --copy`). 동작(키보드, 화면 낭독기, 페이지 이동의 제목·초점)은
 * 코어의 headless 부품이 맡으므로 바꾸지 않는다.
 */

/*
 * 누르는 요소와 입력란의 공통 모양. 관리자 화면과 같은 원천(`@isaacwell/kasl/ui`)에서 만든다:
 * 복사본을 두지 않아 관리자 부품의 모양이 바뀌면 공개 화면도 같이 바뀐다(`test/site-ui-classes.test.ts`가 같은 값인지 본다).
 * 버튼은 40px 높이의 평평한 모양(그림자 없음)에 테두리 2px, 굵기 semibold이고, 쓸 수 없으면 `aria-disabled`로 초점을 남긴 채
 * 글자 4.5:1의 모양(`DISABLED_CLASS`)이 된다. 주·위험 버튼은 채움 토큰이고 Windows 대비 테마에서는 채우지 않는다(`kasl-button-fill`).
 * 입력란은 채움 + 아래 선(`kasl-control`)이라 초점·오류·마우스·쓸 수 없는 모양과 "선명하게"·Windows 대비 테마의 모양을
 * `controls.css`가 맡는다. 높이 40px로 버튼과 한 줄에 나란히 놓인다.
 */
/** 주 버튼(한 화면의 주된 동작 하나) */
export const primaryButtonClass = uiButtonClass('primary');
/** 보조 버튼 */
export const subtleButtonClass = uiButtonClass('secondary');
/** 위험 버튼(되돌릴 수 없는 동작). 다른 버튼과 떨어뜨려 놓는다 */
export const dangerButtonClass = uiButtonClass('danger');
/** 한 줄·여러 줄 입력란 */
export const inputClass = controlClass;
/** 글 안의 링크: 색만으로 구분하지 않도록 밑줄을 긋는다 (5.4.1). 마우스를 올리면 밑줄이 굵어진다 */
export const linkClass = 'text-link underline decoration-1 underline-offset-4 hover:decoration-2';
/**
 * 문장 속이 아니라 홀로 놓인 링크("목록으로", 첨부 파일 이름). 글 줄보다 낮아지지 않게 24px 이상의 상자로 둔다 (KWCAG 6.1.3).
 * 줄이 바뀌는 긴 글과 안에 든 언어 표시(`lang`)의 띄어쓰기가 그대로 남도록 `inline-flex`가 아니라 `inline-block`이다.
 */
export const standaloneLinkClass = `${linkClass} inline-block min-h-6`;
/** 태그 링크(둥근 칩). 글의 태그 목록(`TagList`)과 사이트의 태그 모아 보기 화면이 함께 쓴다 */
export const tagLinkClass =
  'border-line bg-surface-raised text-link hover:border-line-strong inline-flex min-h-8 items-center rounded-full border px-3.5 underline-offset-4 transition-colors hover:underline';

export interface PageTitleProps {
  children: ReactNode;
  /** 제목 아래의 한두 줄 설명 */
  lead?: ReactNode;
}

/**
 * 페이지 제목. 페이지마다 하나만 그린다(`<h1>`). 화면 안에서 이동하면 코어가 여기로 초점을 옮겨 새 제목을 읽힌다.
 * 본문이 그려질 때만 그린다: 불러오는 중에는 `Loading`을 쓴다.
 */
export function PageTitle({ children, lead }: PageTitleProps) {
  return (
    <header className="mb-8 flex flex-col gap-3">
      <PageHeading className="text-3xl leading-tight font-extrabold tracking-tight text-balance md:text-4xl">
        {children}
      </PageHeading>
      {lead !== undefined && <p className="text-text-muted max-w-prose text-lg">{lead}</p>}
    </header>
  );
}

/**
 * 불러오는 중. 화면 낭독기에는 `role="status"`로 알린다. 곧 사라지는 요소라 초점을 주지 않는다.
 * 자리를 미리 잡아(최소 높이) 내용이 그려질 때 푸터가 크게 밀리지 않게 한다.
 */
export function Loading() {
  const t = useKaslT();
  return (
    <p role="status" className="text-text-muted min-h-96">
      {t('kasl.state.loading')}
    </p>
  );
}

export interface LoadFailedProps {
  onRetry: () => void;
}

/** 불러오지 못했을 때. 제목(`<h1>`)을 갖추고 다시 시도할 수 있게 한다 */
export function LoadFailed({ onRetry }: LoadFailedProps) {
  const t = useKaslT();
  return (
    <div className="flex flex-col items-start gap-4">
      <PageTitle lead={t('kasl.state.errorBody')}>{t('kasl.state.errorTitle')}</PageTitle>
      <button type="button" className={subtleButtonClass} onClick={onRetry}>
        {t('kasl.state.retry')}
      </button>
    </div>
  );
}

/**
 * 없는 주소·없는 글의 화면. 서버의 404 첫 HTML과 같은 문구다(`kasl.web.not-found.*`). 메뉴에 있는데 아직 만들지 않은 페이지이면
 * 제목부터 "준비 중"이라고 알린다. 서버의 첫 HTML도 같다(빌드가 메뉴의 주소를 넘긴다). 상태 코드는 404 그대로라 검색에 걸리지 않는다
 */
export function NotFoundPage() {
  const t = useSiteUiT();
  const to = useLocalePath();
  const pending = useInSiteMenu();
  const title = t(pending ? 'kasl.shell.notFound.pendingTitle' : 'kasl.shell.notFound.title');
  usePageTitle(pending ? title : null);
  return (
    <div className="flex flex-col items-start gap-4" data-kasl-not-found={pending ? 'pending' : ''}>
      <PageTitle lead={t(pending ? 'kasl.shell.notFound.pending' : 'kasl.shell.notFound.body')}>
        {title}
      </PageTitle>
      <Link to={to('/')} className={linkClass}>
        {t('kasl.shell.notFound.home')}
      </Link>
    </div>
  );
}

/** 공개 API가 404로 답했는지(없는 글, 공개가 아닌 글, 그 언어판이 없는 글) */
export function isNotFound(error: unknown): boolean {
  return isApiError(error, 'not-found');
}

export interface DateTextProps {
  value: string;
}

/** 날짜. 한국 시간 기준이고 `<time datetime>`으로 기계가 읽을 값을 함께 준다 */
export function DateText({ value }: DateTextProps) {
  const locale = useLocale();
  return <time dateTime={isoDate(value)}>{formatDate(value, locale)}</time>;
}

export interface ProseProps {
  /** 서버가 낸 본문 출력본 (`renderedHtml`). 없으면 아무것도 그리지 않는다 */
  html: RenderedHtml | null | undefined;
}

/** 에디터로 쓴 본문. 읽기 좋은 폭으로 제한한다. 모양은 코어의 `body.css`가 준다 */
export function Prose({ html }: ProseProps) {
  return <BodyHtml html={html} className="max-w-prose" />;
}

/** 공개 응답의 첨부 문서 (`PublicDocument`) */
export interface AttachmentItem {
  name: string;
  url: string;
  sizeBytes: number;
}

export interface AttachmentListProps {
  items: readonly AttachmentItem[];
}

/** 첨부 파일 목록. 제목이 있는 영역이고 파일마다 이름과 크기를 글자로 보인다. 없으면 그리지 않는다 */
export function AttachmentList({ items }: AttachmentListProps) {
  const t = useSiteUiT();
  const locale = useLocale();
  const headingId = useId();
  if (items.length === 0) return null;
  return (
    <section aria-labelledby={headingId} className="mt-10">
      <h2 id={headingId} className="mb-3 text-xl font-bold">
        {t('kasl.shell.attachments.title')}
      </h2>
      <ul className="border-line divide-line rounded-card bg-surface flex flex-col divide-y border">
        {items.map((item) => (
          <li key={item.url} className="px-4 py-3">
            <a href={item.url} download={item.name} className={standaloneLinkClass}>
              {item.name}
            </a>
            <span className="text-text-muted">{` (${formatBytes(item.sizeBytes, locale)})`}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}

export interface TagListProps {
  /** 글의 태그(붙인 순서). 비었으면 아무것도 그리지 않는다 */
  tags: readonly string[];
  /** 그 태그의 태그별 목록 주소(언어 접두어 포함). 태그는 `encodeURIComponent`로 넣는다 */
  hrefOf: (tag: string) => string;
}

/**
 * 글의 태그 목록. 보이는 이름 "태그"가 목록의 이름이 되고(`aria-labelledby`), 태그마다 태그별 목록으로 가는 링크다.
 * 화면 낭독기는 "태그, 목록 3개 항목"처럼 읽는다. `#`을 붙여 보이지 않는다("샵"으로 읽힌다).
 */
export function TagList({ tags, hrefOf }: TagListProps) {
  const t = useSiteUiT();
  const labelId = useId();
  if (tags.length === 0) return null;
  return (
    <div className="mt-6 flex flex-wrap items-baseline gap-x-3 gap-y-2" data-kasl-tags="">
      <span id={labelId} className="font-bold">
        {t('kasl.shell.tags.label')}
      </span>
      <ul aria-labelledby={labelId} className="flex flex-wrap gap-2">
        {tags.map((tag) => (
          <li key={tag}>
            <Link to={hrefOf(tag)} className={tagLinkClass}>
              {tag}
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}

export interface PageNavProps {
  page: number;
  pageCount: number;
  /** 그 쪽의 주소. 쪽마다 주소와 제목이 달라야 한다 (KWCAG 6.4.2) */
  hrefOf: (page: number) => string;
  /**
   * 목록이 시작하는 요소("총 35건" 줄이나 목록)의 `id`. 쪽을 옮기면 그 자리로 스크롤과 초점을 옮긴다. 없으면 페이지의 제목으로 옮긴다:
   * 제목과 목록 사이에 검색처럼 긴 내용이 있거나 목록이 화면의 일부이면 준다
   */
  listId?: string;
}

/**
 * 쪽 이동. 관리자 목록 표의 쪽 이동과 같은 모양이다(`PAGINATION_CLASS_NAMES`): 32px 칸, 지금 쪽은 대표 색 채움 + 굵기
 * (Windows 대비 테마에서는 Highlight), 이전·다음은 화살표 아이콘과 이름("이전 쪽")이다.
 */
export function PageNav({ page, pageCount, hrefOf, listId }: PageNavProps) {
  return (
    <Pagination
      page={page}
      pageCount={pageCount}
      getHref={hrefOf}
      renderLink={(props) => (
        <Link
          to={props.href}
          state={pageNavState(listId)}
          aria-label={props['aria-label']}
          aria-current={props['aria-current']}
          className={props.className}
        >
          {props.children}
        </Link>
      )}
      {...PAGINATION_ARROWS}
      classNames={{ ...PAGINATION_CLASS_NAMES, nav: 'mt-8' }}
    />
  );
}
