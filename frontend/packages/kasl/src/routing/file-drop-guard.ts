/**
 * 파일을 받지 않는 자리에 파일을 끌어 놓아도 브라우저가 그 파일을 열지 않게 막는다. 막지 않으면 브라우저에 따라 새 탭이 열리거나
 * (Chromium) 보고 있던 화면이 파일로 바뀌어 저장하지 않은 입력을 잃는다. 관리자 앱과 공개 앱의 `mount`가 한 번씩 건다: 화면마다 넣어야 하면 빠뜨린 화면이 생긴다.
 *
 * - 파일을 받는 부품은 자기 자리에서 먼저 처리하고 기본 동작을 막는다(`defaultPrevented`). 여기서는 아무도 받지 않은 것만 막는다.
 * - 파일 고르기 칸(`<input type="file">`)은 브라우저가 스스로 받으므로 그대로 둔다. 칸이 받지 못하는 때(꺼진 칸, 하나만 받는 칸에 여러 개)는
 *   받지 않는 자리와 같다.
 * - 받지 않는 자리 위에서는 포인터가 "놓을 수 없음"으로 바뀐다(`dropEffect = 'none'`). 글자나 링크를 끄는 것은 건드리지 않는다.
 *
 * @returns 건 것을 푸는 함수
 */
export function guardFileDrops(target: Window = window): () => void {
  const guard = (event: DragEvent) => {
    const transfer = event.dataTransfer;
    if (event.defaultPrevented || transfer === null) return;
    if (!transfer.types.includes('Files') || takesFiles(event.target, transfer)) return;
    event.preventDefault();
    transfer.dropEffect = 'none';
  };
  target.addEventListener('dragover', guard);
  target.addEventListener('drop', guard);
  return () => {
    target.removeEventListener('dragover', guard);
    target.removeEventListener('drop', guard);
  };
}

/** 브라우저가 파일을 받는 칸인지 */
function takesFiles(target: EventTarget | null, transfer: DataTransfer): boolean {
  if (!(target instanceof HTMLInputElement) || target.type !== 'file') return false;
  const files = [...transfer.items].filter((item) => item.kind === 'file').length;
  return !target.disabled && (target.multiple || files <= 1);
}
