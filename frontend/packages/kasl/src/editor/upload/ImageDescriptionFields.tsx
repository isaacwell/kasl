import { useKaslEditorT } from '../messages/index.ts';
import type { Ref, RefCallback } from 'react';
import { announce } from '../../headless/a11y/live-region.tsx';
import { CheckboxField, RadioGroupField, TextAreaField, TextField } from '../../ui/form.tsx';
import { useEditorHost } from '../host.tsx';
import {
  ALT_PROBLEM_MESSAGE,
  type AltState,
  IMAGE_TEXT_MAX,
  type ImageDescription,
  imageHasText,
} from './alt.ts';

export interface ImageDescriptionFieldsProps {
  value: ImageDescription;
  onChange: (value: ImageDescription) => void;
  /** 오류 문구. 이미지 내용 글이 비었다는 오류(`ALT_PROBLEM_MESSAGE.textMissing`)는 그 칸에, 나머지는 묶음 아래에 보인다 */
  error?: string | undefined;
  /** 라디오 name이 겹치지 않게 */
  name: string;
  /** 오류 때 초점을 옮길 라디오 */
  stateRef?: Ref<HTMLInputElement>;
  /** 처음 열 때 초점을 줄 수 있게 대체 텍스트 칸 ref */
  altRef?: Ref<HTMLInputElement>;
  /** 오류가 났을 때 초점을 옮길 칸에 준다(`useForm`의 `inputRef`). 오류가 보이는 칸을 따라 옮겨 다닌다 */
  inputRef?: RefCallback<HTMLElement> | undefined;
  /**
   * 설명할 이미지의 파일 id. 주면 AI 모듈이 있는 사이트에서 대체 텍스트 제안을 받을 수 있다.
   * 제안은 사람이 [설명 입력란에 넣기]를 눌러야 칸에 들어가고, 넣은 뒤에도 사람이 확인하고 고친다.
   */
  fileId?: string | null | undefined;
  /**
   * 저장할 수 있는 상태. 기본은 셋 모두다. 공개 상태가 없는 종류는 저장하면 바로 공개라 서버가 "설명 요청"을 받지 않으므로
   * `['DESCRIBED', 'DECORATIVE']`를 준다. 하나뿐이면(로고: `['DESCRIBED']`) 묻지 않고 대체 텍스트 칸만 보인다
   * (글자나 도표가 있는지도 묻지 않는다. 로고의 글자는 대체 텍스트가 모두 옮긴다).
   */
  states?: readonly AltState[];
}

const STATES: readonly AltState[] = ['DESCRIBED', 'DECORATIVE', 'REQUESTED'];

/**
 * 이미지 설명 입력: 대체 텍스트 입력 / 장식용 / 설명 요청 중 하나 + "이미지에 글자나 도표가 있음".
 * 체크하면 이미지 내용을 글로 입력하는 칸이 나타나고 필수다 (WCAG 1.4.5). 체크를 풀어도 적은 글은 `value`에 남아 다시 체크하면
 * 나타난다. 저장할 값은 `savedDescription`이 만든다. 장식용은 내용이 없는 이미지라 체크하지 못한다.
 * 이미지를 볼 수 없는 관리자도 "설명 요청"으로 저장할 수 있다. 저장할 수 없는 상태는 `states`로 뺀다.
 * 대체 텍스트 칸은 다른 상태에서도 숨기지 않고 `disabled`로 둔다(화면 구성이 바뀌지 않게).
 */
