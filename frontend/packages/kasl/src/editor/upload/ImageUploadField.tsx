import { useKaslEditorT } from '../messages/index.ts';
import {
  type ReactNode,
  type Ref,
  type RefCallback,
  useEffect,
  useId,
  useReducer,
  useRef,
  useState,
} from 'react';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { announce, useSteppedAnnounce } from '../../headless/a11y/live-region.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { RadioGroupField } from '../../ui/form.tsx';
import { FieldError, labelClass, RequiredMark } from '../../ui/form.tsx';
import { Button } from '../../ui/Button.tsx';
import { Notice } from '../../ui/Alert.tsx';
import type { AltState } from './alt.ts';
import { ImageDescriptionFields } from './ImageDescriptionFields.tsx';
import {
  DEFAULT_IMAGE_LIMITS,
  type ImageCodec,
  type ImageHeader,
  type ImageLimits,
  browserCodec,
  convertImage,
  precheckImage,
  readImageHeader,
  recommendedWidth,
  shrinkImage,
  storedHeight,
} from './image-file.ts';
import {
  INITIAL_IMAGE_UPLOAD,
  type ImageNote,
  type RejectReason,
  imageUploadReducer,
  isBusy,
  rejectReasonOf,
} from './image-upload-state.ts';
import { FilePicker, useFormatBytes } from './parts.tsx';
import {
  type FocalPoint,
  type ImageFieldValue,
  type ImageSlotInfo,
  type UploadErrorCode,
  type UploadImage,
  uploadErrorCode,
} from './types.ts';

/** 파일 선택 창에 보일 형식. HEIC·AVIF는 적지 않는다: iOS가 고를 때 JPEG로 바꿔 준다 */
export const IMAGE_ACCEPT = 'image/jpeg,image/png,image/webp,image/gif';

const FOCAL_POINTS: readonly FocalPoint[] = ['center', 'top', 'bottom', 'left', 'right'];
/** 진행률을 알리는 단계(%). 매번 읽지 않는다 */
const PROGRESS_STEPS = [25, 50, 75] as const;

export interface ImageUploadFieldProps {
  label: string;
  /** 저장하려면 꼭 있어야 하는 이미지면 이름 옆에 "(필수)"를 보인다. 검사는 바깥 폼이 한다 */
  required?: boolean;
  /** 이 칸에 무엇을 올리는지의 도움말. 이름 바로 아래, 크기·형식 안내 앞에 보인다 */
  help?: ReactNode;
  slot: ImageSlotInfo;
  value: ImageFieldValue;
  onChange: (value: ImageFieldValue) => void;
  upload: UploadImage;
  /** 설명 묶음의 오류(바깥 폼의 검증 결과) */
  descriptionError?: string | undefined;
  /** 이미지의 상태 표시(글자). 관리자 화면이 넣는다 */
  statuses?: ReactNode;
  /** 기준점 선택을 보일지. 기본은 `slot.aspect`가 있을 때만 */
  focalPoint?: boolean;
  /**
   * 설명(대체 텍스트·장식용·설명 요청) 칸을 보일지. 기본 true.
   * 대체 텍스트를 서버가 다른 값으로 만드는 자리(웹 접근성 인증마크)만 false로 두고, 화면에 그 까닭을 적는다
   */
  description?: boolean;
  /** 저장할 수 있는 설명 상태(`ImageDescriptionFields`의 `states`). 기본은 셋 모두 */
  descriptionStates?: readonly AltState[];
  /** 열자마자 처리할 파일(에디터에 화면 캡처를 붙여 넣었을 때) */
  initialFile?: File;
  /** 원본 한도. 기본은 `standard`의 값(`DEFAULT_IMAGE_LIMITS`) */
  limits?: ImageLimits;
  /** 파일 선택 버튼 ref (대화상자의 처음 초점) */
  pickRef?: Ref<HTMLButtonElement>;
  /** 오류가 났을 때 초점을 옮길 자리(`useForm`의 `inputRef`): 이미지가 없으면 파일 선택 버튼, 있으면 오류가 보이는 설명 칸 */
  inputRef?: RefCallback<HTMLElement>;
  /** 파일을 처리하거나 올리는 중인지가 바뀔 때. 끝나기 전에 저장하면 고른 이미지가 빠지므로 바깥 폼이 저장을 멈추는 데 쓴다 */
  onBusyChange?: (busy: boolean) => void;
  /** 브라우저 변환기. 테스트에서 바꾼다 */
  codec?: ImageCodec;
}

