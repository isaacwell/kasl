/*
 * 견본 정렬 항목의 타입. 백엔드의 API 명세에서 만든 타입(`src/generated/site-api.ts`, `./kasl build`)에 이 기능에서 부르는
 * 이름을 붙인다.
 */
import type { components } from '../../generated/site-api.ts';

type Schemas = components['schemas'];

/** 관리자 화면의 항목(목록과 편집 화면에 넣는 값) */
export type ExampleOrderedItem = Schemas['ExampleOrderedAdminItem'];
/** 등록·수정 요청. `image`가 없으면 이미지를 뗀다 */
export type ExampleOrderedRequest = Schemas['ExampleOrderedRequest'];
/** 공개 화면의 항목 */
export type ExampleOrderedView = Schemas['ExampleOrderedView'];
