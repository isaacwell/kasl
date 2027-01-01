// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ALT_PROBLEM_MESSAGE,
  type Attachment,
  AttachmentList,
  DEFAULT_IMAGE_LIMITS,
  EMPTY_DESCRIPTION,
  EMPTY_IMAGE_FIELD,
  FileDropzone,
  type ImageDescription,
  ImageDescriptionFields,
  type ImageFieldValue,
  type ImageSlotInfo,
  ImageUploadField,
  type ImageUploadFieldProps,
  type UploadDocument,
  UploadError,
  type UploadImage,
  type UploadedImage,
  altProblem,
  savedDescription,
} from '../src/admin/index.ts';
import { expectVisibleText } from './visible-helpers.ts';
import { precheckDocument } from '../src/admin/upload/FileDropzone.tsx';
import type { DecodedImage, ImageCodec } from '../src/editor/upload/image-file.ts';
import {
  INITIAL_IMAGE_UPLOAD,
  type ImageUploadAction,
  type ImageUploadState,
  imageUploadReducer,
  isBusy,
  rejectReasonOf,
} from '../src/editor/upload/image-upload-state.ts';
import { LIVE_REGION_ATTRIBUTE, LiveRegion } from '../src/headless/a11y/live-region.tsx';
import { kaslAdminI18n } from '../src/admin/messages/index.ts';
import {
  fileOf,
  gifBytes,
  heicBytes,
  jpegBytes,
  pngBytes,
  webpBytes,
  withSize,
} from './upload-fixtures.ts';

beforeEach(() => {
  render(<LiveRegion />);
});

afterEach(() => {
  cleanup();
  document.querySelector(`[${LIVE_REGION_ATTRIBUTE}]`)?.remove();
});

const liveText = () => document.querySelector(`[${LIVE_REGION_ATTRIBUTE}]`)?.textContent ?? '';

const HERO: ImageSlotInfo = { name: 'hero', displayWidth: 1280, storeWidth: 2560, aspect: '16:9' };
const CONTENT: ImageSlotInfo = {
  name: 'content',
  displayWidth: 760,
  storeWidth: 1520,
  maxHeight: 4096,
};

describe('altProblem: 이미지 설명 규칙', () => {
  const described = (alt: string): ImageDescription => ({
    altState: 'DESCRIBED',
    alt,
    longDescription: '',
  });

  it('상태를 고르지 않으면 저장할 수 없다', () => {
    expect(altProblem(EMPTY_DESCRIPTION)).toBe('missingState');
  });

  it('장식용과 설명 요청은 대체 텍스트가 없어도 된다', () => {
    expect(altProblem({ ...EMPTY_DESCRIPTION, altState: 'DECORATIVE' })).toBeNull();
    expect(altProblem({ ...EMPTY_DESCRIPTION, altState: 'REQUESTED' })).toBeNull();
  });

  it('빈 값, "이미지"·"사진" 같은 값, 파일 이름은 거부한다', () => {
    expect(altProblem(described('   '))).toBe('empty');
    expect(altProblem(described('사진'))).toBe('generic');
    expect(altProblem(described(' Image '))).toBe('generic');
    expect(altProblem(described('poster-2026.png'))).toBe('fileName');
    expect(altProblem(described('IMG_0042'), 'IMG_0042.jpg')).toBe('fileName');
  });

  it('내용을 적은 설명은 통과한다', () => {
    expect(altProblem(described('2026년 정기 총회 포스터'), 'poster.png')).toBeNull();
  });

  it('문제마다 오류 문구가 있다', () => {
    for (const key of Object.values(ALT_PROBLEM_MESSAGE)) {
      expect(kaslAdminI18n.t('ko', key)).not.toBe(key);
      expect(kaslAdminI18n.t('en', key)).not.toBe(key);
    }
  });
});

