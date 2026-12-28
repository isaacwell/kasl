import { useState } from 'react';
import { MenuButton, icons } from '../../src/ui/index.ts';

/** 메뉴 버튼 (APG Menu Button): 글자 버튼(쓸 수 없는 항목, 체크·라디오 항목, 하위 메뉴 포함)과 아이콘 버튼 */
export function MenuButtonDemo() {
  const [done, setDone] = useState('');
  const pick = (name: string) => () => {
    setDone(name);
  };
  const [pinned, setPinned] = useState(false);
  const [sort, setSort] = useState('new');
  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center gap-3">
        <MenuButton
          items={[
            { id: 'copy', label: '주소 복사', onSelect: pick('주소 복사') },
            { id: 'print', label: '인쇄용 보기', onSelect: pick('인쇄용 보기') },
            {
              id: 'delete',
              label: '삭제 (권한 없음)',
              onSelect: pick('삭제'),
              disabled: true,
            },
            { kind: 'separator', id: 'line' },
            {
              kind: 'checkbox',
              id: 'pin',
              label: '맨 위에 고정',
              checked: pinned,
              onCheckedChange: setPinned,
            },
            {
              kind: 'radio',
              id: 'sort',
              label: '댓글 정렬',
              value: sort,
              onValueChange: setSort,
              options: [
                { value: 'new', label: '최신 댓글 먼저' },
                { value: 'old', label: '오래된 댓글 먼저' },
              ],
            },
            {
              kind: 'submenu',
              id: 'share',
              label: '공유',
              items: [
                { id: 'mail', label: '전자우편으로 보내기', onSelect: pick('전자우편') },
                { id: 'qr', label: 'QR 코드 보기', onSelect: pick('QR 코드') },
              ],
            },
          ]}
        >
          글 동작
        </MenuButton>
        <MenuButton
          aria-label="첨부 파일 동작"
          chevron={false}
          align="end"
          items={[
            { id: 'download', label: '다운로드', onSelect: pick('다운로드') },
            { id: 'rename', label: '이름 변경', onSelect: pick('이름 변경') },
          ]}
        >
          <icons.MoreIcon />
        </MenuButton>
      </div>
      <p>마지막으로 고른 동작: {done === '' ? '없음' : done}</p>
    </div>
  );
}
