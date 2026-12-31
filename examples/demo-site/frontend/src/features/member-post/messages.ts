import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 동호회 게시판 견본(회원만 보는 콘텐츠, 선택 모듈 `kasl-member`) 기능의 문구. 키는 `site.member-post.`로 시작한다. `src/i18n.ts`가 사이트 공통 사전과 합친다.
 * 관리자 메뉴가 없는 기능이라 메뉴 이름(`site.<기능>.menu`)이 없다. 법적 보류의 종류 이름 등 서버 문구는 백엔드의
 * 기능 문구 파일(`messages/site/member-post.properties`)에 있다.
 */
export const koMemberPost = defineMessages({
  // 동호회 게시판 견본 (회원만 보는 콘텐츠, 선택 모듈 `kasl-member`)
  'site.member-post.title': '동호회 게시판',
  'site.member-post.detail.title': '동호회 게시판',
  'site.member-post.lead':
    '공지사항과 달리 회원이 직접 글을 쓰는 게시판입니다. 로그인한 회원만 이 게시판의 글을 읽고 쓸 수 있습니다.',
  'site.member-post.total': '모두 {total}건.',
  'site.member-post.empty': '아직 글이 없습니다. [글 쓰기]를 눌러 첫 글을 써 보세요.',
  // 바뀐 이용약관에 아직 동의하지 않은 회원: 내 글만 보고 지울 수 있다
  'site.member-post.termsUnagreed':
    '바뀐 이용약관에 동의하기 전에는 내가 쓴 글만 확인하고 삭제할 수 있습니다.',
  'site.member-post.emptyMine': '내가 쓴 글이 없습니다.',
  // 내가 쓴 글만 보기: 가려진 글은 이 목록에서만 찾을 수 있다
  'site.member-post.showMine': '내가 쓴 글만 보기',
  'site.member-post.showAll': '모든 글 보기',
  'site.member-post.showMine.about':
    '내가 쓴 글입니다. 개인정보가 드러나 숨김 처리된 글도 여기에서 열어 이유를 보고 수정할 수 있습니다.',
  'site.member-post.exposureHidden': '숨김 처리된 글(수정 필요)',
  'site.member-post.exposureEdited': '숨김 처리된 글(관리자 확인 중)',
  // 마지막 페이지를 넘는 주소(`?page=99`)
  'site.member-post.noSuchPage': '없는 페이지입니다.',
  'site.member-post.firstPage': '첫 페이지로',
  'site.member-post.mine': '내 글',
  'site.member-post.withdrawnAuthor': '탈퇴한 회원',
  // 목록의 자리: 임시조치(정보통신망법 제44조의2)인지 복제·전송 중단(저작권법 제103조)인지 가리지 않는 말로 적고, 근거는 상세가 알린다
  'site.member-post.hidden': '숨김 처리된 게시물입니다.',
  // 권리침해 신고의 임시조치인지 불법촬영물 신고로 가린 것인지 말하지 않는다: 목록과 같은 이름으로 부르고, 신고의 사유가 드러나지 않게 한다
  'site.member-post.blocked': '숨김 처리된 게시물입니다',
  'site.member-post.legalBlocked': '요청에 따라 숨김 처리된 게시물입니다',
  // 글쓴이가 아닌 회원에게 보인다. 신고가 있었다고 하지 않는다: 글쓴이에게 보내는 메일도 알리지 않고, 신고 없이 관리자가 가린 글에도 같은 문장이 나온다
  'site.member-post.blocked.body':
    '사이트 운영자가 확인하는 동안 이 게시물이 숨김 처리되었습니다. 확인이 끝나면 사이트 운영자가 게시물을 다시 공개하거나 삭제합니다.',
  // 글쓴이에게만 보인다
  'site.member-post.blocked.mine':
    '사이트 운영자가 확인하는 동안 다른 사람이 이 게시물을 볼 수 없게 숨김 처리되었습니다. 확인이 끝나면 사이트 운영자가 게시물을 다시 공개하거나 삭제합니다.',
  // 글쓴이에게만 보인다. 이의를 받는 연락처는 이용약관의 "문의와 분쟁의 해결"에 있다
  'site.member-post.objection':
    '이 게시물은 회원님이 작성했습니다. 조치에 이의가 있으면 이용약관에 기재된 문의처로 알려 주세요.',
  'site.member-post.objection.terms': '이용약관 보기',
  // 관리자가 개인정보 노출 점검에서 숨긴 글을 다른 회원이 열었을 때. 까닭은 말하지 않는다: 드러난 개인정보를 찾아보게 만든다
  'site.member-post.hidden.body': '사이트 관리자가 이 게시물을 숨겼습니다.',
  'site.member-post.removed': '삭제된 게시물입니다',
  'site.member-post.removed.body': '신고에 따라 관리자가 이 게시물을 삭제했습니다.',
  'site.member-post.backToList': '동호회 게시판 목록으로',
  'site.member-post.backToPost': '글로 돌아가기',
  'site.member-post.write.title': '글 쓰기',
  'site.member-post.write.submit': '글 등록',
  'site.member-post.write.cancel': '취소',
  'site.member-post.write.leave':
    '작성한 글을 등록하지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 나가시겠습니까?',
  'site.member-post.write.termsUnagreed': '바뀐 이용약관에 동의하면 글을 쓸 수 있습니다.',
  // 글쓴이의 수정: 제목과 본문을 고친다
  'site.member-post.edit': '글 수정',
  'site.member-post.edit.termsUnagreed': '바뀐 이용약관에 동의하면 글을 수정할 수 있습니다.',
  'site.member-post.termsLink': '바뀐 약관 확인하고 동의하기',
  'site.member-post.edit.title': '글 수정',
  'site.member-post.edit.submit': '수정한 내용 저장',
  'site.member-post.edit.cancel': '취소',
  'site.member-post.edit.leave':
    '수정한 내용을 저장하지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 나가시겠습니까?',
  'site.member-post.edited': '글을 수정했습니다.',
  'site.member-post.edited.hidden':
    '글을 수정했습니다. 고친 글은 관리자가 확인한 뒤 다시 보입니다.',
  'site.member-post.editedMark': '수정됨',
  'site.member-post.required': '필수',
  'site.member-post.field.title': '제목',
  'site.member-post.field.body': '내용',
  'site.member-post.error.title': '제목을 입력해 주세요.',
  'site.member-post.error.titleTooLong':
    '제목은 {max}자까지 입력할 수 있습니다. {over}자를 줄여 주세요.',
  'site.member-post.error.save': '글을 등록하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'site.member-post.error.save.kept': '글은 등록되지 않았습니다.',
  'site.member-post.error.delete': '글을 삭제하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  // 뒤에 새 창으로 여는 "로그인" 링크가 붙는다
  'site.member-post.error.signedOut':
    '로그인이 끝나 저장하지 않았습니다. 작성한 내용은 이 화면에 남아 있습니다. 새 창에서 이 글을 쓰기 시작한 회원으로 로그인한 뒤, 이 화면에서 저장 버튼을 다시 누르세요.',
  'site.member-post.error.signedOut.login': '로그인',
  'site.member-post.error.writerChanged':
    '이 글을 쓰기 시작한 회원과 지금 로그인한 회원이 달라 저장하지 않았습니다. 다른 탭에서 로그인한 회원이 바뀌었습니다. 작성한 내용은 이 화면에 남아 있습니다. 다른 탭에서 이 글을 쓰기 시작한 회원으로 다시 로그인한 뒤, 이 화면에서 저장 버튼을 다시 누르세요.',
  'site.member-post.error.edit': '글을 수정하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'site.member-post.error.edit.kept': '수정한 내용은 저장되지 않았습니다.',
  // 고치는 사이 잠긴 글: 까닭(서버의 글, 저장하기 전에 알았으면 아래 첫 글) 뒤에 둘째 글이 붙는다
  'site.member-post.edit.locked': '고치는 사이 이 글이 조치되어 수정할 수 없습니다.',
  'site.member-post.edit.locked.body':
    '더 저장할 수는 없지만, 입력한 내용은 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.',
  // 다른 탭이나 기기에서 먼저 고친 글: 서버의 까닭 뒤에 붙는다
  'site.member-post.conflict.body':
    '수정한 내용은 저장되지 않았고 입력란에 그대로 있습니다. 최신 내용을 다시 불러오면 입력란의 내용이 바뀌니, 필요한 내용은 먼저 복사해 주세요.',
  'site.member-post.conflict.reload': '최신 내용 다시 불러오기',
  'site.member-post.conflict.reloaded': '최신 내용을 불러왔습니다. 확인한 뒤 다시 수정해 주세요.',
  'site.member-post.conflict.reloadFailed':
    '최신 내용을 불러오지 못했습니다. 필요한 내용을 복사해 둔 뒤 화면을 새로 고쳐 주세요.',
  'site.member-post.created': '글을 등록했습니다.',
  'site.member-post.delete': '글 삭제',
  'site.member-post.delete.title': '글을 삭제할까요?',
  'site.member-post.delete.confirm': '달린 댓글도 함께 삭제되고 되돌릴 수 없습니다.',
  'site.member-post.delete.yes': '삭제',
  'site.member-post.deleted':
    '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
  'site.member-post.report.open': '이 글 신고',
  'site.member-post.report.title': '이 글 신고하기',
  // 내 정보의 "동호회 게시판 알림" 구역
  'site.member-post.notice.title': '동호회 게시판 알림',
  'site.member-post.notice.label': '동호회 게시판에 새 글이 등록되면 이메일로 알려 주기',
  'site.member-post.notice.help':
    '선택하면 바로 저장됩니다. 글이 잇달아 등록되어도 한 시간에 한 통만 보내고, 회원님이 쓴 글은 알리지 않습니다.',
  'site.member-post.notice.savedOn': '새 글이 등록되면 회원님의 이메일로 알려 드리겠습니다.',
  'site.member-post.notice.savedOff': '동호회 게시판의 새 글을 이메일로 알리지 않습니다.',
  'site.member-post.notice.failed':
    '알림 설정을 저장하지 못했습니다. 잠시 뒤에 다시 선택해 주세요.',
  'site.member-post.notice.loadFailed': '알림 설정을 불러오지 못했습니다.',
  'site.member-post.notice.retry': '알림 설정 다시 불러오기',
});

