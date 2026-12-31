import { useEffect, useRef, useState } from 'react';
import { useKaslT } from '../i18n/react.tsx';

/** 그리는 그림의 긴 변(px). 원본 크기로 그리면 큰 사진 한 장이 메모리를 수십 MB씩 차지한다 */
const MAX_SIDE = 1024;

export interface ImageFilePreviewProps {
  /** 사용자가 선택한 이미지 파일 */
  file: Blob;
  /** 그림의 대체 텍스트. 파일 이름이나 설명을 옆에 글자로 보이면 빈 글(`''`)을 준다: 장식이라 읽히지 않는다 */
  alt: string;
  className?: string;
}

/**
 * 업로드하기 전 이미지 파일의 미리보기. `<img src="blob:…">`은 이 사이트의 콘텐츠 보안 정책(CSP)이 차단하므로 파일을 읽어 `<canvas>`에
 * 그린다. 정책을 완화하지 않아도 된다. 브라우저가 읽지 못하는 파일이면 그 사실을 글로 알린다.
 *
 * 파일을 서버로 보내거나 검사하지 않는다. 업로드까지 하는 칸은 회원 화면의 `MemberImageField`, 관리자 화면의 `ImageSlotField`다.
 */
export function ImageFilePreview({ file, alt, className = '' }: ImageFilePreviewProps) {
  const t = useKaslT();
  const canvasRef = useRef<HTMLCanvasElement>(null);
  /** 결과와 그 파일. 다른 파일로 바뀌면 앞 파일의 결과를 쓰지 않는다 */
  const [result, setResult] = useState<{ file: Blob; drawn: boolean } | null>(null);
  const state = result?.file === file ? (result.drawn ? 'drawn' : 'failed') : 'loading';

  useEffect(() => {
    let active = true;
    const draw = async () => {
      const bitmap = await createImageBitmap(file);
      try {
        const canvas = canvasRef.current;
        const context = canvas?.getContext('2d') ?? null;
        if (!active || canvas === null) return;
        if (context === null) throw new Error('canvas를 사용할 수 없습니다');
        const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
        canvas.width = Math.max(1, Math.round(bitmap.width * scale));
        canvas.height = Math.max(1, Math.round(bitmap.height * scale));
        context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
      } finally {
        bitmap.close();
      }
    };
    draw().then(
      () => {
        if (active) setResult({ file, drawn: true });
      },
      () => {
        if (active) setResult({ file, drawn: false });
      },
    );
    return () => {
      active = false;
    };
  }, [file]);

  return (
    <div data-kasl-image-preview={state}>
      <canvas
        ref={canvasRef}
        hidden={state !== 'drawn'}
        {...(alt === '' ? { 'aria-hidden': true } : { role: 'img', 'aria-label': alt })}
        className={`bg-surface-raised max-h-48 max-w-full ${className}`.trim()}
      />
      {state !== 'drawn' && (
        <p role="status" className="text-text-muted">
          {t(state === 'failed' ? 'kasl.imagePreview.failed' : 'kasl.imagePreview.loading')}
        </p>
      )}
    </div>
  );
}
