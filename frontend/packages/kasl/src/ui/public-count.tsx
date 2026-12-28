import type { ReactNode, Ref, RefCallback } from 'react';
import { type useField, useCharacterCount } from '../headless/form.ts';
import { useKaslT } from '../i18n/react.tsx';
import { FieldErrorIcon, countClass, useMergedRef } from './form.tsx';

type ControlProps = ReturnType<typeof useField>['controlProps'];

export interface PublicCountOptions {
  value: string;
  /** 한도. 없으면 세지 않는다 */
  max: number | undefined;
  controlProps: ControlProps;
  inputRef: RefCallback<HTMLElement>;
  /** 여러 줄 칸이면 참: 넘치기 전에도 "37/200"과 한도를 알린다. 한 줄 칸은 넘쳤을 때만 알린다 */
  multiline?: boolean;
  /** 오류 문구의 모양 */
  errorClassName: string | undefined;
}

export interface PublicCount {
  /** 입력 요소에 `controlProps`와 `ref` 대신 준다 */
  inputProps: ControlProps & {
    ref: Ref<HTMLInputElement & HTMLTextAreaElement>;
    'data-kasl-too-long': '' | undefined;
  };
  /** 칸 아래에 둔다 */
  notes: ReactNode;
}

/**
 * 공개 화면의 글 칸(문의 양식, 신고 창, 회원 화면, 개인정보 요구)의 글자 수. 관리자 화면의 `TextField`와 같은
 * `useCharacterCount`를 쓴다: 브라우저 `maxLength`로 자르면 붙여 넣은 글의 뒤가 말없이 사라져 잘린 글이 접수된다.
 */
export function usePublicCount({
  value,
  max,
  controlProps,
  inputRef,
  multiline = false,
  errorClassName,
}: PublicCountOptions): PublicCount {
  const t = useKaslT();
  const count = useCharacterCount({ value, max, controlId: controlProps.id });
  const ref = useMergedRef<HTMLInputElement & HTMLTextAreaElement>(inputRef, count?.ref);
  const tooLong = count !== null && count.overBy > 0;
  // 한 줄 칸에서는 한도 안내를 그리지 않으므로 넘침 오류만 가리킨다
  const describedBy = [
    ...(tooLong ? [count.overProps.id] : []),
    ...(count !== null && multiline ? [count.limitProps.id] : []),
    controlProps['aria-describedby'],
  ]
    .filter((each) => each !== undefined)
    .join(' ');
  return {
    inputProps: {
      ...controlProps,
      ref,
      'aria-invalid': tooLong ? true : controlProps['aria-invalid'],
      'aria-describedby': describedBy === '' ? undefined : describedBy,
      'data-kasl-too-long': tooLong ? '' : undefined,
    },
    notes: count !== null && (
      <>
        {multiline && (
          <>
            <p aria-hidden="true" data-kasl-character-count="" className={countClass}>
              {t('kasl.form.count.value', { length: count.length, max: count.max })}
            </p>
            <span {...count.limitProps} hidden>
              {t('kasl.form.count.limit', { max: count.max })}
            </span>
          </>
        )}
        {tooLong && (
          <p {...count.overProps} className={errorClassName}>
            <FieldErrorIcon />
            {t('kasl.form.count.over', { max: count.max, over: count.overBy })}
          </p>
        )}
      </>
    ),
  };
}
