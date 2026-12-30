/**
 * 창에서 내용이 가려지지 않는 자리의 위 끝(px). 창 위쪽에 고정한 머리글이 있는 화면은 그 높이를 문서의 `scroll-padding-top`으로
 * 정해 두므로(브라우저의 초점·주소의 # 이동도 그 값을 따른다) 코드로 스크롤을 셈할 때도 같은 값을 쓴다. 없으면 0이다
 */
export function visibleTop(): number {
  // 정하지 않았으면 `auto`이고, 이 속성을 모르는 환경(jsdom)에서는 빈 글이다
  const value = getComputedStyle(document.documentElement).getPropertyValue('scroll-padding-top');
  return value.endsWith('px') ? Number.parseFloat(value) || 0 : 0;
}
