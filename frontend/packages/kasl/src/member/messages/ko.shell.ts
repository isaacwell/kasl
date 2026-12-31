/**
 * 회원 모듈의 문구 가운데 그 화면을 열지 않아도 쓰는 것: 라우트의 제목과 설명, 머리글의 회원 링크, 세션 만료 예고, 바뀐 약관의 띠.
 * 모든 방문자가 처음에 받으므로 화면 안의 문구를 여기에 두지 않는다. 나머지는 `ko.ts`에 있고 그 화면과 함께 받는다.
 */
export const koMemberShell = {
  'kasl.member.login.title': '로그인',
  'kasl.member.login.description': '회원 로그인 화면입니다.',
  'kasl.member.signup.title': '회원 가입',
  'kasl.member.signup.description': '회원 가입 화면입니다.',
  'kasl.member.reset.title': '비밀번호 재설정',
  'kasl.member.reset.description': '비밀번호를 다시 설정하는 화면입니다.',
  'kasl.member.invite.title': '초대 가입',
  'kasl.member.invite.description': '초대받은 사람이 가입하는 화면입니다.',
  'kasl.member.session.warningBody':
    '입력이 없어 {minutes}분 뒤 자동으로 로그아웃됩니다. 계속 이용하려면 버튼을 눌러 주세요.',
  'kasl.member.session.continue': '계속 이용',
  'kasl.member.session.expiredBody': '입력이 없어 로그아웃되었습니다. 다시 로그인해 주세요.',
  'kasl.member.session.maxWarningBody':
    '로그인한 지 오래되어 {minutes}분 뒤 자동으로 로그아웃됩니다. 더 늘릴 수 없으니 작성 중인 내용을 저장해 주세요.',
  'kasl.member.session.maxOk': '확인',
  'kasl.member.session.maxExpiredBody':
    '로그인을 유지할 수 있는 최대 시간이 지나 로그아웃되었습니다. 다시 로그인해 주세요.',
  'kasl.member.me.title': '내 정보',
  'kasl.member.me.description': '회원 정보를 확인하고 수정하는 화면입니다.',
  'kasl.member.me.logout.done': '로그아웃했습니다.',
  'kasl.member.terms.reagree.region': '변경된 이용약관 안내',
  'kasl.member.terms.reagree.banner':
    '이용약관이 변경되었습니다. 변경된 약관에 동의할 때까지 회원 기능을 사용할 수 없습니다.',
  'kasl.member.terms.reagree.bannerLink': '변경된 약관 확인하고 동의하기',
  'kasl.member.usageNoticeLink.title': '개인정보 이용·제공 내역 통지 받기 설정',
  'kasl.member.usageNoticeLink.description':
    '통지 이메일의 링크로 개인정보 이용·제공 내역 통지를 받을지 선택하는 화면입니다.',
  'kasl.member.socialCallback.title': '소셜 로그인',
} as const;
