import {
  type ReactNode,
  type Ref,
  useCallback,
  useImperativeHandle,
  useMemo,
  useRef,
  useState,
} from 'react';
import { type EditorHost, EditorHostProvider } from '../editor/host.tsx';
import { useKaslEditorT } from '../editor/messages/index.ts';
import {
  ALT_ALWAYS_REQUIRED,
  ALT_PROBLEM_MESSAGE,
  type AltProblem,
  altProblem,
  savedDescription,
} from '../editor/upload/alt.ts';
import { DEFAULT_IMAGE_LIMITS } from '../editor/upload/image-file.ts';
import { ImageUploadField } from '../editor/upload/ImageUploadField.tsx';
import {
  EMPTY_IMAGE_FIELD,
  type ImageFieldValue,
  type ImageSlotInfo,
} from '../editor/upload/types.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { Dialog } from '../ui/Dialog.tsx';
import { FieldError } from '../ui/form.tsx';
import type { MemberApi } from './api.ts';
import type { MemberImageFieldHandle, MemberImageValue } from './MemberImageField.tsx';
import { useMemberT } from './messages/index.ts';
import type { MemberImageSource } from './types.ts';
import { memberImageUpload } from './upload-image.ts';

/*
 * 회원의 이미지 칸. 올리기의 구현과 문구(편집기의 것)가 여기에 딸려 오므로 `MemberImageField`가 화면에 놓일 때 동적으로만 가져온다.
 * 정적으로 가져오면 공개 첫 묶음에 들어가고, 빌드가 그것을 막는다(`kasl()` 플러그인의 `findEditorLeaks`).
 */

/** 회원이 저장할 수 있는 이미지 설명 상태. "설명 요청"은 관리자끼리의 절차라 없다 */
const DESCRIPTION_STATES = ['DESCRIBED', 'DECORATIVE'] as const;

const HOST: EditorHost = { Dialog, AltTextSuggest: null, accessibility: 'advice' };

/** 저장하지 못하는 이유. `busy`는 올리는 중, `required`는 필수인데 이미지가 없음, 나머지는 이미지 설명의 문제다 */
type Problem = 'busy' | 'required' | AltProblem;

function initialFieldValue(
  value: MemberImageValue | null,
  source: MemberImageSource | undefined,
): ImageFieldValue {
  if (value === null) return EMPTY_IMAGE_FIELD;
  return {
    ...EMPTY_IMAGE_FIELD,
    image: {
      fileId: value.fileId,
      name: source?.name ?? '',
      width: source?.width ?? 0,
      height: source?.height ?? 0,
      sizeBytes: source?.sizeBytes ?? 0,
      ...(source === undefined ? {} : { previewUrl: source.url }),
    },
    description: {
      altState: value.altState,
      alt: value.alt ?? '',
      longDescription: value.longDescription ?? '',
    },
  };
}

export interface MemberImageEditorProps {
  label: string;
  api: MemberApi;
  slot: ImageSlotInfo;
  scope: string | undefined;
  maxBytes: number;
  initialValue: MemberImageValue | null;
  /** 이미 붙어 있던 이미지의 미리보기. 받지 못했으면 없다 */
  source: MemberImageSource | undefined;
  required: boolean;
  help?: ReactNode;
  error?: string | undefined;
  onChange?: (() => void) | undefined;
  handleRef: Ref<MemberImageFieldHandle>;
}

export function MemberImageEditor({
  label,
  api,
  slot,
  scope,
  maxBytes,
  initialValue,
  source,
  required,
  help,
  error,
  onChange,
  handleRef,
}: MemberImageEditorProps) {
  const t = useMemberT();
  const tEditor = useKaslEditorT();
  const [value, setValue] = useState(() => initialFieldValue(initialValue, source));
  const [problem, setProblem] = useState<Problem | null>(null);
  const upload = useMemo(() => memberImageUpload(api, slot.name, scope), [api, slot.name, scope]);
  const limits = useMemo(() => ({ ...DEFAULT_IMAGE_LIMITS, maxBytes }), [maxBytes]);
  const busy = useRef(false);
  /** 고칠 곳: 이미지가 없으면 파일 선택 버튼, 있으면 설명 칸 */
  const target = useRef<HTMLElement | null>(null);
  const setTarget = useCallback((element: HTMLElement | null) => {
    target.current = element;
  }, []);

  const handle = useMemo<MemberImageFieldHandle>(() => {
    const text = (found: Problem) =>
      found === 'busy' || found === 'required'
        ? t(`kasl.member.image.${found}`)
        : tEditor(ALT_PROBLEM_MESSAGE[found]);
    const find = (): Problem | null => {
      if (busy.current) return 'busy';
      if (value.image === null) return required ? 'required' : null;
      const found = altProblem(value.description, value.image.name);
      // 회원에게는 꼭 있어야 하는 것만 요구한다. 내용이 설명다운지는 칸의 안내로 알린다(서버와 같은 기준)
      return found !== null && ALT_ALWAYS_REQUIRED.has(found) ? found : null;
    };
    const focus = () => {
      if (target.current !== null) focusByCode(target.current);
    };
    const check = () => {
      const found = find();
      setProblem(found);
      return found === null;
    };
    const refuse = (found: Problem) => {
      setProblem(found);
      announce(text(found), 'assertive');
      focus();
      return null;
    };
    return {
      check,
      focus,
      read: () => {
        const found = find();
        if (found !== null) return refuse(found);
        setProblem(null);
        if (value.image === null) return { image: null };
        const { altState, alt, longDescription } = savedDescription(value.description);
        // 관리자가 설명 요청으로 저장한 이미지는 위의 검사를 지난다. 회원의 저장은 그 상태를 받지 않으므로 다시 고르게 한다
        if (altState !== 'DESCRIBED' && altState !== 'DECORATIVE') return refuse('missingState');
        return { image: { fileId: value.image.fileId, altState, alt, longDescription } };
      },
    };
  }, [t, tEditor, value, required]);
  useImperativeHandle(handleRef, () => handle, [handle]);

  const shown =
    problem === null || problem === 'busy'
      ? error
      : problem === 'required'
        ? t('kasl.member.image.required')
        : tEditor(ALT_PROBLEM_MESSAGE[problem]);
  return (
    <EditorHostProvider host={HOST}>
      <div className="kasl-editor-scope flex flex-col gap-3" data-kasl-member-image="">
        <ImageUploadField
          label={label}
          required={required}
          {...(help === undefined ? {} : { help })}
          slot={slot}
          value={value}
          upload={upload}
          limits={limits}
          focalPoint={false}
          descriptionStates={DESCRIPTION_STATES}
          descriptionError={shown}
          inputRef={setTarget}
          onBusyChange={(next) => {
            busy.current = next;
            if (!next) setProblem((current) => (current === 'busy' ? null : current));
          }}
          onChange={(next) => {
            setValue(next);
            setProblem((current) => (current === 'busy' ? current : null));
            onChange?.();
          }}
        />
        {problem === 'busy' && <FieldError>{t('kasl.member.image.busy')}</FieldError>}
      </div>
    </EditorHostProvider>
  );
}
