/**
 * 공개 API 주소에 요청의 언어를 붙인다.
 * 기본 언어가 아닐 때만 쿼리 `locale=<BCP 47>`을 붙인다. 서버는 `locale`이 없으면 기본 언어로 답하고
 * `Accept-Language`는 보지 않는다. 서버가 첫 HTML에 넣는 초기 데이터의 주소도 같은 규칙이라, 이 함수를 거친 주소로
 * `apiKey`·`apiQuery`를 쓰면 캐시를 함께 쓴다. 관리자 API(`/api/admin/**`)는 언제나 한국어라 붙이지 않는다.
 */
export function localizedApiUrl(url: string, locale: string, defaultLocale: string): string {
  const [pathAndQuery = '', hash] = url.split('#', 2);
  const [path = '', query = ''] = pathAndQuery.split('?', 2);
  if (locale === defaultLocale || path.startsWith('/api/admin/')) return url;
  const params = new URLSearchParams(query);
  params.set('locale', locale);
  return `${path}?${params.toString()}${hash === undefined ? '' : `#${hash}`}`;
}