describe('imageUploadReducer: 이미지 올리기의 상태 전이', () => {
  const run = (...actions: ImageUploadAction[]): ImageUploadState =>
    actions.reduce(imageUploadReducer, INITIAL_IMAGE_UPLOAD);
  const pick: ImageUploadAction = { type: 'pick', fileName: 'a.jpg' };

  it('고름 → 확인 → 올리기 → 완료: 쉬는 상태로 돌아가고 안내를 남긴다', () => {
    const state = run(pick, { type: 'upload' }, { type: 'uploaded', notes: ['small'] });

    expect(state).toEqual({ status: { phase: 'idle' }, notes: ['small'] });
  });

  it('확인 → 변환 → 올리기 (WebP·GIF)', () => {
    expect(run(pick, { type: 'convert' }).status.phase).toBe('converting');
    expect(run(pick, { type: 'convert' }, { type: 'upload' }).status).toEqual({
      phase: 'uploading',
      fileName: 'a.jpg',
      progress: 0,
    });
  });

  it('한도 초과로 거부하면 줄여서 올리기를 할 수 있다', () => {
    const state = run(pick, { type: 'reject', reason: 'pixels' });

    expect(state.status).toEqual({
      phase: 'rejected',
      fileName: 'a.jpg',
      reason: 'pixels',
      canShrink: true,
    });
    expect(imageUploadReducer(state, { type: 'shrink' }).status.phase).toBe('shrinking');
  });

  it('형식·인터레이스·세로 초과로 거부하면 줄여서 올리기를 할 수 없다', () => {
    for (const reason of ['heic', 'interlaced', 'unsupported', 'tooTall'] as const) {
      const state = run(pick, { type: 'reject', reason });

      expect(state.status).toMatchObject({ phase: 'rejected', canShrink: false });
      expect(imageUploadReducer(state, { type: 'shrink' })).toBe(state);
    }
  });

  it('줄이기에 실패하면 다시 줄이라고 하지 않는다', () => {
    const state = run(
      pick,
      { type: 'reject', reason: 'bytes' },
      { type: 'shrink' },
      { type: 'reject', reason: 'shrinkFailed' },
    );

    expect(state.status).toMatchObject({ reason: 'shrinkFailed', canShrink: false });
  });

  it('올리는 중에만 진행률을 받고, 뒤로 가지 않는다', () => {
    const uploading = run(pick, { type: 'upload' }, { type: 'progress', fraction: 0.6 });

    expect(uploading.status).toMatchObject({ progress: 0.6 });
    expect(imageUploadReducer(uploading, { type: 'progress', fraction: 0.2 }).status).toMatchObject(
      { progress: 0.6 },
    );
    expect(run(pick, { type: 'progress', fraction: 0.5 }).status.phase).toBe('checking');
  });

  it('서버가 거부하면 실패 상태가 되고 이유를 쥔다', () => {
    const state = run(pick, { type: 'upload' }, { type: 'fail', error: 'blocked' });

    expect(state.status).toEqual({ phase: 'failed', fileName: 'a.jpg', error: 'blocked' });
  });

  it('취소한 뒤 늦게 온 결과는 무시한다', () => {
    const idle = run(pick, { type: 'upload' }, { type: 'reset' });

    expect(imageUploadReducer(idle, { type: 'uploaded', notes: [] })).toBe(idle);
    expect(imageUploadReducer(idle, { type: 'fail', error: 'failed' })).toBe(idle);
    expect(imageUploadReducer(idle, { type: 'reject', reason: 'heic' })).toBe(idle);
  });

  it('새 파일을 고르면 앞의 안내와 오류를 지우고 다시 시작한다', () => {
    const failed = run(pick, { type: 'upload' }, { type: 'fail', error: 'failed' });

    expect(imageUploadReducer(failed, { type: 'pick', fileName: 'b.png' })).toEqual({
      status: { phase: 'checking', fileName: 'b.png' },
      notes: [],
    });
  });

  it('확인·변환·줄이기·올리기 중에는 새 파일을 받지 않는다', () => {
    expect(isBusy(run(pick).status)).toBe(true);
    expect(isBusy(run(pick, { type: 'upload' }).status)).toBe(true);
    expect(isBusy(run(pick, { type: 'reject', reason: 'heic' }).status)).toBe(false);
    expect(isBusy(INITIAL_IMAGE_UPLOAD.status)).toBe(false);
  });

  it('사전 검사 결과를 거부 이유로 바꾼다', () => {
    expect(
      rejectReasonOf({ kind: 'ok', convert: false, animated: false, small: false }),
    ).toBeNull();
    expect(rejectReasonOf({ kind: 'overLimit', reason: 'bytes' })).toBe('bytes');
    expect(rejectReasonOf({ kind: 'tooTall', storedHeight: 5000, maxHeight: 4096 })).toBe(
      'tooTall',
    );
  });
});

