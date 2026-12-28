import { useKaslT, useLocale, useT } from '@isaacwell/kasl/headless';
import { i18n } from '../../i18n.ts';
import { AttachmentList, DateText, PageTitle, Prose } from '@isaacwell/kasl/site-ui';
import { ExamplePostEvent } from './ExamplePostEvent.tsx';
import type { ExamplePostView } from './types.ts';

export interface ExamplePostArticleProps {
  post: ExamplePostView;
}

/**
 * 견본 게시물의 상세 내용: 제목, 게시일과 조회수, 행사 날짜와 장소, 본문, 첨부 파일.
 * 공개 상세 화면과 관리자 미리보기가 **같은 부품**을 쓴다. 그래서 데이터를 스스로 부르지 않고 값으로 받는다:
 * 공개 화면은 공개 API의 응답을, 미리보기는 미리보기 API의 응답(같은 모양, 서명된 임시 주소)을 넘긴다.
 */
export function ExamplePostArticle({ post }: ExamplePostArticleProps) {
  const t = useT(i18n);
  const kaslT = useKaslT();
  const locale = useLocale();
  return (
    // 글의 언어가 화면의 언어와 다르면 알린다(미리보기에서 다른 언어의 글을 볼 때, WCAG 3.1.2)
    <article lang={post.locale === locale ? undefined : post.locale}>
      <PageTitle
        lead={
          <>
            {post.publishedAt === null ? (
              t('site.example-post.public.unpublished')
            ) : (
              <>
                {t('site.example-post.public.publishedAt')} <DateText value={post.publishedAt} />
              </>
            )}
            <span className="ms-3">
              {t('site.example-post.public.views', { count: post.views })}
            </span>
          </>
        }
      >
        {post.title}
      </PageTitle>
      <ExamplePostEvent post={post} className="mb-6" />
      {/* AI 번역 글은 늘, 작성 보조 글은 사이트가 켰을 때만 서버가 값을 싣는다 (`docs/recipes/post.md` "AI 도움 표시와 번역 만들기") */}
      {post.aiAssist !== null && (
        <p className="text-text-muted mb-6" lang={locale} data-kasl-ai-assist={post.aiAssist}>
          {kaslT(`kasl.aiAssist.public.${post.aiAssist}`)}
        </p>
      )}
      <Prose html={post.renderedHtml} />
      <AttachmentList items={post.attachments} />
    </article>
  );
}
