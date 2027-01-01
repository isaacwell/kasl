import { kaslSuites } from '@isaacwell/kasl/testing';

// KASL 기본 테스트(빌드 결과, 공개 앱, 공개 주소가 백엔드와 같은지). 기능을 더해도 고치지 않는다: 백엔드 `PublicPageProvider`의 주소는
// `./kasl build`가 `src/generated/site-api.ts`에 적는다.
kaslSuites();