describe('ImageDescriptionFields', () => {
  function Fields({ error }: { error?: string }) {
    const [value, setValue] = useState(EMPTY_DESCRIPTION);
    return <ImageDescriptionFields name="alt" value={value} error={error} onChange={setValue} />;
  }

  it('세 선택지가 필수 라디오 묶음으로 읽히고, 대체 텍스트 칸은 "입력"을 골랐을 때만 쓸 수 있다', () => {
    render(<Fields />);
    const group = screen.getByRole('radiogroup', { name: /이미지 설명/ });
    const alt = screen.getByRole('textbox', { name: /대체 텍스트/ });

    expect(group.getAttribute('aria-required')).toBe('true');
    expect(within(group).getAllByRole('radio')).toHaveLength(3);
    expect(alt).toHaveProperty('disabled', true);

    fireEvent.click(within(group).getByRole('radio', { name: '대체 텍스트 입력' }));

    expect(alt).toHaveProperty('disabled', false);
  });

  it('설명 요청의 도움말에 공개할 수 없다는 것이 적혀 있다', () => {
    render(<Fields />);
    const requested = screen.getByRole('radio', { name: '설명 요청' });
    const help = document.getElementById(requested.getAttribute('aria-describedby') ?? '');

    expect(help?.textContent).toContain('공개할 수 없습니다');
  });

  it('저장할 수 있는 상태만 선택지로 보인다', () => {
    render(
      <ImageDescriptionFields
        name="alt"
        value={EMPTY_DESCRIPTION}
        states={['DESCRIBED', 'DECORATIVE']}
        onChange={() => undefined}
      />,
    );

    expect(screen.getAllByRole('radio')).toHaveLength(2);
    expect(screen.queryByRole('radio', { name: '설명 요청' })).toBeNull();
  });

  it('상태가 하나뿐이면 묻지 않고 대체 텍스트 칸만 보이며, 오류는 그 칸에 붙는다', () => {
    const onChange = vi.fn();
    render(
      <ImageDescriptionFields
        name="alt"
        value={EMPTY_DESCRIPTION}
        states={['DESCRIBED']}
        error="대체 텍스트를 입력해 주세요."
        onChange={onChange}
      />,
    );
    const alt = screen.getByRole('textbox', { name: /대체 텍스트/ });

    expect(screen.queryByRole('radio')).toBeNull();
    expect(alt).toHaveProperty('disabled', false);
    expect(alt.getAttribute('aria-invalid')).toBe('true');
    fireEvent.change(alt, { target: { value: '데모문화재단' } });
    expect(onChange).toHaveBeenCalledWith({
      ...EMPTY_DESCRIPTION,
      altState: 'DESCRIBED',
      alt: '데모문화재단',
    });
  });

  it('오류 문구가 묶음에 연결된다', () => {
    render(<Fields error="이미지 설명을 고르지 않았습니다." />);
    const group = screen.getByRole('radiogroup');
    const described = (group.getAttribute('aria-describedby') ?? '').split(' ');

    expect(group.getAttribute('aria-invalid')).toBe('true');
    expect(described.map((id) => document.getElementById(id)?.textContent).join(' ')).toContain(
      '이미지 설명을 고르지 않았습니다.',
    );
  });

  describe('이미지에 글자나 도표가 있음', () => {
    const NAME = '이미지에 글자나 도표가 있음';
    const POSTER: ImageDescription = {
      altState: 'DESCRIBED',
      alt: '봄 음악회 포스터',
      longDescription: '4월 5일 오후 3시',
    };
    /** 마지막으로 바뀐 값을 함께 돌려준다 */
    function renderFields(initial: ImageDescription, error?: string) {
      const last = { value: initial };
      function Stateful() {
        const [value, setValue] = useState(initial);
        return (
          <ImageDescriptionFields
            name="alt"
            value={value}
            error={error}
            onChange={(next) => {
              last.value = next;
              setValue(next);
            }}
          />
        );
      }
      render(<Stateful />);
      return last;
    }
    const box = () => screen.getByRole<HTMLInputElement>('checkbox', { name: NAME });
    const content = () => screen.queryByRole('textbox', { name: /^이미지 내용을 글로 입력/ });

    it('체크했을 때만 이미지 내용 칸이 나타나고 필수다. 글을 모두 지워도 칸은 남는다', () => {
      const last = renderFields({ ...POSTER, longDescription: '' });
      expect(box().checked).toBe(false);
      expect(content()).toBeNull();
      expect(altProblem(last.value)).toBeNull();

      fireEvent.click(box());
      expect(content()).toHaveProperty('required', true);
      expect(altProblem(last.value)).toBe('textMissing');

      fireEvent.change(content()!, { target: { value: '4월' } });
      expect(altProblem(last.value)).toBeNull();
      fireEvent.change(content()!, { target: { value: '' } });
      expect(content()).not.toBeNull();
      expect(altProblem(last.value)).toBe('textMissing');
    });

    it('저장된 글이 있으면 체크된 채로 열린다. 체크를 풀면 저장되지 않는다고 알리고, 다시 체크하면 글이 돌아온다', () => {
      const last = renderFields(POSTER);
      expect(box().checked).toBe(true);
      expect(screen.queryByText(/저장되지 않습니다/)).toBeNull();

      fireEvent.click(box());
      expect(content()).toBeNull();
      expect(document.querySelector('[data-kasl-image-text-unsaved]')?.textContent).toContain(
        '저장되지 않습니다',
      );
      expect(savedDescription(last.value).longDescription).toBe('');

      fireEvent.click(box());
      expect(content()).toHaveProperty('value', '4월 5일 오후 3시');
      expect(savedDescription(last.value).longDescription).toBe('4월 5일 오후 3시');
    });

    it('장식용이면 체크할 수 없고 이미지 내용을 저장하지 않는다', () => {
      const last = renderFields(POSTER);
      fireEvent.click(screen.getByRole('radio', { name: '장식용 이미지' }));

      expect(box().disabled).toBe(true);
      expect(box().checked).toBe(false);
      expect(content()).toBeNull();
      expect(altProblem({ ...last.value, hasText: true, longDescription: '' })).toBeNull();
      expect(savedDescription(last.value)).toEqual({
        altState: 'DECORATIVE',
        alt: '',
        longDescription: '',
      });
    });

    it('이미지 내용이 비었다는 오류는 묶음이 아니라 그 칸에 붙는다', () => {
      renderFields(
        { ...POSTER, longDescription: '', hasText: true },
        '이미지 내용을 글로 입력해 주세요. 이미지에 글자나 도표가 없으면 "이미지에 글자나 도표가 있음"의 체크를 해제해 주세요.',
      );
      expect(content()?.getAttribute('aria-invalid')).toBe('true');
      expect(screen.getByRole('radiogroup').getAttribute('aria-invalid')).not.toBe('true');
    });

    it('체크하면 대체 텍스트에는 무엇을 담은 이미지인지만 짧게 적으라고 한다: 같은 내용을 두 번 적지 않게', () => {
      renderFields({ ...POSTER, longDescription: '' });
      const alt = () => screen.getByRole('textbox', { name: /^대체 텍스트/ });
      const brief = /^무엇을 담은 이미지인지만 짧게 입력합니다/;
      expect(
        screen.queryByRole('textbox', { name: /^대체 텍스트/, description: brief }),
      ).toBeNull();

      fireEvent.click(box());
      expect(screen.getByRole('textbox', { name: /^대체 텍스트/, description: brief })).toBe(alt());
    });

    it('대체 텍스트만 받는 자리(로고)는 묻지 않는다', () => {
      render(
        <ImageDescriptionFields
          name="alt"
          value={EMPTY_DESCRIPTION}
          states={['DESCRIBED']}
          onChange={() => undefined}
        />,
      );
      expect(screen.queryByRole('checkbox')).toBeNull();
      expect(content()).toBeNull();
    });
  });
});

/** 가짜 변환기: 받은 크기 그대로(또는 요청한 크기로) 작은 PNG·JPEG 머리를 돌려준다 */
function fakeCodec(source: { width: number; height: number }): ImageCodec {
  return {
    decode: () =>
      Promise.resolve<DecodedImage>({
        ...source,
        source: {} as CanvasImageSource,
        close: () => undefined,
      }),
    encode: (_image, width, height, type) =>
      Promise.resolve(
        new Blob(
          [
            (type === 'image/png'
              ? pngBytes(width, height)
              : jpegBytes(width, height)) as Uint8Array<ArrayBuffer>,
          ],
          { type },
        ),
      ),
  };
}

function uploaded(file: File, patch: Partial<UploadedImage> = {}): UploadedImage {
  return { fileId: 'f_1', name: file.name, width: 2000, height: 1000, sizeBytes: 5000, ...patch };
}

