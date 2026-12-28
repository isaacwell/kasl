/** 글을 클립보드에 넣는다. 브라우저가 막았으면(보안 연결이 아니거나 권한을 거절함) false */
export async function copyText(text: string): Promise<boolean> {
  try {
    // 타입은 늘 있다고 하지만 보안 컨텍스트가 아니면 없다
    const clipboard = navigator.clipboard as Clipboard | undefined;
    if (clipboard === undefined) return false;
    await clipboard.writeText(text);
    return true;
  } catch {
    return false;
  }
}