export const enMemberPost: Dictionary<typeof koMemberPost> = {
  'site.member-post.title': 'Club board',
  'site.member-post.detail.title': 'Club board',
  'site.member-post.lead':
    'Unlike the notices, posts on this board are written by members. Only signed-in members can read and write posts here.',
  'site.member-post.total': '{total} in total.',
  'site.member-post.empty': 'There are no posts yet. Select [Write a post] to write the first one.',
  'site.member-post.termsUnagreed':
    'Until you agree to the changed terms of use, you can only view and delete your own posts.',
  'site.member-post.emptyMine': 'You have not written any posts.',
  'site.member-post.showMine': 'Show only my posts',
  'site.member-post.showAll': 'Show all posts',
  'site.member-post.showMine.about':
    'These are your posts. Posts hidden because they show personal data are also listed here. Open one to see why and edit it.',
  'site.member-post.exposureHidden': 'Hidden (needs editing)',
  'site.member-post.exposureEdited': 'Hidden (waiting for an administrator to check)',
  'site.member-post.noSuchPage': 'There is no such page.',
  'site.member-post.firstPage': 'Go to the first page',
  'site.member-post.mine': 'Mine',
  'site.member-post.withdrawnAuthor': 'Withdrawn member',
  'site.member-post.hidden': 'This post is hidden.',
  'site.member-post.blocked': 'This post is hidden',
  'site.member-post.legalBlocked': 'This post was hidden on request',
  'site.member-post.blocked.body':
    'This post is hidden while the site operator reviews it. After the review, the site operator will either show the post again or delete it.',
  'site.member-post.blocked.mine':
    'This post is hidden from others while the site operator reviews it. After the review, the site operator will either show the post again or delete it.',
  'site.member-post.objection':
    'You wrote this post. If you disagree with the measure, contact us at the address given in the terms of use.',
  'site.member-post.objection.terms': 'See the terms of use',
  'site.member-post.hidden.body': 'A site administrator hid this post.',
  'site.member-post.removed': 'This post was removed',
  'site.member-post.removed.body': 'An administrator removed this post following a report.',
  'site.member-post.backToList': 'Back to the club board',
  'site.member-post.backToPost': 'Back to the post',
  'site.member-post.write.title': 'Write a post',
  'site.member-post.write.submit': 'Post',
  'site.member-post.write.cancel': 'Cancel',
  'site.member-post.write.leave':
    'You have not published your post. If you leave this page, what you entered is erased. Leave?',
  'site.member-post.write.termsUnagreed': 'Agree to the changed terms of use to write a post.',
  'site.member-post.edit': 'Edit post',
  'site.member-post.edit.termsUnagreed': 'Agree to the changed terms of use to edit this post.',
  'site.member-post.termsLink': 'Review and agree to the changed terms',
  'site.member-post.edit.title': 'Edit the post',
  'site.member-post.edit.submit': 'Save changes',
  'site.member-post.edit.cancel': 'Cancel',
  'site.member-post.edit.leave':
    'You have not saved your changes. If you leave this page, what you entered is erased. Leave?',
  'site.member-post.edited': 'Your changes were saved.',
  'site.member-post.edited.hidden':
    'Your changes were saved. After an administrator checks them, the post will be shown again.',
  'site.member-post.editedMark': 'Edited',
  'site.member-post.required': 'required',
  'site.member-post.field.title': 'Title',
  'site.member-post.field.body': 'Content',
  'site.member-post.error.title': 'Enter a title.',
  'site.member-post.error.titleTooLong': 'The title can be up to {max} characters. Remove {over}.',
  'site.member-post.error.save': 'The post could not be saved. Try again in a moment.',
  'site.member-post.error.save.kept': 'The post was not saved.',
  'site.member-post.error.delete': 'The post could not be deleted. Try again in a moment.',
  'site.member-post.error.signedOut':
    'This was not saved because you are signed out. What you wrote is still on this screen. Sign in in a new window as the member who started this post, then press the save button here again.',
  'site.member-post.error.signedOut.login': 'Sign in',
  'site.member-post.error.writerChanged':
    'This was not saved because the member signed in now is not the one who started writing it. Someone signed in as another member in a different tab. What you wrote is still on this screen. Sign in again in another tab as the member who started this post, then press the save button here again.',
  'site.member-post.error.edit': 'The post could not be edited. Try again in a moment.',
  'site.member-post.error.edit.kept': 'Your changes were not saved.',
  'site.member-post.edit.locked':
    'Action was taken on this post while you were editing, so it cannot be edited.',
  'site.member-post.edit.locked.body':
    'You can no longer save, but what you wrote is still in the fields. Copy anything you need.',
  'site.member-post.conflict.body':
    'Your changes were not saved and are still in the fields. Reloading the latest version replaces what is in the fields, so copy anything you need first.',
  'site.member-post.conflict.reload': 'Reload the latest version',
  'site.member-post.conflict.reloaded': 'The latest version is loaded. Check it and edit again.',
  'site.member-post.conflict.reloadFailed':
    'The latest version could not be loaded. Copy anything you need, then refresh the page.',
  'site.member-post.created': 'Your post was published.',
  'site.member-post.delete': 'Delete post',
  'site.member-post.delete.title': 'Delete this post?',
  'site.member-post.delete.confirm': 'Its comments are deleted too, and this cannot be undone.',
  'site.member-post.delete.yes': 'Delete',
  'site.member-post.deleted':
    'Deleted. Information that the law requires us to keep is stored separately and destroyed when the retention period ends.',
  'site.member-post.report.open': 'Report this post',
  'site.member-post.report.title': 'Report this post',
  'site.member-post.notice.title': 'Club board notifications',
  'site.member-post.notice.label': 'Email me when there is a new post on the club board',
  'site.member-post.notice.help':
    'Your choice is saved right away. Even if several posts are added in a row, we send at most one email an hour, and never about your own posts.',
  'site.member-post.notice.savedOn': 'We will email you when there is a new post.',
  'site.member-post.notice.savedOff': 'We will not email you about new posts on the club board.',
  'site.member-post.notice.failed':
    'Your notification setting could not be saved. Try again in a moment.',
  'site.member-post.notice.loadFailed': 'Your notification setting could not be loaded.',
  'site.member-post.notice.retry': 'Load the notification setting again',
};
