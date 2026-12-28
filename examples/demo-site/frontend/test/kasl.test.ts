import { kaslSuites } from '@isaacwell/kasl/testing';

// KASL 기본 테스트(빌드 결과, 공개 앱). 사이트 기능의 백엔드 `PublicPageProvider`가 맡는 패턴을 적는다:
// `ExamplePostPublicPages`, `ExampleOrderedPublicPages`, `ExamplePagePublicPages`, 회원 글의 `MemberOnlyPages.of(…)`
kaslSuites({
  sitePatterns: [
    '/example-posts',
    '/example-posts/:id',
    '/example-posts/tags',
    '/example-posts/tags/:tag',
    '/example-ordered',
    '/example-page',
    '/member-posts',
    '/member-posts/new',
    '/member-posts/:id',
    '/member-posts/:id/edit',
  ],
});
