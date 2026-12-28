import { Button, IconButton, Tooltip, icons } from '../../src/ui/index.ts';

/** 툴팁 (APG Tooltip): 글자 버튼과 아이콘 버튼의 보조 설명. 버튼의 이름은 툴팁이 아니라 버튼 자신이 갖는다 */
export function TooltipDemo() {
  return (
    <div className="flex flex-wrap items-center gap-3">
      <Tooltip content="저장하지 않은 내용은 사라집니다">
        {(props) => <Button {...props}>새로 고침</Button>}
      </Tooltip>
      <Tooltip content="모든 사람이 볼 수 있게 됩니다">
        {(props) => (
          <IconButton {...props} label="공개로 바꾸기">
            <icons.ChevronUpIcon />
          </IconButton>
        )}
      </Tooltip>
    </div>
  );
}
