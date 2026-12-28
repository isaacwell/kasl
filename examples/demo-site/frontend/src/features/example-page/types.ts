/*
 * 견본 페이지의 타입. 백엔드의 API 명세에서 만든 타입(`src/generated/site-api.ts`, `./kasl build`)에 이 기능에서 부르는
 * 이름을 붙인다.
 */
import type { components } from '../../generated/site-api.ts';

type Schemas = components['schemas'];

/** 관리자 화면에 넣는 값(언어판 하나). 아직 저장한 적이 없으면 빈 값과 `version: null`이다 */
export type ExamplePage = Schemas['ExamplePageAdminView'];
/** 저장 요청. `locale`이 없으면 기본 언어, 그 언어판을 처음 저장할 때는 `version`을 보내지 않는다 */
export type ExamplePageRequest = Schemas['ExamplePageRequest'];
/** 공개 화면의 값 */
export type ExamplePageView = Schemas['ExamplePageView'];
