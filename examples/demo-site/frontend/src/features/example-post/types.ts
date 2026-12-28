/*
 * 견본 게시물의 타입. 백엔드의 API 명세에서 만든 타입(`src/generated/site-api.ts`, `./kasl build`)에 이 기능에서 부르는
 * 이름을 붙인다. 화면은 생성 파일을 바로 쓰지 않는다: 명세를 다시 만들어 이름이 바뀌어도 고칠 곳이 이 파일 하나다.
 */
import type { components } from '../../generated/site-api.ts';

type Schemas = components['schemas'];

/** 관리자 상세: 편집 화면에 넣는 값 */
export type ExamplePost = Schemas['ExamplePostAdminDetail'];
/** 관리자 목록의 한 줄 */
export type ExamplePostListItem = Schemas['ExamplePostAdminItem'];
/** 등록·수정 요청. `locale`은 등록할 때만, `version`은 수정할 때만 본다 */
export type ExamplePostRequest = Schemas['ExamplePostRequest'];
/** 공개 목록의 한 줄 */
export type ExamplePostSummary = Schemas['ExamplePostSummary'];
/** 공개 상세. 관리자 미리보기도 같은 모양이다 */
export type ExamplePostView = Schemas['ExamplePostDetail'];
/** 공개 태그 목록의 한 줄(태그와 공개 글 수) */
export type ExamplePostTagCount = Schemas['TagCount'];
/** 공개 태그별 목록: 태그의 보이는 이름과 그 태그가 붙은 공개 글 */
export type ExamplePostTagPage = Schemas['ExamplePostTagPage'];
