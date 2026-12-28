/** 이름이 같은 관리자를 로그인 이름으로 구분한다. 이름을 따로 정하지 않아 둘이 같으면 한 번만 적는다 */
export const adminPersonLabel = (displayName: string, username: string): string =>
  displayName === username ? displayName : `${displayName} (${username})`;