const FOCAL_LABEL = {
  center: 'kasl.imageField.focal.center',
  top: 'kasl.imageField.focal.top',
  bottom: 'kasl.imageField.focal.bottom',
  left: 'kasl.imageField.focal.left',
  right: 'kasl.imageField.focal.right',
} as const;

const NOTE_ORDER: readonly ImageNote[] = ['shrunk', 'converted', 'firstFrameOnly', 'small'];

/**
 * 이미지 한 장을 올리는 칸.
 *
 * - 고르기: 버튼(파일 선택 창)과 끌어 놓기. JPEG·PNG·WebP·GIF를 받고 WebP·GIF는 브라우저가 JPEG·PNG로 바꾼다.
 * - 미리 보는 검사(형식, 원본 한도, 인터레이스, 세로 상한)는 안내일 뿐이고 최종 판단은 서버가 한다.
 *   한도를 넘으면 거부 안내와 [줄여서 업로드]를 보이고, **누를 때만** 줄인다.
 * - 진행 단계, 거부 사유, 결과는 글자와 `aria-live`로 알린다. 파일 이름·크기·상태도 글자다.
 * - 설명은 대체 텍스트 입력 / 장식용 / 설명 요청 중 하나를 고른다.
 * - 기준점은 끌기 대신 선택지(라디오)로 고른다. 화살표 키로 바꾼다 (KWCAG 6.1.1).
 */
