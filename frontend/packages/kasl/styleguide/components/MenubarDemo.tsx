import { useState } from 'react';
import { Menubar } from '../../src/ui/index.ts';

/**
 * 메뉴 막대 (APG Menubar): 웹 응용 화면의 명령 메뉴. 하위 메뉴, 체크·라디오 항목, 쓸 수 없는 항목.
 * 사이트의 주 메뉴(페이지 이동)는 이것이 아니라 `NavMenu`다.
 */
export function MenubarDemo() {
  const [done, setDone] = useState('');
  const pick = (name: string) => () => {
    setDone(name);
  };
  const [wrap, setWrap] = useState(true);
  const [ruler, setRuler] = useState(false);
  const [zoom, setZoom] = useState('100');
  return (
    <div className="flex flex-col gap-3">
      <Menubar
        label="문서 편집"
        items={[
          {
            kind: 'submenu',
            id: 'file',
            label: '파일',
            items: [
              { id: 'new', label: '새 문서', onSelect: pick('새 문서') },
              { id: 'save', label: '저장', onSelect: pick('저장') },
              {
                kind: 'submenu',
                id: 'export',
                label: '내보내기',
                items: [
                  { id: 'pdf', label: 'PDF', onSelect: pick('PDF 내보내기') },
                  { id: 'hwp', label: '한글 문서', onSelect: pick('한글 문서 내보내기') },
                ],
              },
              { kind: 'separator', id: 'line' },
              {
                id: 'close',
                label: '닫기 (저장 전에는 못 함)',
                onSelect: pick('닫기'),
                disabled: true,
              },
            ],
          },
          {
            kind: 'submenu',
            id: 'view',
            label: '보기',
            items: [
              {
                kind: 'checkbox',
                id: 'wrap',
                label: '줄 바꿈',
                checked: wrap,
                onCheckedChange: setWrap,
              },
              {
                kind: 'checkbox',
                id: 'ruler',
                label: '눈금자',
                checked: ruler,
                onCheckedChange: setRuler,
              },
              { kind: 'separator', id: 'line' },
              {
                kind: 'radio',
                id: 'zoom',
                label: '확대',
                value: zoom,
                onValueChange: setZoom,
                options: [
                  { value: '100', label: '100%' },
                  { value: '150', label: '150%' },
                  { value: '200', label: '200%' },
                ],
              },
            ],
          },
          { id: 'help', label: '도움말', onSelect: pick('도움말') },
        ]}
      />
      <p>마지막으로 고른 명령: {done === '' ? '없음' : done}</p>
    </div>
  );
}
