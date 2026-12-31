import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 회원 이야기 견본(비회원에게 공개하는 회원 글)의 문구. 키는 `site.open-post.`로 시작한다. `src/i18n.ts`가 사이트 공통 사전과 합친다.
 * `title`, `hidden`, `removed`는 서버가 첫 HTML에 넣는 문구(백엔드 `messages/site/open-post.properties`)와 같다.
 */
export const koOpenPost = defineMessages({
  'site.open-post.title': '회원 이야기',
  'site.open-post.lead':
    '회원이 작성한 글을 로그인하지 않은 방문자도 열람할 수 있습니다. 글은 회원만 등록할 수 있습니다.',
  'site.open-post.total': '모두 {total}건.',
  'site.open-post.empty': '아직 등록된 글이 없습니다.',
  'site.open-post.noSuchPage': '없는 페이지입니다.',
  'site.open-post.firstPage': '첫 페이지로',
  'site.open-post.backToList': '회원 이야기 목록으로',
  'site.open-post.withdrawnAuthor': '탈퇴한 회원',
  'site.open-post.editedMark': '수정됨',
  // 숨긴 글의 자리. 방문자에게 보이므로 신고가 있었는지, 어떤 개인정보가 드러났는지 알리지 않는다
  'site.open-post.hidden': '숨김 처리된 게시물입니다',
  'site.open-post.removed': '삭제된 게시물입니다',
  'site.open-post.blocked.body':
    '사이트 운영자가 확인하는 동안 이 게시물이 숨김 처리되었습니다. 확인이 끝나면 사이트 운영자가 게시물을 다시 공개하거나 삭제합니다.',
  'site.open-post.hidden.body': '사이트 관리자가 이 게시물을 숨겼습니다.',
  'site.open-post.removed.body': '신고에 따라 관리자가 이 게시물을 삭제했습니다.',
  'site.open-post.report.open': '이 글 신고',
  'site.open-post.report.title': '이 글 신고하기',
  // 공개된 글이 내 글일 때
  'site.open-post.own': '회원님이 작성한 글입니다.',
  'site.open-post.own.manage': '내 글에서 관리하기',
  // 내 글
  'site.open-post.mine.title': '내가 작성한 이야기',
  'site.open-post.mine.detail': '내가 작성한 글',
  'site.open-post.mine.lead':
    '회원님이 작성한 글입니다. 숨김 처리되거나 삭제된 글도 여기에서 이유를 확인하고 의견을 제출할 수 있습니다.',
  'site.open-post.mine.empty': '작성한 글이 없습니다.',
  'site.open-post.mine.backToList': '내가 작성한 이야기 목록으로',
  'site.open-post.mine.viewPublic': '공개 화면에서 보기',
  'site.open-post.mine.unread': '확인하지 않은 조치가 있습니다',
  'site.open-post.mine.exposureHidden': '숨김 처리된 글(수정 필요)',
  'site.open-post.mine.exposureEdited': '숨김 처리된 글(관리자 확인 중)',
  'site.open-post.mine.untitled': '작성한 글',
  'site.open-post.mine.blocked': '숨김 처리된 글입니다',
  'site.open-post.mine.removed': '삭제된 글입니다',
  'site.open-post.mine.blocked.body':
    '다른 사람은 이 글의 제목, 내용, 이미지를 볼 수 없습니다. 조치가 해제되면 다시 공개됩니다.',
  'site.open-post.mine.removed.body': '이 글의 내용과 이미지는 복원할 수 없습니다.',
  'site.open-post.measures': '이 글에 대한 조치',
  'site.open-post.measures.confirm': '확인한 것으로 표시',
  'site.open-post.measures.confirmed': '조치 내용을 확인한 것으로 기록했습니다.',
  'site.open-post.measures.confirmFailed':
    '확인한 것으로 기록하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'site.open-post.measures.contact': '조치에 이의가 있으면 이용약관에 기재된 문의처로 알려 주세요.',
  'site.open-post.measures.terms': '이용약관 보기',
  // 변경된 이용약관에 아직 동의하지 않은 회원
  'site.open-post.termsUnagreed': '변경된 이용약관에 동의하면 글을 등록하고 수정할 수 있습니다.',
  'site.open-post.termsLink': '변경된 약관 확인하고 동의하기',
  // 등록과 수정
  'site.open-post.write.title': '이야기 등록',
  'site.open-post.write.public':
    '등록하면 바로 공개되어 로그인하지 않은 방문자와 검색 서비스도 글과 이미지를 볼 수 있습니다. 전화번호나 주소 같은 개인정보는 입력하지 마세요.',
  'site.open-post.write.submit': '등록',
  'site.open-post.write.leave':
    '작성한 글을 등록하지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 나가시겠습니까?',
  'site.open-post.created': '글을 등록했습니다.',
  'site.open-post.edit': '글 수정',
  'site.open-post.edit.title': '이야기 수정',
  'site.open-post.edit.public':
    '저장하면 수정한 내용이 바로 공개되어 로그인하지 않은 방문자와 검색 서비스도 글과 이미지를 볼 수 있습니다. 전화번호나 주소 같은 개인정보는 입력하지 마세요.',
  'site.open-post.edit.submit': '수정한 내용 저장',
  'site.open-post.edit.leave':
    '수정한 내용을 저장하지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 나가시겠습니까?',
  'site.open-post.edited': '글을 수정했습니다.',
  'site.open-post.edited.hidden':
    '글을 수정했습니다. 수정한 글은 관리자가 확인한 뒤 다시 공개됩니다.',
  'site.open-post.cancel': '취소',
  'site.open-post.required': '필수',
  'site.open-post.field.title': '제목',
  'site.open-post.field.cover': '대표 이미지',
  'site.open-post.field.body': '내용',
  'site.open-post.error.title': '제목을 입력해 주세요.',
  'site.open-post.error.titleTooLong':
    '제목은 {max}자까지 입력할 수 있습니다. {over}자를 줄여 주세요.',
  'site.open-post.error.save': '글을 저장하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'site.open-post.error.kept': '글은 저장되지 않았고, 입력한 내용은 이 화면에 그대로 있습니다.',
  'site.open-post.error.locked':
    '더 저장할 수는 없지만, 입력한 내용은 이 화면에 그대로 있으니 필요한 내용을 복사해 주세요.',
  'site.open-post.error.conflict':
    '수정한 내용은 저장되지 않았고 입력란에 그대로 있습니다. 최신 내용을 다시 불러오면 입력란의 내용이 바뀌니, 필요한 내용은 먼저 복사해 주세요.',
  'site.open-post.conflict.reload': '최신 내용 다시 불러오기',
  'site.open-post.conflict.reloaded': '최신 내용을 불러왔습니다. 확인한 뒤 다시 수정해 주세요.',
  'site.open-post.conflict.reloadFailed':
    '최신 내용을 불러오지 못했습니다. 필요한 내용을 복사해 둔 뒤 화면을 새로 고쳐 주세요.',
  // 뒤에 새 창으로 여는 "로그인" 링크가 붙는다
  'site.open-post.error.signedOut':
    '로그인이 끝나 저장하지 않았습니다. 작성한 내용은 이 화면에 남아 있습니다. 새 창에서 이 글을 작성하기 시작한 회원으로 로그인한 뒤, 이 화면에서 저장 버튼을 다시 누르세요.',
  'site.open-post.error.signedOut.login': '로그인',
  'site.open-post.error.writerChanged':
    '이 글을 작성하기 시작한 회원과 지금 로그인한 회원이 달라 저장하지 않았습니다. 작성한 내용은 이 화면에 남아 있습니다. 다른 탭에서 이 글을 작성하기 시작한 회원으로 다시 로그인한 뒤, 이 화면에서 저장 버튼을 다시 누르세요.',
  // 삭제
  'site.open-post.delete': '글 삭제',
  'site.open-post.delete.title': '글을 삭제할까요?',
  'site.open-post.delete.confirm': '글과 이미지가 함께 삭제되고 되돌릴 수 없습니다.',
  'site.open-post.delete.yes': '삭제',
  'site.open-post.error.delete': '글을 삭제하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'site.open-post.deleted':
    '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
});

