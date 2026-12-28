import { kaslSuites } from '@isaacwell/kasl/testing';

// KASL 기본 테스트(빌드 결과, 공개 앱). 기능을 더하면 백엔드 `PublicPageProvider`가 맡는 패턴을 적는다:
// kaslSuites({ sitePatterns: ['/notices', '/notices/:id'] });
kaslSuites();