export function ImageDescriptionFields({
  value,
  onChange,
  error,
  name,
  stateRef,
  altRef,
  inputRef,
  fileId,
  states = STATES,
}: ImageDescriptionFieldsProps) {
  const t = useKaslEditorT();
  const { AltTextSuggest, accessibility } = useEditorHost();
  const advice = accessibility === 'advice';
  /** 저장할 수 있는 상태가 대체 텍스트뿐이라 묻지 않는지 */
  const only = states.length === 1 && states[0] === 'DESCRIBED';
  const described = only || value.altState === 'DESCRIBED';
  const labels = {
    DESCRIBED: [t('kasl.altFields.described'), t('kasl.altFields.describedHelp')],
    DECORATIVE: [t('kasl.altFields.decorative'), t('kasl.altFields.decorativeHelp')],
    REQUESTED: [t('kasl.altFields.requested'), t('kasl.altFields.requestedHelp')],
  } as const;
  const decorative = !only && value.altState === 'DECORATIVE';
  const hasText = imageHasText(value);
  /** 입력했지만 지금 상태로는 저장하지 않는 글이 있는지 */
  const isUnsaved = (description: ImageDescription) =>
    description.longDescription.trim() !== '' && !imageHasText(description);
  const change = (next: ImageDescription) => {
    if (isUnsaved(next) && !isUnsaved(value)) announce(t('kasl.altFields.text.unsaved'));
    onChange(next);
  };
  const textError = error !== undefined && error === t(ALT_PROBLEM_MESSAGE.textMissing);
  const otherError = textError ? undefined : error;
  const firstRef = textError ? undefined : inputRef;
  const stateInputRef = stateRef ?? firstRef;
  const altInputRef = altRef ?? (only ? firstRef : undefined);
  return (
    <div className="flex flex-col gap-4">
      {!only && (
        <RadioGroupField
          label={t('kasl.altFields.state')}
          help={t('kasl.altFields.stateHelp')}
          required
          name={name}
          value={value.altState ?? ''}
          error={otherError}
          options={states.map((state) => ({
            value: state,
            label: labels[state][0],
            help: labels[state][1],
          }))}
          {...(stateInputRef === undefined ? {} : { inputRef: stateInputRef })}
          onChange={(next) => {
            change({ ...value, altState: states.find((state) => state === next) ?? null });
          }}
        />
      )}
      {AltTextSuggest !== null && fileId !== undefined && fileId !== null && (
        <AltTextSuggest
          fileId={fileId}
          onUse={({ alt, longDescription }) => {
            // 옮길 글자나 도표가 없다는 제안이면 사람이 이미 적은 이미지 내용은 그대로 둔다
            onChange(
              longDescription === ''
                ? { ...value, altState: 'DESCRIBED', alt }
                : { altState: 'DESCRIBED', alt, longDescription, hasText: true },
            );
          }}
          onRequest={
            states.includes('REQUESTED')
              ? () => {
                  onChange({ ...value, altState: 'REQUESTED' });
                }
              : undefined
          }
        />
      )}
      <TextField
        label={t('kasl.altFields.alt')}
        help={t(
          !described
            ? 'kasl.altFields.altDisabledHelp'
            : !only && hasText
              ? 'kasl.altFields.altHelp.withText'
              : advice
                ? 'kasl.altFields.altHelp.advice'
                : 'kasl.altFields.altHelp',
        )}
        required={described}
        disabled={!described}
        autoComplete="off"
        value={value.alt}
        error={only ? otherError : undefined}
        {...(altInputRef === undefined ? {} : { inputRef: altInputRef })}
        onChange={(alt) => {
          onChange(only ? { ...value, altState: 'DESCRIBED', alt } : { ...value, alt });
        }}
      />
      {!only && (
        <CheckboxField
          label={t('kasl.altFields.hasText')}
          help={t(decorative ? 'kasl.altFields.hasTextDisabledHelp' : 'kasl.altFields.hasTextHelp')}
          disabled={decorative}
          value={hasText}
          onChange={(next) => {
            change({ ...value, hasText: next });
          }}
        />
      )}
      {!only && isUnsaved(value) && (
        <p className="text-text-muted text-help" data-kasl-image-text-unsaved="">
          {t('kasl.altFields.text.unsaved')}
        </p>
      )}
      {!only && hasText && (
        <TextAreaField
          label={t('kasl.altFields.text')}
          help={t('kasl.altFields.textHelp')}
          moreHelp={t('kasl.altFields.textHelp.more')}
          autoComplete="off"
          required={!advice}
          maxLength={IMAGE_TEXT_MAX.longDescription}
          value={value.longDescription}
          error={textError ? error : undefined}
          {...(textError && inputRef !== undefined ? { inputRef } : {})}
          onChange={(longDescription) => {
            // 글을 모두 지워도 칸이 사라지지 않게 체크를 값으로 적는다
            onChange({ ...value, longDescription, hasText: true });
          }}
        />
      )}
    </div>
  );
}
