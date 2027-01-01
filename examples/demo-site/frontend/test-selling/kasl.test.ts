import { kaslSuites } from '@isaacwell/kasl/testing';

// 판매하는 사이트로 빌드한 데모(`npm run build:selling`)를 KASL 기본 테스트로 확인한다: 상점과 주문·결제의 공개 주소가 백엔드와 같은지,
// 주문·결제 모듈의 화면이 묶음에 있는지, 처음 받는 스크립트가 상한 안인지. 판매하는 빌드로 정하는 것은 `vitest.selling.config.ts`다
kaslSuites();
