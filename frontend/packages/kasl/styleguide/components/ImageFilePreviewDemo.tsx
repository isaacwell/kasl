import { useId, useState } from 'react';
import { ImageFilePreview, controlClass, labelClass } from '../../src/ui/index.ts';

/** 업로드하기 전 이미지 파일의 미리보기 */
export function ImageFilePreviewDemo() {
  const id = useId();
  const [file, setFile] = useState<File | null>(null);
  return (
    <div className="flex flex-col items-start gap-3">
      <label htmlFor={id} className={labelClass}>
        미리 볼 이미지
      </label>
      <input
        id={id}
        type="file"
        accept="image/*"
        className={controlClass}
        onChange={(event) => {
          setFile(event.target.files?.[0] ?? null);
        }}
      />
      {file !== null && (
        <>
          <ImageFilePreview file={file} alt="" />
          <p className="break-all">{file.name}</p>
        </>
      )}
    </div>
  );
}