export const enOpenPost: Dictionary<typeof koOpenPost> = {
  'site.open-post.title': 'Member stories',
  'site.open-post.lead':
    'Visitors can read these stories without signing in. Only members can post them.',
  'site.open-post.total': '{total} in total.',
  'site.open-post.empty': 'There are no stories yet.',
  'site.open-post.noSuchPage': 'There is no such page.',
  'site.open-post.firstPage': 'Go to the first page',
  'site.open-post.backToList': 'Back to member stories',
  'site.open-post.withdrawnAuthor': 'Withdrawn member',
  'site.open-post.editedMark': 'Edited',
  'site.open-post.hidden': 'This post is hidden',
  'site.open-post.removed': 'This post was removed',
  'site.open-post.blocked.body':
    'This post is hidden while the site operator reviews it. After the review, the site operator will either show the post again or delete it.',
  'site.open-post.hidden.body': 'A site administrator hid this post.',
  'site.open-post.removed.body': 'An administrator removed this post following a report.',
  'site.open-post.report.open': 'Report this post',
  'site.open-post.report.title': 'Report this post',
  'site.open-post.own': 'You wrote this post.',
  'site.open-post.own.manage': 'Manage it in my stories',
  'site.open-post.mine.title': 'My stories',
  'site.open-post.mine.detail': 'My post',
  'site.open-post.mine.lead':
    'These are the posts you wrote. If a post was hidden or removed, open it here to see why and to submit your comments.',
  'site.open-post.mine.empty': 'You have not written any posts.',
  'site.open-post.mine.backToList': 'Back to my stories',
  'site.open-post.mine.viewPublic': 'View the public page',
  'site.open-post.mine.unread': 'There is a measure you have not read',
  'site.open-post.mine.exposureHidden': 'Hidden (needs editing)',
  'site.open-post.mine.exposureEdited': 'Hidden (waiting for an administrator to check)',
  'site.open-post.mine.untitled': 'Your post',
  'site.open-post.mine.blocked': 'This post is hidden',
  'site.open-post.mine.removed': 'This post was removed',
  'site.open-post.mine.blocked.body':
    'Others cannot see the title, content or images of this post. It is shown again when the measure is lifted.',
  'site.open-post.mine.removed.body': 'The content and images of this post cannot be restored.',
  'site.open-post.measures': 'Measures on this post',
  'site.open-post.measures.confirm': 'Mark as read',
  'site.open-post.measures.confirmed': 'Recorded that you read the measure.',
  'site.open-post.measures.confirmFailed': 'This could not be recorded. Try again in a moment.',
  'site.open-post.measures.contact':
    'If you disagree with the measure, contact us at the address given in the terms of use.',
  'site.open-post.measures.terms': 'See the terms of use',
  'site.open-post.termsUnagreed': 'Agree to the changed terms of use to post and edit stories.',
  'site.open-post.termsLink': 'Review and agree to the changed terms',
  'site.open-post.write.title': 'Post a story',
  'site.open-post.write.public':
    'Your post is public as soon as you publish it. Visitors who are not signed in and search services can see the text and images. Do not enter personal data such as phone numbers or addresses.',
  'site.open-post.write.submit': 'Publish',
  'site.open-post.write.leave':
    'You have not published your post. If you leave this page, what you entered is erased. Leave?',
  'site.open-post.created': 'Your post was published.',
  'site.open-post.edit': 'Edit post',
  'site.open-post.edit.title': 'Edit the story',
  'site.open-post.edit.public':
    'Your changes are public as soon as you save them. Visitors who are not signed in and search services can see the text and images. Do not enter personal data such as phone numbers or addresses.',
  'site.open-post.edit.submit': 'Save changes',
  'site.open-post.edit.leave':
    'You have not saved your changes. If you leave this page, what you entered is erased. Leave?',
  'site.open-post.edited': 'Your changes were saved.',
  'site.open-post.edited.hidden':
    'Your changes were saved. After an administrator checks them, the post will be public again.',
  'site.open-post.cancel': 'Cancel',
  'site.open-post.required': 'required',
  'site.open-post.field.title': 'Title',
  'site.open-post.field.cover': 'Cover image',
  'site.open-post.field.body': 'Content',
  'site.open-post.error.title': 'Enter a title.',
  'site.open-post.error.titleTooLong': 'The title can be up to {max} characters. Remove {over}.',
  'site.open-post.error.save': 'The post could not be saved. Try again in a moment.',
  'site.open-post.error.kept': 'The post was not saved. What you entered is still on this screen.',
  'site.open-post.error.locked':
    'You can no longer save, but what you entered is still on this screen. Copy anything you need.',
  'site.open-post.error.conflict':
    'Your changes were not saved and are still in the fields. Reloading the latest version replaces what is in the fields, so copy anything you need first.',
  'site.open-post.conflict.reload': 'Reload the latest version',
  'site.open-post.conflict.reloaded': 'The latest version is loaded. Check it and edit again.',
  'site.open-post.conflict.reloadFailed':
    'The latest version could not be loaded. Copy anything you need, then refresh the page.',
  'site.open-post.error.signedOut':
    'This was not saved because you are signed out. What you wrote is still on this screen. Sign in in a new window as the member who started this post, then press the save button here again.',
  'site.open-post.error.signedOut.login': 'Sign in',
  'site.open-post.error.writerChanged':
    'This was not saved because the member signed in now is not the one who started writing it. What you wrote is still on this screen. Sign in again in another tab as the member who started this post, then press the save button here again.',
  'site.open-post.delete': 'Delete post',
  'site.open-post.delete.title': 'Delete this post?',
  'site.open-post.delete.confirm':
    'The post and its images are deleted, and this cannot be undone.',
  'site.open-post.delete.yes': 'Delete',
  'site.open-post.error.delete': 'The post could not be deleted. Try again in a moment.',
  'site.open-post.deleted':
    'Deleted. Information that the law requires us to keep is stored separately and destroyed when the retention period ends.',
};
