import { useState } from 'react';

/**
 * 칸의 오류. 오류를 보인 뒤 그 칸의 값이 바뀌면 그 칸의 오류만 지운다(고쳐 고른 칸에 "선택해 주세요"가 남지 않게).
 * 남은 칸의 오류는 그대로 있고, 다시 확인하는 것은 저장할 때다.
 *
 * `values`는 오류가 붙는 칸마다 비교할 값이다. 다른 칸에 따라 달라지는 오류(시작 날짜에 따른 끝 날짜 등)는 두 값을 함께 넣고,
 * 값을 바꾼 것만으로 지울 수 없는 오류는 뺀다. 렌더링마다 새로 만드는 배열·객체는 늘 바뀐 값으로 보이므로 넣지 않는다.
 * 오류를 넣는 함수는 그때의 값(보낸 값)과 함께 기억하므로, 보내는 동안 고친 칸에는 서버의 오류를 보이지 않는다.
 */
export function useFieldErrors<E extends object>(
  values: FieldValues<E>,
): readonly [E, (found: E, at?: FieldValues<E>) => void] {
  const [held, setHeld] = useState<{ errors: E; at: FieldValues<E> }>({
    errors: {} as E,
    at: values,
  });
  const stale = (Object.keys(held.errors) as (keyof E)[]).filter(
    (field) => !Object.is(held.at[field], values[field]),
  );
  let errors = held.errors;
  if (stale.length > 0) {
    errors = Object.fromEntries(
      Object.entries(held.errors).filter(([field]) => !stale.includes(field as keyof E)),
    ) as E;
    setHeld({ errors, at: held.at });
  }
  return [
    errors,
    (found, at = values) => {
      setHeld({ errors: found, at });
    },
  ];
}

export type FieldValues<E extends object> = Readonly<Partial<Record<keyof E, unknown>>>;
