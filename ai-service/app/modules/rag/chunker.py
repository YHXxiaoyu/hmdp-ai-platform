"""按中文标点切分长文本。

不引 langchain-text-splitters：这里只需要「按句切、攒到长度上限」一个能力，
自己写 30 行比多一个依赖划算。
"""

import re

# 在句末标点之后切开；(?<=...) 是零宽断言，标点本身保留在前一句里
_SENTENCE_END = re.compile(r"(?<=[。！？；!?;\n])")


def split_text(text: str, size: int = 500, overlap: int = 50) -> list[str]:
    """把 text 切成若干块，每块尽量不超过 size 个字符，相邻块重叠 overlap 个字符。

    重叠的意义：一句话被从中间切断时，前后两块都能看到完整语境，
    向量检索才不至于「差一点就搜到」。
    """
    if overlap >= size:
        overlap = size // 5  # 防止死循环

    text = (text or "").strip()
    if not text:
        return []
    if len(text) <= size:
        return [text]

    pieces = [p for p in _SENTENCE_END.split(text) if p.strip()]

    chunks: list[str] = []
    buf = ""

    for piece in pieces:
        # 单句本身就超长（没有标点的长串），硬切
        while len(piece) > size:
            if buf:
                chunks.append(buf)
                buf = ""
            chunks.append(piece[:size])
            piece = piece[size - overlap:]

        if len(buf) + len(piece) <= size:
            buf += piece
        else:
            chunks.append(buf)
            # 新块以旧块末尾 overlap 个字符开头
            buf = (buf[-overlap:] if overlap else "") + piece

    if buf.strip():
        chunks.append(buf)
    return chunks