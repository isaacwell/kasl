/** 기본 게시판(선택 모듈 `kasl-board`)의 공개 화면 문구 */
export const koBoard = {
  'kasl.board.public.summary': '모두 {count}건 가운데 {page}페이지입니다.',
  'kasl.board.public.searchSummary': '"{q}" 검색 결과 {count}건 가운데 {page}페이지입니다.',
  'kasl.board.public.categories': '분류',
  'kasl.board.public.allCategories': '전체',
  'kasl.board.public.search': '{board} 검색',
  'kasl.board.public.searchLabel': '제목과 내용으로 검색',
  'kasl.board.public.searchSubmit': '검색',
  'kasl.board.public.total': '모두 {count}건',
  'kasl.board.public.searchTotal': '"{q}" 검색 결과 {count}건',
  'kasl.board.public.empty': '아직 글이 없습니다.',
  'kasl.board.public.emptySearch': '검색 결과가 없습니다. 다른 검색어로 검색해 보세요.',
  // 마지막 페이지를 넘는 주소(`?page=99`)
  'kasl.board.public.noSuchPage': '없는 페이지입니다.',
  'kasl.board.public.firstPage': '첫 페이지로',
  'kasl.board.public.pinned': '[공지]',
  'kasl.board.public.unpublished': '아직 게시하지 않은 글입니다.',
  'kasl.board.public.attachments': '첨부 파일',
  'kasl.board.public.backToList': '{board} 목록으로',
} as const;
