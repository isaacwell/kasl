/** 회원이 작성하던 본문을 탭 저장소에 자동 보관하는 키의 앞부분. 관리자의 작성분과 섞이지 않는다 */
export const MEMBER_DRAFT_PREFIX = 'kasl-member-draft:';

/** 이 탭에 자동 보관한 회원의 작성분 가운데 `keep`이 거짓인 것을 지운다 */
function removeDrafts(keep: (key: string) => boolean): void {
  try {
    for (const key of Object.keys(window.sessionStorage)) {
      if (key.startsWith(MEMBER_DRAFT_PREFIX) && !keep(key)) window.sessionStorage.removeItem(key);
    }
  } catch {
    // 저장소를 쓸 수 없으면 지울 것도 없다
  }
}

/** 로그아웃·탈퇴: 이 탭에 자동 보관한 회원의 작성분을 모두 지운다. 함께 쓰는 PC에 남지 않게 한다 */
export function clearMemberDrafts(): void {
  removeDrafts(() => false);
}

/**
 * 로그인: 방금 로그인한 회원의 것이 아닌 작성분을 지운다. 세션이 끝난 회원의 작성분은 다시 로그인하면 복구하도록 남겨 두는데, 같은 탭에서
 * 다른 회원이 로그인했으면 앞 회원의 글을 남기지 않는다
 */
export function clearDraftsOfOtherMembers(memberId: number): void {
  // 키는 `<앞부분><사이트>:<회원 id>:<화면>`이고 사이트에는 ':'가 없다(`draftKey`)
  const own = String(memberId);
  removeDrafts((key) => key.slice(MEMBER_DRAFT_PREFIX.length).split(':')[1] === own);
}
