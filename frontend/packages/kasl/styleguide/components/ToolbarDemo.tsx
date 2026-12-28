import { useState } from 'react';
import { MenuButton } from '../../src/headless/index.ts';
import { Button, Toolbar, ToolbarRadioGroup, icons } from '../../src/ui/index.ts';

/*
 * 토글 버튼은 기본 UI `Button`에 `aria-pressed`를 주고, 메뉴 버튼은 headless `MenuButton`에 토큰 클래스를 입혀 쓴다.
 */
const PRESSED = 'aria-pressed:bg-selected aria-pressed:border-text aria-pressed:font-bold';
const MENU = 'relative';
const MENU_LIST =
  'bg-surface-raised border-line-strong rounded-card absolute start-0 top-full z-10 mt-1 flex min-w-40 flex-col border p-1 shadow-md';
const MENU_ITEM =
  'text-text hover:bg-surface rounded-control min-h-10 cursor-pointer px-3 text-start focus-visible:-outline-offset-2';

/** 도구 모음: 토글 버튼, 라디오 묶음(정렬), 메뉴 버튼, 쓸 수 없는 버튼을 한 묶음으로 */
export function ToolbarDemo() {
  const [pressed, setPressed] = useState<readonly string[]>(['bold']);
  const [size, setSize] = useState('보통');
  const toggle = (id: string) => {
    setPressed(pressed.includes(id) ? pressed.filter((one) => one !== id) : [...pressed, id]);
  };
  return (
    <div className="flex flex-col gap-2">
      <Toolbar label="글 모양">
        {[
          { id: 'bold', label: '굵게' },
          { id: 'italic', label: '기울임' },
          { id: 'underline', label: '밑줄' },
        ].map((item) => (
          <Button
            key={item.id}
            aria-pressed={pressed.includes(item.id)}
            className={PRESSED}
            onClick={() => {
              toggle(item.id);
            }}
          >
            {item.label}
          </Button>
        ))}
        <ToolbarRadioGroup
          label="문단 정렬"
          defaultValue="start"
          options={[
            { value: 'start', label: '왼쪽' },
            { value: 'center', label: '가운데' },
            { value: 'end', label: '오른쪽' },
          ]}
        />
        <MenuButton
          className={MENU}
          buttonClassName="rounded-control border-line-button bg-surface text-text hover:bg-surface-raised inline-flex min-h-10 cursor-pointer items-center gap-2 border px-4"
          menuClassName={MENU_LIST}
          itemClassName={MENU_ITEM}
          items={['작게', '보통', '크게'].map((label) => ({
            id: label,
            label,
            onSelect: () => {
              setSize(label);
            },
          }))}
        >
          글자 크기: {size}
          <icons.ChevronDownIcon />
        </MenuButton>
        <Button disabled>되돌리기</Button>
      </Toolbar>
    </div>
  );
}
