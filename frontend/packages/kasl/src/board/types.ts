/*
 * 기본 게시판(`kasl-board`)의 요청·응답 타입.
 *
 * 백엔드의 OpenAPI 명세(`backend/kasl-board/build/openapi/kasl-board.json`)에서 만든 타입(`generated/schema.ts`,
 * `./kasl-repo build backend`가 다시 만든다)에 화면이 쓰는 이름을 붙인 곳이다. 화면은 생성 파일을 직접 가져오지 않고 이 파일의
 * 이름만 쓴다. 명세가 바뀌면 빌드가 다시 만든 타입으로 타입 검사가 알리고 여기서만 맞춘다. 없는 값은 서버가 생략하지 않고 `null`로 낸다.
 */
import type { components } from './generated/schema.ts';

type Schemas = components['schemas'];

export type BoardCategoryView = Schemas['BoardCategoryView'];

/** 공개 화면의 게시판 (`GET /api/public/boards/{slug}`). `description`은 없으면 빈 글 */
export type BoardView = Schemas['BoardView'];

/** 공개 목록의 한 줄 (`GET /api/public/board-posts`). `pinned`는 목록 맨 위에 고정한 글인지 */
export type BoardPostSummary = Schemas['BoardPostSummary'];

/** 공개 응답의 첨부 문서 (`PublicDocument`) */
export type BoardDocument = Schemas['PublicDocument'];

/**
 * 공개 상세 (`GET /api/public/board-posts/{id}`). 관리자 미리보기도 같은 모양이다.
 * `renderedHtml`은 화면에 그대로 넣는 출력본, `aiAssist`는 AI의 도움을 받았음을 화면에 표시할 값이다(표시하지 않으면 null).
 */
export type BoardPostDetail = Schemas['BoardPostDetail'];

/** AI 도움 기록의 종류 (백엔드 `AiAssistKind`). `kasl-ai`를 넣지 않은 사이트에서는 늘 null이다 */
export type BoardAiAssist = NonNullable<BoardPostDetail['aiAssist']>;
