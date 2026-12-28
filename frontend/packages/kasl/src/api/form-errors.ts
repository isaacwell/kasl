import type { FormErrors } from '../headless/form.ts';
import { type FieldError, isApiError } from './errors.ts';

/**
 * 서버의 입력 검증 오류(`ApiError`의 `validation`)를 폼 오류로 바꾼다.
 * 서버가 요청의 언어로 풀어낸 글을 보내므로 그대로 쓴다. 문구를 바꿔야 할 때만 `translate`를 준다.
 *
 * @returns 검증 오류가 아니면 undefined (호출한 쪽이 다시 던진다)
 */
export function fieldErrorsFromApi<Values>(
  error: unknown,
  translate: (fieldError: FieldError) => string = (fieldError) => fieldError.message,
): FormErrors<Values> | undefined {
  if (!isApiError(error, 'validation')) return undefined;
  const errors: Record<string, string> = {};
  for (const fieldError of error.fieldErrors) {
    // 한 칸에 오류가 여럿이면 첫 번째만 보인다
    errors[fieldError.field] ??= translate(fieldError);
  }
  return errors as FormErrors<Values>;
}
