import { kaslI18n } from '../i18n/messages/index.ts';
import type { PublicRoute } from '../routing/routes.ts';
import type { FormReplyPageProps } from './FormReply.tsx';
import { lazyPage } from './lazy-page.tsx';

/** 답변 보기 화면의 주소(언어 접두어 제외). 백엔드 `PublicForm.REPLY_PAGE`와 같은 글자다 */
export const FORM_REPLY_PATH = '/form-reply';

/**
 * 답변 보기의 공개 라우트(`/form-reply`). 내용이 코드에 있는 화면이라 첫 HTML은 빌드할 때 만든다(`prerender`).
 * 코어가 사이트의 공개 라우트에 늘 더한다(`createSitePublicApp`).
 */
export function createFormReplyRoutes(options: FormReplyPageProps): PublicRoute[] {
  const Page = lazyPage(async () => {
    const { FormReplyPage } = await import('./FormReply.tsx');
    return () => <FormReplyPage {...options} />;
  }, options.loading);
  return [
    {
      path: FORM_REPLY_PATH,
      page: Page,
      render: 'prerender',
      title: kaslI18n.text('kasl.formReply.title'),
      description: kaslI18n.text('kasl.formReply.description'),
      noindex: true,
    },
  ];
}
