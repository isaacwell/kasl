/**
 * 댓글 모듈의 문구 가운데 그 화면을 열지 않아도 쓰는 것: 라우트의 제목과 설명, 댓글의 코드를 받는 동안의 자리.
 * 모든 방문자가 처음에 받으므로 화면 안의 문구를 여기에 두지 않는다. 나머지는 `ko.ts`에 있고 그 화면과 함께 받는다.
 */
export const koCommentShell = {
  'kasl.comment.title': '댓글',
  'kasl.comment.loading': '댓글을 불러오는 중입니다.',
  'kasl.comment.deletePage.title': '댓글 삭제',
  'kasl.comment.deletePage.lead': '이메일로 받은 삭제 확인 링크로 비회원 댓글을 삭제합니다.',
  'kasl.comment.emailRemove.title': '이메일 주소 삭제',
  'kasl.comment.emailRemove.lead':
    '댓글에 남긴 이메일 주소를 삭제합니다. 삭제하면 답글 알림과 이 댓글에 대한 조치 통지를 이메일로 받을 수 없고, 비밀번호를 잊었을 때 삭제 확인 링크도 받을 수 없습니다. 댓글은 그대로 남습니다.',
  'kasl.comment.noticeOff.title': '답글 알림 끄기',
  'kasl.comment.noticeOff.lead':
    '이메일의 링크로 연 댓글 하나의 답글 알림을 끕니다. 다른 댓글의 알림은 그대로 받습니다.',
  'kasl.comment.postNoticeOff.title': '댓글 알림 끄기',
  'kasl.comment.postNoticeOff.lead':
    '이메일의 링크로 연 글 하나의 댓글 알림을 끕니다. 다른 글의 알림은 그대로 받습니다.',
  'kasl.comment.loadFailed': '댓글을 불러오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
} as const;
