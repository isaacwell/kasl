import { useState } from 'react';
import { useLocation } from 'react-router';

/**
 * 검색 칸에 입력 중인 검색어. 주소의 검색어(`q`)로 시작하고, 다른 이동 기록으로 옮기면(검색, 뒤로 가기, 페이지 이동) 그 주소의 검색어로 맞춘다.
 *
 * 검색어가 아니라 이동 기록의 키(`location.key`)가 바뀌는 순간 입력을 버린다. 앞 주소에서 친 글을 그 주소와 함께 들고 있으면, "가"를 검색하고
 * "나"를 검색한 뒤 뒤로 갔을 때 칸에는 "나", 결과는 "가"가 보인다.
 */
export function useSearchDraft(q: string): [value: string, setValue: (value: string) => void] {
  const { key } = useLocation();
  const [draft, setDraft] = useState({ key, value: q });
  const current = draft.key === key ? draft : { key, value: q };
  // 그리는 중에 바로 맞춘다: effect로 미루면 옛 검색어가 한 번 보인다
  if (current !== draft) setDraft(current);
  return [
    current.value,
    (value) => {
      setDraft({ key, value });
    },
  ];
}
