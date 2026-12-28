import { useKaslEditorT } from '../messages/index.ts';
import { type DragEvent, type ReactNode, type Ref, useRef, useState } from 'react';
import { formatBytes } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { Button } from '../../ui/Button.tsx';

/** 용량을 "340 KB", "2.4 MB"처럼 적는 함수를 돌려준다(`formatBytes`에 화면의 언어를 넣은 것) */
export function useFormatBytes(): (bytes: number) => string {
  const locale = useLocale();
  return (bytes) => formatBytes(bytes, locale);
}

export interface FilePickerProps {
  /** 파일 선택 창이 보여 줄 형식 (`accept`) */
  accept: string;
  multiple?: boolean;
  /** 버튼의 글 */
  buttonLabel: string;
  /** 처리 중이라 새 파일을 받지 않는지. 버튼은 초점을 잃지 않게 `aria-disabled`로 둔다 */
  busy?: boolean;
  buttonRef?: Ref<HTMLButtonElement>;
  /** 버튼에 연결할 도움말 요소의 id */
  describedBy?: string | undefined;
  onFiles: (files: File[]) => void;
  /** 버튼 옆에 둘 것 (취소, 제거 버튼) */
  children?: ReactNode;
}

/**
 * 파일 고르기: 실제 `<button>` + 숨긴 `<input type="file">` + 끌어 놓을 자리.
 * 끌어 놓기는 마우스 편의이고 같은 일을 버튼으로 할 수 있다 (KWCAG 6.1.1, 6.5.1).
 * 놓을 때 적용되고 자리 밖에 놓으면 아무 일도 없다 (6.5.2).
 */
export function FilePicker({
  accept,
  multiple = false,
  buttonLabel,
  busy = false,
  buttonRef,
  describedBy,
  onFiles,
  children,
}: FilePickerProps) {
  const t = useKaslEditorT();
  const inputRef = useRef<HTMLInputElement>(null);
  const [over, setOver] = useState(false);

  const hasFiles = (event: DragEvent) => event.dataTransfer.types.includes('Files');

  return (
    // 끌어 놓기는 마우스 편의다. 같은 일을 안의 버튼으로 할 수 있다
    // eslint-disable-next-line jsx-a11y/no-static-element-interactions
    <div
      data-kasl-dropzone=""
      data-over={over ? '' : undefined}
      className="border-line-input rounded-card data-over:border-primary data-over:bg-selected flex flex-wrap items-center gap-3 border-2 border-dashed p-4"
      onDragOver={(event) => {
        if (!hasFiles(event) || busy) return;
        event.preventDefault();
        event.dataTransfer.dropEffect = 'copy';
        if (!over) setOver(true);
      }}
      onDragLeave={() => {
        setOver(false);
      }}
      onDrop={(event) => {
        if (!hasFiles(event)) return;
        event.preventDefault();
        setOver(false);
        if (!busy) onFiles([...event.dataTransfer.files]);
      }}
    >
      <input
        ref={inputRef}
        type="file"
        hidden
        tabIndex={-1}
        accept={accept}
        multiple={multiple}
        aria-label={buttonLabel}
        onChange={(event) => {
          const files = [...(event.target.files ?? [])];
          // 같은 파일을 다시 골라도 change가 나게 비운다
          event.target.value = '';
          if (files.length > 0 && !busy) onFiles(files);
        }}
      />
      <Button
        {...(buttonRef === undefined ? {} : { ref: buttonRef })}
        data-kasl-pick=""
        aria-disabled={busy ? true : undefined}
        aria-describedby={describedBy}
        onClick={() => {
          if (!busy) inputRef.current?.click();
        }}
      >
        {buttonLabel}
      </Button>
      {children}
      <span className="text-text-muted">{t('kasl.upload.dropHint')}</span>
    </div>
  );
}
