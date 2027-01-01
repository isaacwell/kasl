import { describe, expect, it } from 'vitest';
import { ai } from '../src/ai/site.tsx';
import { board } from '../src/board/site.ts';
import { comment } from '../src/comment/site.tsx';
import { commerce } from '../src/commerce/site.tsx';
import type { SiteConfig } from '../src/config/site-config.ts';
import { member } from '../src/member/site.tsx';
import { moderation } from '../src/moderation/site.ts';
import { routeManifest } from '../src/prerender/index.tsx';
import { defineSite } from '../src/site/define.ts';
import { createSitePublicApp } from '../src/site/public.tsx';

/*
 * 코어와 선택 모듈이 더하는 고정 페이지를 검색에 내놓을지. 고정 페이지는 적지 않으면 sitemap에 들어가므로, 새 화면을 더하면
 * 이 테스트가 실패한다: 방문자가 검색해서 찾을 내용이면 SEARCHABLE에, 로그인·메일 링크 전용 화면이면 라우트에
 * `noindex: true`를 적고 EXCLUDED에 더한다.
 */

const SEARCHABLE = ['/', '/privacy-request', '/site-map'];

const EXCLUDED = [
  '/comment-delete',
  '/comment-email-remove',
  '/comment-notice-off',
  '/comment-post-notice-off',
  '/form-reply',
  '/member/invite',
  '/member/login',
  '/member/me',
  '/member/reset-password',
  '/member/signup',
  '/member/usage-notice',
];

const config: SiteConfig = {
  i18n: { defaultLocale: 'ko', locales: ['ko'] },
  theme: { dark: 'off' },
  imageSlots: {},
};

describe('고정 페이지의 검색 노출', () => {
  it('코어와 모든 선택 모듈의 고정 페이지는 검색에 내놓을지 정해져 있다', () => {
    const app = createSitePublicApp(
      defineSite({
        name: '사이트',
        modules: [
          board(),
          moderation(),
          member({ guardianNotice: { siteName: '사이트', contact: 'privacy@example.org' } }),
          comment(),
          commerce(),
          ai(),
        ],
      }),
      { config },
    );
    const fixed = routeManifest(app).filter((route) => route.render === 'prerender');
    const patterns = (noindex: boolean) =>
      fixed
        .filter((route) => route.noindex === noindex)
        .map((route) => route.pattern)
        .sort();

    expect(patterns(false)).toEqual(SEARCHABLE);
    expect(patterns(true)).toEqual(EXCLUDED);
  });
});
