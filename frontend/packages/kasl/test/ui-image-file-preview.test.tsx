// @vitest-environment jsdom
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ImageFilePreview } from '../src/ui/index.ts';

/* 파일 미리보기: 줄여 그리기, 이름, 읽지 못한 파일. jsdom에는 canvas가 없어 그리는 함수만 바꾼다. 실제 그림은 E2E가 본다 */

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

const file = new Blob(['x'], { type: 'image/png' });

describe('ImageFilePreview', () => {
  it('큰 이미지는 줄여 그리고, 대체 텍스트를 그림의 이름으로 준다', async () => {
    const close = vi.fn();
    const drawImage = vi.fn();
    vi.stubGlobal('createImageBitmap', () => Promise.resolve({ width: 4096, height: 2048, close }));
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue({ drawImage } as never);
    render(<ImageFilePreview file={file} alt="강가 산책로" />);
    const image = await screen.findByRole<HTMLCanvasElement>('img', { name: '강가 산책로' });
    expect([image.width, image.height]).toEqual([1024, 512]);
    expect(drawImage).toHaveBeenCalledTimes(1);
    expect(close).toHaveBeenCalledTimes(1);
  });

  it('브라우저가 읽지 못하는 파일이면 미리보기를 표시할 수 없다고 알린다', async () => {
    vi.stubGlobal('createImageBitmap', () => Promise.reject(new Error('형식 오류')));
    render(<ImageFilePreview file={file} alt="" />);
    await waitFor(() => {
      expect(screen.getByRole('status').textContent).toContain('표시할 수 없습니다');
    });
  });
});
