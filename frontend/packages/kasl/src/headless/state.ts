import { useCallback, useState } from 'react';

/**
 * 밖에서 쥘 수도 있는 상태 (`value`·`defaultValue`·`onChange` 짝). 모든 부품이 같은 규칙을 따르게 한 곳에 둔다.
 *
 * - `value`를 주면(undefined가 아니면) 밖에서 쥔다: 바꾸기는 `onChange`만 부르고 안의 값은 쓰지 않는다.
 * - 주지 않으면 안에서 쥔다: 처음 값은 `defaultValue`이고 바꿀 때 `onChange`도 부른다.
 *
 * @returns 지금 값과 바꾸는 함수
 */
export function useControllableState<T>(
  value: T | undefined,
  defaultValue: T,
  onChange?: (next: T) => void,
): [T, (next: T) => void] {
  const [inner, setInner] = useState(defaultValue);
  const controlled = value !== undefined;
  const current = controlled ? value : inner;
  const set = useCallback(
    (next: T) => {
      if (!controlled) setInner(next);
      onChange?.(next);
    },
    [controlled, onChange],
  );
  return [current, set];
}