function Field(props: Partial<ImageUploadFieldProps> & { upload: UploadImage }) {
  const [value, setValue] = useState<ImageFieldValue>(EMPTY_IMAGE_FIELD);
  return (
    <>
      <ImageUploadField
        label="대표 이미지"
        slot={HERO}
        value={value}
        onChange={setValue}
        {...props}
      />
      <output data-testid="value">{JSON.stringify(value)}</output>
    </>
  );
}

const fileInput = () => document.querySelector<HTMLInputElement>('input[type="file"]')!;
const pickFile = (file: File) => {
  fireEvent.change(fileInput(), { target: { files: [file] } });
};
const fieldValue = () => JSON.parse(screen.getByTestId('value').textContent) as ImageFieldValue;

describe('ImageUploadField', () => {
  it('슬롯의 권장 크기와 받는 형식을 안내하고, 파일 선택은 JPEG·PNG·WebP·GIF만 보인다', () => {
    render(<Field upload={vi.fn<UploadImage>()} />);
    const button = screen.getByRole('button', { name: '이미지 파일 선택' });
    const help = document.getElementById(button.getAttribute('aria-describedby') ?? '');

    expect(help?.textContent).toContain('가로 2560px 이상');
    expect(help?.textContent).toContain('권장 비율 16:9');
    expect(help?.textContent).toContain('움직이는 GIF는 첫 장면만');
    expect(fileInput().accept).toBe('image/jpeg,image/png,image/webp,image/gif');
  });

  it('필수인 칸은 이름에 (필수)를 적고, 도움말을 이름과 파일 선택 사이에 둔다', () => {
    render(
      <Field upload={vi.fn<UploadImage>()} required help={<p>받은 파일을 그대로 올립니다.</p>} />,
    );
    const label = screen.getByText(/^대표 이미지/);
    const help = screen.getByText('받은 파일을 그대로 올립니다.');
    const button = screen.getByRole('button', { name: '이미지 파일 선택' });

    expect(label.textContent).toContain('(필수)');
    expect(label.compareDocumentPosition(help) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(help.compareDocumentPosition(button) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('JPEG를 고르면 그대로 올리고, 이름·크기를 글자로 보이며 결과를 알린다', async () => {
    const file = fileOf(jpegBytes(4000, 2000), '총회.jpg', 'image/jpeg');
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} />);

    pickFile(file);

    await screen.findByText(/총회\.jpg, 가로 2000px, 세로 1000px, 4.9 KB/);
    expect(upload).toHaveBeenCalledOnce();
    expect(upload.mock.calls[0]![0]).toBe(file);
    expect(fieldValue().image).toMatchObject({ fileId: 'f_1' });
    await waitFor(() => {
      expect(liveText()).toContain('총회.jpg를 업로드했습니다. 가로 2000px, 세로 1000px.');
    });
    expect(screen.getByRole('button', { name: '다른 이미지로 교체' })).toBeTruthy();
  });

  it('여러 파일을 한꺼번에 놓으면 첫 파일만 올리고, 첫 파일만 받았다고 화면에도 보인다', async () => {
    const first = fileOf(jpegBytes(4000, 2000), '총회.jpg', 'image/jpeg');
    const second = fileOf(jpegBytes(4000, 2000), '수련회.jpg', 'image/jpeg');
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} />);

    fireEvent.change(fileInput(), { target: { files: [first, second] } });

    await screen.findByText(/총회\.jpg, 가로 2000px/);
    expect(upload).toHaveBeenCalledOnce();
    expectVisibleText('이미지는 한 번에 하나만 업로드합니다. 첫 번째 파일만 받았습니다.');
  });

  it('올리는 동안 단계와 진행 막대가 보이고 새 파일을 받지 않으며, 취소할 수 있다', async () => {
    let context: Parameters<UploadImage>[1] | undefined;
    const upload = vi.fn<UploadImage>(
      (_file, received) =>
        new Promise(() => {
          context = received;
        }),
    );
    render(<Field upload={upload} />);

    pickFile(fileOf(pngBytes(3000, 1500), 'a.png'));

    await screen.findByText('a.png: 업로드하는 중입니다.');
    act(() => {
      context?.onProgress?.(0.5);
    });
    expect(
      screen.getByRole('progressbar', { name: '업로드 진행' }).getAttribute('aria-valuenow'),
    ).toBe('50');
    expect(
      screen.getByRole('button', { name: '이미지 파일 선택' }).getAttribute('aria-disabled'),
    ).toBe('true');
    await waitFor(() => {
      expect(liveText()).toContain('50% 업로드했습니다.');
    });

    fireEvent.click(screen.getByRole('button', { name: '업로드 취소' }));

    expect(context?.signal.aborted).toBe(true);
    expect(screen.queryByRole('progressbar')).toBeNull();
    expect(liveText()).toContain('업로드를 취소했습니다.');
  });

  it('WebP는 JPEG로 바꿔 올리고 바꿨다고 알린다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} codec={fakeCodec({ width: 3000, height: 1500 })} />);

    pickFile(fileOf(webpBytes(3000, 1500), '행사.webp', 'image/webp'));

    await screen.findByText('업로드할 수 있는 형식(JPEG 또는 PNG)으로 변환해 업로드했습니다.');
    const sent = upload.mock.calls[0]![0];
    expect(sent.name).toBe('행사.jpg');
    expect(sent.type).toBe('image/jpeg');
  });

  it('움직이는 GIF는 PNG로 바꿔 올리고 첫 장면만 남았다고 알린다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} codec={fakeCodec({ width: 3000, height: 1500 })} />);

    pickFile(fileOf(gifBytes(3000, 1500, 2), '움직임.gif', 'image/gif'));

    await screen.findByText('움직이는 이미지라 첫 장면만 남았습니다.');
    expect(upload.mock.calls[0]![0].type).toBe('image/png');
    await waitFor(() => {
      expect(liveText()).toContain('첫 장면만 남았습니다.');
    });
  });

  it('변환에 실패하면 올리지 않고 JPEG나 PNG로 바꿔 올리라고 안내한다', async () => {
    const upload = vi.fn<UploadImage>();
    const codec: ImageCodec = {
      decode: () => Promise.reject(new Error('decode')),
      encode: () => Promise.reject(new Error('unused')),
    };
    render(<Field upload={upload} codec={codec} />);

    pickFile(fileOf(webpBytes(100, 100), 'a.webp'));

    await screen.findByText(/이 브라우저에서 형식을 변환하지 못했습니다/);
    expect(upload).not.toHaveBeenCalled();
  });

  it('HEIC는 거부하고 JPEG로 바꿔 올리라고 안내한다(줄여서 올리기 없음)', async () => {
    const upload = vi.fn<UploadImage>();
    render(<Field upload={upload} />);

    pickFile(fileOf(heicBytes(), 'IMG_0001.HEIC', 'image/heic'));

    // 낭독 영역에 같은 안내가 먼저 나올 수 있어, 화면에만 있는 줄이 나올 때까지 기다린다
    await screen.findByText('IMG_0001.HEIC: 업로드하지 않았습니다');
    expect(
      screen.getAllByText(/HEIC 형식은 받지 않습니다. JPEG로 변환해 업로드해 주세요/).length,
    ).toBeGreaterThan(0);
    expect(screen.queryByRole('button', { name: '줄여서 업로드' })).toBeNull();
    expect(upload).not.toHaveBeenCalled();
    await waitFor(() => {
      expect(liveText()).toContain('HEIC 형식은 받지 않습니다');
    });
  });

  it('인터레이스 PNG와 이미지가 아닌 파일은 거부한다', async () => {
    const upload = vi.fn<UploadImage>();
    render(<Field upload={upload} />);

    pickFile(fileOf(pngBytes(100, 100, true), 'a.png'));
    await screen.findByText(/인터레이스 없이 다시 저장해 업로드해 주세요/);

    pickFile(fileOf(new TextEncoder().encode('<svg/>'), 'a.svg'));
    await screen.findByText(/이미지 파일이 아니거나 받지 않는 형식입니다/);
    expect(upload).not.toHaveBeenCalled();
  });

  it('세로가 슬롯 상한을 넘으면 나눠서 올리라고 안내한다', async () => {
    render(<Field upload={vi.fn<UploadImage>()} slot={CONTENT} />);

    pickFile(fileOf(jpegBytes(1520, 6000), '상세.jpg'));

    await screen.findByText(/저장하면 6000px\). 세로 4096px 이하로 나눠서 업로드해 주세요/);
  });

  it('원본 한도를 넘으면 거부하고, 줄여서 올리기를 누를 때만 줄여서 올린다', async () => {
    const upload = vi.fn<UploadImage>((sent) =>
      Promise.resolve(uploaded(sent, { width: 2560, height: 1280 })),
    );
    const codec = fakeCodec({ width: 12_000, height: 6000 });
    const encode = vi.spyOn(codec, 'encode');
    render(<Field upload={upload} codec={codec} />);

    pickFile(fileOf(jpegBytes(12_000, 6000), '큰 사진.jpg', 'image/jpeg'));

    await screen.findByText(/원본의 픽셀 수가 한도\(50,000,000 픽셀\)를 넘습니다/);
    expect(encode).not.toHaveBeenCalled();
    expect(upload).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: '줄여서 업로드' }));

    await screen.findByText('브라우저에서 줄여서 업로드했습니다.');
    expect(encode).toHaveBeenCalledWith(expect.anything(), 2560, 1280, 'image/jpeg');
    expect(upload).toHaveBeenCalledOnce();
    expect(fieldValue().image).toMatchObject({ width: 2560 });
  });

  it('용량 한도를 넘어도 같은 안내가 나온다', async () => {
    render(<Field upload={vi.fn<UploadImage>()} />);

    pickFile(withSize(fileOf(jpegBytes(4000, 2000), 'a.jpg'), DEFAULT_IMAGE_LIMITS.maxBytes + 1));

    await screen.findByText(/원본 용량이 25 MB를 넘습니다/);
    expect(screen.getByRole('button', { name: '줄여서 업로드' })).toBeTruthy();
  });

  it('줄이지 못하면(iOS canvas 한도 등) 다른 프로그램으로 줄이라고 안내한다', async () => {
    const codec: ImageCodec = {
      decode: () => Promise.reject(new Error('too large')),
      encode: () => Promise.reject(new Error('unused')),
    };
    render(<Field upload={vi.fn<UploadImage>()} codec={codec} />);
    pickFile(fileOf(jpegBytes(12_000, 6000), 'a.jpg'));

    fireEvent.click(await screen.findByRole('button', { name: '줄여서 업로드' }));

    await screen.findByText(/이 기기에서는 이미지를 줄이지 못했습니다/);
    expect(screen.queryByRole('button', { name: '줄여서 업로드' })).toBeNull();
  });

  it.each([
    [HERO, 1280],
    [HERO, 2559],
    [CONTENT, 760],
    [CONTENT, 1519],
  ])('경고의 권장 크기는 안내한 수와 같다: %o, 가로 %ipx', async (slot, width) => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field slot={slot} upload={upload} />);
    const guided = /권장 크기: 가로 (\d+)px 이상/.exec(document.body.textContent)?.[1];

    pickFile(fileOf(jpegBytes(width, 400), '작은.jpg'));

    const note = await screen.findByText(/^가로가 권장 크기\(/);
    expect(note.textContent).toContain(`권장 크기(${guided ?? '없음'}px)보다 작아`);
  });

  it('안내한 권장 크기를 지키면 흐리다는 경고가 없다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} />);

    pickFile(fileOf(jpegBytes(2560, 1440), '맞는.jpg'));

    await waitFor(() => {
      expect(fieldValue().image).not.toBeNull();
    });
    expect(screen.queryByText(/흐리게 표시될 수 있습니다/)).toBeNull();
  });

  it('권장 폭보다 좁으면 올리되 흐리게 보일 수 있다고 알린다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} />);

    pickFile(fileOf(jpegBytes(800, 400), '작은.jpg'));

    await screen.findByText('가로가 권장 크기(2560px)보다 작아 흐리게 표시될 수 있습니다.');
    expect(upload).toHaveBeenCalledOnce();
  });

  it.each([
    ['blocked', '보안 검사에서 차단된 파일입니다. 업로드하지 않았습니다.'],
    ['scanUnavailable', '잠시 후 다시 시도해 주세요'],
    ['unscannable', '암호가 걸렸거나 너무 복잡해 검사할 수 없는 파일입니다'],
    ['interlaced', '인터레이스 없이 다시 저장해 업로드해 주세요'],
  ] as const)('서버가 %s로 거부하면 문구로 보이고 바로 알린다', async (code, text) => {
    const upload = vi.fn<UploadImage>(() => Promise.reject(new UploadError(code)));
    render(<Field upload={upload} />);

    pickFile(fileOf(jpegBytes(4000, 2000), 'a.jpg'));

    await screen.findByText(new RegExp(text));
    expect(fieldValue().image).toBeNull();
    await waitFor(() => {
      const alert = document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="alert"]`);
      expect(alert?.textContent).toContain(text);
    });
  });

  it('연결이 끊긴 것 같은 그 밖의 실패는 다시 고르라고 안내하고 자동으로 다시 보내지 않는다', async () => {
    const upload = vi.fn<UploadImage>(() => Promise.reject(new TypeError('network')));
    render(<Field upload={upload} />);

    pickFile(fileOf(jpegBytes(4000, 2000), 'a.jpg'));

    await screen.findByText(/업로드하지 못했습니다. 연결을 확인하고 파일을 다시 선택해 주세요/);
    expect(upload).toHaveBeenCalledOnce();
  });

  it('상태(비공개, 설명 요청, 격리, 다른 글에서도 사용 중)를 글자로 보인다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(
      <Field
        upload={upload}
        statuses={['private', 'altRequested', 'quarantined', 'usedElsewhere']}
      />,
    );

    pickFile(fileOf(jpegBytes(4000, 2000), 'a.jpg'));

    await screen.findByText('비공개');
    expect(screen.getByText('설명 요청', { selector: 'span' })).toBeTruthy();
    expect(screen.getByText('격리')).toBeTruthy();
    expect(screen.getByText('다른 글에서도 사용 중')).toBeTruthy();
  });

  it('이미지를 빼면 값이 비고 초점이 파일 선택 버튼으로 간다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} />);
    pickFile(fileOf(jpegBytes(4000, 2000), 'a.jpg'));

    fireEvent.click(await screen.findByRole('button', { name: '이미지 제거' }));

    expect(fieldValue().image).toBeNull();
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '이미지 파일 선택' }));
    expect(liveText()).toContain('a.jpg를 제거했습니다.');
  });

  it('기준점은 비율이 정해진 슬롯에서만 보이고 라디오로 고른다', () => {
    const { unmount } = render(<Field upload={vi.fn<UploadImage>()} />);
    const group = screen.getByRole('radiogroup', { name: '기준점' });

    expect(
      within(group)
        .getAllByRole('radio')
        .map((radio) => radio.getAttribute('value')),
    ).toEqual(['center', 'top', 'bottom', 'left', 'right']);
    fireEvent.click(within(group).getByRole('radio', { name: '위' }));
    expect(fieldValue().focalPoint).toBe('top');

    unmount();
    render(<Field upload={vi.fn<UploadImage>()} slot={CONTENT} />);
    expect(screen.queryByRole('radiogroup', { name: '기준점' })).toBeNull();
  });

  it('설명 상태를 고르면 값에 담기고, 바깥에서 준 오류가 묶음에 보인다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} descriptionError="이미지 설명을 고르지 않았습니다." />);
    pickFile(fileOf(pngBytes(3000, 1500), 'image.png', 'image/png'));
    await screen.findByText(/image\.png, 가로 2000px/);

    fireEvent.click(screen.getByRole('radio', { name: '설명 요청' }));

    expect(fieldValue().description.altState).toBe('REQUESTED');
    expect(
      within(screen.getByRole('radiogroup', { name: /이미지 설명/ })).getByText(
        '이미지 설명을 고르지 않았습니다.',
      ),
    ).toBeTruthy();
  });

  it('이미지를 올리기 전에는 필수 설명 칸을 접어 두고 언제 묻는지 알리며, 바깥에서 준 오류는 그대로 보인다', () => {
    render(<Field upload={vi.fn<UploadImage>()} descriptionError="로고 이미지를 선택해 주세요." />);

    expect(screen.queryByRole('radiogroup', { name: /이미지 설명/ })).toBeNull();
    expect(
      screen.getByText('이미지를 업로드하면 그 이미지의 설명(대체 텍스트)을 입력합니다.'),
    ).toBeTruthy();
    expect(screen.getByText('로고 이미지를 선택해 주세요.')).toBeTruthy();
  });

  it('처음부터 파일을 쥐고 열리면(붙여 넣은 화면 캡처) 바로 올린다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    const file = fileOf(pngBytes(3000, 1500), 'image.png', 'image/png');

    render(<Field upload={upload} initialFile={file} />);

    await screen.findByText(/image\.png, 가로 2000px/);
    expect(upload).toHaveBeenCalledOnce();
  });

  it('끌어 놓은 파일도 같은 길로 올린다. 여러 장이면 첫 장만 받는다고 알린다', async () => {
    const upload = vi.fn<UploadImage>((sent) => Promise.resolve(uploaded(sent)));
    render(<Field upload={upload} />);
    const zone = document.querySelector('[data-kasl-dropzone]')!;
    const files = [fileOf(jpegBytes(4000, 2000), 'a.jpg'), fileOf(jpegBytes(4000, 2000), 'b.jpg')];

    fireEvent.drop(zone, { dataTransfer: { types: ['Files'], files } });

    await screen.findByText(/a\.jpg, 가로/);
    expect(upload).toHaveBeenCalledOnce();
  });
});

describe('precheckDocument와 용량 표시', () => {
  it('허용한 확장자만 받는다(대소문자 무시)', () => {
    expect(precheckDocument({ name: '계획서.PDF', size: 10 })).toBeNull();
    expect(precheckDocument({ name: '신청서.hwpx', size: 10 })).toBeNull();
    expect(precheckDocument({ name: 'page.html', size: 10 })).toBe('extension');
    expect(precheckDocument({ name: 'run.exe', size: 10 })).toBe('extension');
    expect(precheckDocument({ name: 'archive.zip', size: 10 })).toBe('extension');
    expect(precheckDocument({ name: '확장자없음', size: 10 })).toBe('extension');
  });

  it('사이트가 ZIP을 허용하면 받는다', () => {
    expect(precheckDocument({ name: 'a.zip', size: 10 }, ['pdf', 'zip'])).toBeNull();
  });

  it('20MB를 넘거나 빈 파일은 거부한다', () => {
    expect(precheckDocument({ name: 'a.pdf', size: 20 * 1024 * 1024 + 1 })).toBe('tooLarge');
    expect(precheckDocument({ name: 'a.pdf', size: 20 * 1024 * 1024 })).toBeNull();
    expect(precheckDocument({ name: 'a.pdf', size: 0 })).toBe('empty');
  });
});

describe('FileDropzone', () => {
  const doc = (name: string, size = 1000) => withSize(new File(['x'], name), size);
  const pickFiles = (files: File[]) => {
    fireEvent.change(fileInput(), { target: { files } });
  };

  it('허용 형식과 용량, 본문에도 쓰라는 안내, 메타데이터 안내를 보인다', () => {
    render(
      <FileDropzone label="첨부 파일" upload={vi.fn<UploadDocument>()} onUploaded={vi.fn()} />,
    );
    const button = screen.getByRole('button', { name: '파일 선택' });
    const help = document.getElementById(button.getAttribute('aria-describedby') ?? '');

    expect(help?.textContent).toContain('PDF, HWP, HWPX, DOC, DOCX, XLS, XLSX, PPT, PPTX, TXT');
    expect(help?.textContent).toContain('20 MB');
    expect(help?.textContent).toContain('본문에도 입력합니다');
    expect(help?.textContent).toContain('문서 파일의 속성');
    expect(fileInput().accept).toContain('.hwpx');
    expect(fileInput().multiple).toBe(true);
  });

  it('문서 확장자를 받지 않으면 문서에만 해당하는 안내를 빼고, 형식·용량과 개인정보 안내는 남긴다', () => {
    const helpText = () =>
      document.getElementById(
        screen.getByRole('button', { name: '파일 선택' }).getAttribute('aria-describedby') ?? '',
      )?.textContent;
    const field = (extensions: readonly string[]) => (
      <FileDropzone
        label="첨부 파일"
        extensions={extensions}
        upload={vi.fn<UploadDocument>()}
        onUploaded={vi.fn()}
      />
    );
    const { rerender } = render(field(['zip']));
    expect(helpText()).toContain('업로드할 수 있는 형식: ZIP. 파일 하나에 20 MB까지.');
    expect(helpText()).toContain('개인정보가 있어도');
    expect(helpText()).not.toContain('본문에도 입력합니다');
    expect(helpText()).not.toContain('문서 파일의 속성');

    rerender(field(['zip', 'pdf']));
    expect(helpText()).toContain('본문에도 입력합니다');
    expect(helpText()).toContain('문서 파일의 속성');
  });

  it('여러 개를 골라도 한 건씩 차례로 보내고, 올라간 것은 onUploaded로 넘긴다', async () => {
    const resolvers: (() => void)[] = [];
    const upload = vi.fn<UploadDocument>(
      (file) =>
        new Promise((resolve) => {
          resolvers.push(() => {
            resolve({ fileId: `f_${file.name}`, name: file.name, sizeBytes: file.size });
          });
        }),
    );
    const onUploaded = vi.fn();
    render(<FileDropzone label="첨부 파일" upload={upload} onUploaded={onUploaded} />);

    pickFiles([doc('a.pdf'), doc('b.hwp')]);

    expect(upload).toHaveBeenCalledTimes(1);
    const list = screen.getByRole('list', { name: '첨부 파일 업로드 중인 파일' });
    expect(within(list).getByText('업로드 중')).toBeTruthy();
    expect(within(list).getByText('기다리는 중')).toBeTruthy();
    await waitFor(() => {
      expect(liveText()).toContain('2개 중 1번째 업로드 중: a.pdf');
    });

    await act(async () => {
      resolvers[0]!();
      await Promise.resolve();
    });
    await waitFor(() => {
      expect(upload).toHaveBeenCalledTimes(2);
    });
    expect(onUploaded).toHaveBeenCalledWith(expect.objectContaining({ name: 'a.pdf' }));

    await act(async () => {
      resolvers[1]!();
      await Promise.resolve();
    });
    await waitFor(() => {
      expect(liveText()).toContain('2개를 모두 업로드했습니다.');
    });
    expect(screen.queryByRole('list', { name: '첨부 파일 업로드 중인 파일' })).toBeNull();
  });

  it('받지 않는 형식과 너무 큰 파일은 보내지 않고 이유를 글자로 남긴다', async () => {
    const upload = vi.fn<UploadDocument>();
    render(<FileDropzone label="첨부 파일" upload={upload} onUploaded={vi.fn()} />);

    pickFiles([doc('page.html'), doc('big.pdf', 21 * 1024 * 1024)]);

    expect(upload).not.toHaveBeenCalled();
    expect(screen.getByText(/받지 않는 형식입니다/, { selector: 'p' })).toBeTruthy();
    expect(screen.getByText(/20 MB 이하의 파일만/, { selector: 'p' })).toBeTruthy();
    await waitFor(() => {
      expect(liveText()).toContain('page.html: 받지 않는 형식입니다');
    });

    fireEvent.click(screen.getByRole('button', { name: 'page.html 안내 닫기' }));
    expect(screen.queryByText(/받지 않는 형식입니다/, { selector: 'p' })).toBeNull();
  });

  it('서버가 거부한 파일은 목록에 이유와 함께 남는다(암호 걸린 문서)', async () => {
    const upload = vi.fn<UploadDocument>(() => Promise.reject(new UploadError('unscannable')));
    const onUploaded = vi.fn();
    render(<FileDropzone label="첨부 파일" upload={upload} onUploaded={onUploaded} />);

    pickFiles([doc('locked.pdf')]);

    expect(await screen.findByText('업로드 실패')).toBeTruthy();
    expect(
      screen.getAllByText(/암호가 걸렸거나 너무 복잡해 검사할 수 없는 파일입니다/).length,
    ).toBeGreaterThan(0);
    expect(onUploaded).not.toHaveBeenCalled();
    expect(upload).toHaveBeenCalledOnce();
  });

  it('서버가 매크로가 든 문서로 거부하면 이유를 목록에 남긴다', async () => {
    const upload = vi.fn<UploadDocument>(() => Promise.reject(new UploadError('macro')));
    render(<FileDropzone label="첨부 파일" upload={upload} onUploaded={vi.fn()} />);

    pickFiles([doc('macro.docx')]);

    // 낭독 안내가 목록보다 먼저 나올 수 있어 목록의 상태를 기다린 뒤 이유를 본다
    expect(await screen.findByText('업로드 실패')).toBeTruthy();
    expect(screen.getAllByText(/매크로가 포함된 문서는 받지 않습니다/).length).toBeGreaterThan(0);
  });

  it('보내는 중인 파일을 취소할 수 있다', async () => {
    let signal: AbortSignal | undefined;
    const upload = vi.fn<UploadDocument>(
      (_file, context) =>
        new Promise(() => {
          signal = context.signal;
        }),
    );
    render(<FileDropzone label="첨부 파일" upload={upload} onUploaded={vi.fn()} />);
    pickFiles([doc('a.pdf')]);

    fireEvent.click(await screen.findByRole('button', { name: 'a.pdf 업로드 취소' }));

    expect(signal?.aborted).toBe(true);
    expect(screen.getByText('취소함')).toBeTruthy();
  });
});

describe('AttachmentList', () => {
  const ITEMS: Attachment[] = [
    { fileId: 'f_1', name: '계획서.pdf', sizeBytes: 2_400_000 },
    { fileId: 'f_2', name: '신청서.hwpx', sizeBytes: 48_000, statuses: ['private'] },
    { fileId: 'f_3', name: '예산표.xlsx', sizeBytes: 310_000, statuses: ['quarantined'] },
  ];

  function List({ initial = ITEMS }: { initial?: Attachment[] }) {
    const [items, setItems] = useState(initial);
    return (
      <AttachmentList
        label="첨부 파일 순서"
        items={items}
        onReorder={setItems}
        onRemove={(removed) => {
          setItems((current) => current.filter((item) => item.fileId !== removed.fileId));
        }}
      />
    );
  }

  const names = () =>
    within(screen.getByRole('list', { name: '첨부 파일 순서' }))
      .getAllByRole('listitem')
      .map((item) => item.textContent);

  it('이름, 크기, 상태를 글자로 보인다', () => {
    render(<List />);
    const rows = names();

    expect(rows[0]).toContain('계획서.pdf');
    expect(rows[0]).toContain('2.3 MB');
    expect(rows[1]).toContain('비공개');
    expect(rows[2]).toContain('격리');
  });

  it('순서 바꾸기는 ReorderList의 위로·아래로 버튼으로 한다', () => {
    render(<List />);

    fireEvent.click(screen.getByRole('button', { name: '예산표.xlsx 위로' }));

    const order = names().map((text) =>
      ['계획서', '예산표', '신청서'].find((name) => text.includes(name)),
    );
    expect(order).toEqual(['계획서', '예산표', '신청서']);
    expect(liveText()).toContain('예산표.xlsx: 3개 중 2번째로 이동했습니다.');
  });

  it('빼면 알리고, 초점이 그 자리에 온 항목의 제거 버튼으로 간다', () => {
    render(<List />);

    fireEvent.click(screen.getByRole('button', { name: '신청서.hwpx 제거' }));

    expect(names()).toHaveLength(2);
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '예산표.xlsx 제거' }));
    expect(liveText()).toContain('신청서.hwpx를 목록에서 제거했습니다. 글을 저장하면 반영됩니다.');
  });

  it('마지막 항목을 빼면 앞 항목으로, 모두 빼면 "없음" 안내로 초점이 간다', () => {
    render(<List initial={ITEMS.slice(0, 2)} />);

    fireEvent.click(screen.getByRole('button', { name: '신청서.hwpx 제거' }));
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '계획서.pdf 제거' }));

    fireEvent.click(screen.getByRole('button', { name: '계획서.pdf 제거' }));
    expect(document.activeElement).toBe(screen.getByText('첨부한 파일이 없습니다.'));
  });
});