export function ImageUploadField({
  label,
  required = false,
  help,
  slot,
  value,
  onChange,
  upload,
  descriptionError,
  statuses,
  focalPoint,
  description = true,
  descriptionStates,
  initialFile,
  limits = DEFAULT_IMAGE_LIMITS,
  pickRef,
  inputRef,
  onBusyChange,
  codec = browserCodec,
}: ImageUploadFieldProps) {
  const t = useKaslEditorT();
  const locale = useLocale();
  const formatBytes = useFormatBytes();
  // 이미지가 있으면 오류는 설명 칸에 보인다
  const buttonRef = pickRef ?? (value.image === null ? inputRef : undefined);
  const baseId = useId();
  const helpId = `${baseId}-help`;
  const [state, dispatch] = useReducer(imageUploadReducer, INITIAL_IMAGE_UPLOAD);
  const { status, notes } = state;
  const busy = isBusy(status);
  /** 거부 안내 문구. 거부할 때의 파일 정보(화소 수, 저장 세로)로 만든다 */
  const [rejectMessage, setRejectMessage] = useState('');
  /** 여러 파일을 한꺼번에 놓아 첫 파일만 받았는지 */
  const [onlyOne, setOnlyOne] = useState(false);

  const rootRef = useRef<HTMLDivElement>(null);
  /** 진행 중인 작업. 새로 시작하거나 취소하면 앞의 것은 결과를 버린다 */
  const job = useRef<{ controller: AbortController } | null>(null);
  /** 한도 초과로 거부한 파일. [줄여서 업로드]가 쓴다 */
  const rejected = useRef<{ file: File; header: ImageHeader } | null>(null);
  const notifyBusy = useRef(onBusyChange);
  useEffect(() => {
    notifyBusy.current = onBusyChange;
  }, [onBusyChange]);
  useEffect(() => {
    notifyBusy.current?.(busy);
  }, [busy]);
  const latest = useRef({ value, onChange });
  const cancelRef = useRef<HTMLButtonElement>(null);
  const shrinkRef = useRef<HTMLButtonElement>(null);
  const focusAfterRender = useFocusAfterRender();
  useEffect(() => {
    latest.current = { value, onChange };
  }, [value, onChange]);

  const rejectText = (reason: RejectReason, header: ImageHeader | null): string => {
    switch (reason) {
      case 'bytes':
        return t('kasl.imageField.reject.bytes', { limit: formatBytes(limits.maxBytes) });
      case 'pixels':
        return t('kasl.imageField.reject.pixels', {
          limit: formatNumber(
            header?.format === 'jpeg' ? limits.jpegPixels : limits.pngPixels,
            locale,
          ),
        });
      case 'progressivePixels':
        return t('kasl.imageField.reject.progressivePixels', {
          limit: formatNumber(limits.progressiveJpegPixels, locale),
        });
      case 'tooTall':
        return t('kasl.imageField.reject.tooTall', {
          height: storedHeight(header?.width ?? 0, header?.height ?? 0, slot.storeWidth),
          limit: slot.maxHeight ?? 0,
        });
      case 'interlaced':
        return t('kasl.imageField.reject.interlaced');
      case 'heic':
        return t('kasl.imageField.reject.heic');
      case 'unsupported':
        return t('kasl.imageField.reject.unsupported');
      case 'convertFailed':
        return t('kasl.imageField.reject.convertFailed');
      case 'shrinkFailed':
        return t('kasl.imageField.reject.shrinkFailed');
    }
  };

  const errorText = (code: UploadErrorCode): string => {
    switch (code) {
      case 'blocked':
        return t('kasl.upload.error.blocked');
      case 'scanUnavailable':
        return t('kasl.upload.error.scanUnavailable');
      case 'unscannable':
        return t('kasl.upload.error.unscannable');
      case 'tooTall':
        return slot.maxHeight === undefined
          ? t('kasl.upload.error.tooTallGeneric')
          : t('kasl.upload.error.tooTall', { height: slot.maxHeight });
      case 'overLimit':
        return t('kasl.upload.error.overLimit');
      case 'interlaced':
        return t('kasl.upload.error.interlaced');
      case 'unsupported':
      case 'macro':
        return t('kasl.upload.error.unsupported');
      case 'tooLarge':
        return t('kasl.upload.error.tooLarge', { limit: formatBytes(limits.maxBytes) });
      case 'quotaExceeded':
        return t('kasl.upload.error.quotaExceeded');
      case 'failed':
        return t('kasl.upload.error.failed');
    }
  };

  const noteText = (note: ImageNote): string => {
    switch (note) {
      case 'converted':
        return t('kasl.imageField.note.converted');
      case 'firstFrameOnly':
        return t('kasl.imageField.note.firstFrameOnly');
      case 'small':
        return t('kasl.imageField.note.small', { width: recommendedWidth(slot) });
      case 'shrunk':
        return t('kasl.imageField.note.shrunk');
    }
  };

  /**
   * 단계가 바뀌면 사라지는 버튼([취소], [줄여서 업로드])에 초점이 있으면 파일을 고르는 버튼으로 옮긴다. 이 칸 밖에서 다른 일을 하는
   * 사람의 초점은 옮기지 않는다
   */
  const keepFocus = () => {
    const active = document.activeElement;
    if (active === cancelRef.current || active === shrinkRef.current) {
      focusAfterRender(
        () => rootRef.current?.querySelector<HTMLElement>('[data-kasl-pick]') ?? null,
      );
    }
  };

  /** 거부 사유를 화면과 소리로 알린다 */
  const reject = (name: string, reason: RejectReason, header: ImageHeader | null) => {
    const text = rejectText(reason, header);
    keepFocus();
    dispatch({ type: 'reject', reason });
    setRejectMessage(text);
    announce(`${t('kasl.imageField.reject.title', { name })}. ${text}`, 'assertive');
  };

  /**
   * 파일 한 장을 확인 → (변환) → 올리기까지 보낸다.
   *
   * @param original 사용자가 고른 파일. 이름은 안내에 쓴다
   * @param shrink [줄여서 업로드]로 들어왔는지
   */
  const process = async (original: File, shrink: boolean): Promise<void> => {
    job.current?.controller.abort();
    const controller = new AbortController();
    job.current = { controller };
    const stale = () => controller.signal.aborted;
    const name = original.name;
    const carried: ImageNote[] = [];
    let file = original;

    if (shrink) {
      const pending = rejected.current;
      if (pending === null) return;
      keepFocus();
      dispatch({ type: 'shrink' });
      announce(t('kasl.imageField.stage.shrinking', { name }));
      try {
        file = await shrinkImage(pending.file, pending.header, slot, limits, codec);
      } catch {
        if (!stale()) reject(name, 'shrinkFailed', pending.header);
        return;
      }
      if (stale()) return;
      carried.push('shrunk');
      // 형식이 바뀌었으면(WebP·GIF) 줄이면서 함께 바뀐 것이다
      if (pending.header.format === 'webp' || pending.header.format === 'gif') {
        carried.push('converted');
        if (pending.header.animated) carried.push('firstFrameOnly');
      }
    } else {
      dispatch({ type: 'pick', fileName: name });
      announce(t('kasl.imageField.stage.checking', { name }));
    }
    rejected.current = null;

    let header: ImageHeader;
    try {
      header = await readImageHeader(file);
    } catch {
      if (!stale()) reject(name, 'unsupported', null);
      return;
    }
    if (stale()) return;
    const check = precheckImage(header, file.size, slot, limits);
    if (check.kind !== 'ok') {
      const reason = rejectReasonOf(check) ?? 'unsupported';
      // 줄인 뒤에도 걸리면 다시 줄이라고 하지 않는다
      if (check.kind === 'overLimit' && !shrink) rejected.current = { file, header };
      reject(name, shrink && check.kind === 'overLimit' ? 'shrinkFailed' : reason, header);
      return;
    }

    if (check.convert) {
      dispatch({ type: 'convert' });
      announce(t('kasl.imageField.stage.converting', { name }));
      try {
        file = await convertImage(file, header, codec);
      } catch {
        // WebP·GIF는 원본을 그대로 보내도 서버가 받지 않는다(저장 형식은 JPEG·PNG뿐)
        if (!stale()) reject(name, 'convertFailed', header);
        return;
      }
      if (stale()) return;
      carried.push('converted');
      if (check.animated) carried.push('firstFrameOnly');
    }
    if (check.small) carried.push('small');

    dispatch({ type: 'upload' });
    announce(t('kasl.imageField.stage.uploading', { name }));
    try {
      const image = await upload(file, {
        signal: controller.signal,
        onProgress: (fraction) => {
          if (!stale()) dispatch({ type: 'progress', fraction });
        },
      });
      if (stale()) return;
      const done = NOTE_ORDER.filter((note) => carried.includes(note));
      keepFocus();
      dispatch({ type: 'uploaded', notes: done });
      latest.current.onChange({ ...latest.current.value, image });
      announce(
        [
          t('kasl.imageField.done', { name, width: image.width, height: image.height }),
          ...done.map(noteText),
        ].join(' '),
      );
    } catch (error) {
      if (stale()) return;
      const code = uploadErrorCode(error);
      keepFocus();
      dispatch({ type: 'fail', error: code });
      announce(`${name}: ${errorText(code)}`, 'assertive');
    } finally {
      if (!stale()) job.current = null;
    }
  };

  const start = (files: File[]) => {
    const [first] = files;
    if (first === undefined) return;
    // 여러 장을 놓았으면 첫 장만 받은 것을 선택 버튼 아래에도 남긴다(다음에 고를 때까지)
    setOnlyOne(files.length > 1);
    if (files.length > 1) announce(t('kasl.imageField.onlyOne'));
    void process(first, false);
  };

  const cancel = () => {
    job.current?.controller.abort();
    job.current = null;
    rejected.current = null;
    keepFocus();
    dispatch({ type: 'reset' });
    announce(t('kasl.imageField.canceled'));
  };

  // 부품이 사라지면 올리던 것을 끊는다
  useEffect(
    () => () => {
      job.current?.controller.abort();
    },
    [],
  );

  // 붙여 넣은 화면 캡처처럼 파일을 쥐고 열린 경우: 한 번만 처리한다
  const startedInitial = useRef<File | null>(null);
  useEffect(() => {
    if (initialFile === undefined || startedInitial.current === initialFile) return;
    startedInitial.current = initialFile;
    void process(initialFile, false);
    // 처음 받은 파일로 한 번만 시작한다. process는 렌더마다 새로 만들어지지만 ref만 읽는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialFile]);

  const percent = status.phase === 'uploading' ? Math.round(status.progress * 100) : null;
  useSteppedAnnounce(percent, PROGRESS_STEPS, (step) =>
    t('kasl.imageField.progress', { percent: step }),
  );

  const { image } = value;
  const showFocal = focalPoint ?? slot.aspect !== undefined;
  const stageText =
    status.phase === 'checking'
      ? t('kasl.imageField.stage.checking', { name: status.fileName })
      : status.phase === 'converting'
        ? t('kasl.imageField.stage.converting', { name: status.fileName })
        : status.phase === 'shrinking'
          ? t('kasl.imageField.stage.shrinking', { name: status.fileName })
          : status.phase === 'uploading'
            ? t('kasl.imageField.stage.uploading', { name: status.fileName })
            : null;

  return (
    <div
      ref={rootRef}
      role="group"
      aria-labelledby={`${baseId}-label`}
      className="flex flex-col gap-4"
    >
      <div className="flex flex-col gap-1.5">
        <div id={`${baseId}-label`} className={labelClass}>
          {label}
          {required && <RequiredMark />}
        </div>
        {help}
        <p id={helpId} className="text-text-muted">
          {[
            t('kasl.imageField.help.width', { width: recommendedWidth(slot) }),
            slot.aspect === undefined
              ? null
              : t('kasl.imageField.help.aspect', { aspect: slot.aspect }),
            slot.maxHeight === undefined
              ? null
              : t('kasl.imageField.help.maxHeight', { height: slot.maxHeight }),
            t('kasl.imageField.help.formats'),
          ]
            .filter((text) => text !== null)
            .join(' ')}
        </p>
        <FilePicker
          accept={IMAGE_ACCEPT}
          buttonLabel={image === null ? t('kasl.imageField.pick') : t('kasl.imageField.replace')}
          busy={busy}
          {...(buttonRef === undefined ? {} : { buttonRef })}
          describedBy={helpId}
          onFiles={start}
        >
          {busy && (
            <Button ref={cancelRef} onClick={cancel}>
              {t('kasl.imageField.cancel')}
            </Button>
          )}
        </FilePicker>
        {onlyOne && (
          <p className="text-text-muted" data-kasl-only-one="">
            {t('kasl.imageField.onlyOne')}
          </p>
        )}
      </div>

      {stageText !== null && (
        <div className="flex flex-col gap-1" data-kasl-upload-stage="">
          <p>{stageText}</p>
          {percent !== null && (
            <div
              role="progressbar"
              aria-label={t('kasl.imageField.progressLabel')}
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={percent}
              className="border-line-strong bg-surface-raised h-3 w-full overflow-hidden rounded-full border"
            >
              <div className="bg-primary h-full" style={{ width: `${percent}%` }} />
            </div>
          )}
        </div>
      )}

      {status.phase === 'rejected' && (
        <Notice
          tone="danger"
          title={t('kasl.imageField.reject.title', { name: status.fileName })}
          actions={
            status.canShrink ? (
              <Button
                ref={shrinkRef}
                onClick={() => {
                  const pending = rejected.current;
                  if (pending !== null) void process(pending.file, true);
                }}
              >
                {t('kasl.imageField.shrink')}
              </Button>
            ) : undefined
          }
        >
          {rejectMessage}
        </Notice>
      )}

      {status.phase === 'failed' && (
        <Notice tone="danger" title={t('kasl.imageField.reject.title', { name: status.fileName })}>
          {errorText(status.error)}
        </Notice>
      )}

      {image !== null && (
        <div className="border-line rounded-card flex flex-col gap-2 border p-3" data-kasl-image="">
          {image.previewUrl !== undefined && (
            // 미리보기는 꾸밈이다. 이름·크기·상태는 아래 글자가 전하고 설명은 설명 칸에 있다
            <img
              src={image.previewUrl}
              alt=""
              width={image.width}
              height={image.height}
              // 로고 슬롯의 그림(로고, 인증마크)은 쓰이는 자리와 같이 어두운 테마에서 밝은 배경판 위에 보인다
              className={`bg-surface-raised max-h-48 w-full max-w-sm object-cover ${slot.name === 'logo' ? 'kasl-logo-plate' : ''}`}
              style={
                showFocal && slot.aspect !== undefined
                  ? {
                      aspectRatio: slot.aspect.replace(':', ' / '),
                      objectPosition: value.focalPoint,
                    }
                  : { objectFit: 'contain' }
              }
            />
          )}
          <p className="break-all">
            {t('kasl.imageField.info', {
              name: image.name,
              width: image.width,
              height: image.height,
              size: formatBytes(image.sizeBytes),
            })}
          </p>
          {statuses !== undefined && (
            <p className="flex flex-wrap items-center gap-2">
              <span className="text-text-muted">{t('kasl.imageField.statusLabel')}</span>
              {statuses}
            </p>
          )}
          {notes.length > 0 && (
            <ul className="text-text-muted flex list-disc flex-col gap-1 pl-5">
              {notes.map((note) => (
                <li key={note}>{noteText(note)}</li>
              ))}
            </ul>
          )}
          <div>
            <Button
              size="sm"
              onClick={() => {
                dispatch({ type: 'reset' });
                onChange({ ...value, image: null });
                announce(t('kasl.imageField.removed', { name: image.name }));
                // 버튼이 사라지므로 초점을 파일 선택 버튼으로 옮긴다
                const pick = rootRef.current?.querySelector<HTMLElement>('[data-kasl-pick]');
                if (pick instanceof HTMLElement) focusByCode(pick);
              }}
            >
              {t('kasl.imageField.remove')}
            </Button>
          </div>
        </div>
      )}

      {/* 이미지 설명은 이미지가 있을 때만 필수다: 올리기 전에는 접어 두고 언제 묻는지만 알린다 */}
      {description && image === null && (
        <>
          <p className="text-text-muted text-help">{t('kasl.imageField.descriptionLater')}</p>
          {/* 이미지가 없을 때 바깥에서 준 오류(예: "로고 이미지를 선택해 주세요")는 그대로 보인다 */}
          {descriptionError !== undefined && descriptionError !== '' && (
            <FieldError>{descriptionError}</FieldError>
          )}
        </>
      )}
      {description && image !== null && (
        <ImageDescriptionFields
          name={`${baseId}-alt`}
          value={value.description}
          error={descriptionError}
          fileId={value.image?.fileId}
          inputRef={inputRef}
          {...(descriptionStates === undefined ? {} : { states: descriptionStates })}
          onChange={(next) => {
            onChange({ ...value, description: next });
          }}
        />
      )}

      {showFocal && (
        <RadioGroupField
          label={t('kasl.imageField.focal')}
          help={t('kasl.imageField.focalHelp')}
          name={`${baseId}-focal`}
          value={value.focalPoint}
          options={FOCAL_POINTS.map((point) => ({ value: point, label: t(FOCAL_LABEL[point]) }))}
          onChange={(next) => {
            const point = FOCAL_POINTS.find((candidate) => candidate === next) ?? 'center';
            onChange({ ...value, focalPoint: point });
          }}
        />
      )}
    </div>
  );
}
