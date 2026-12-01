"""检索质量评测：recall@k + MRR。

评测集在 evals/rag_eval.jsonl，每一行是一道题：
    query           用户会怎么说
    expect_any_shop 命中这些店铺 id 之一就算对（null 表示不限店铺）
    expect_type     期望命中的文档类型（shop / blog / comment / voucher）

判定规则：某条检索结果同时满足「店铺在允许范围内」和「类型符合」，
就算这道题答对了。取第一次答对的排名算 MRR。

用法：
    cd ai-service
    .venv/Scripts/python.exe scripts/eval_retrieval.py --top-k 5 --verbose
"""

import argparse
import asyncio
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app.infra.embedding import embedding_client  # noqa: E402
from app.modules.rag import service  # noqa: E402

EVAL_FILE = Path(__file__).resolve().parent.parent / "evals" / "rag_eval.jsonl"
RESULT_FILE = Path(__file__).resolve().parent.parent / "evals" / "last_result.txt"


def load_cases() -> list[dict]:
    cases = []
    for line in EVAL_FILE.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line:
            cases.append(json.loads(line))
    return cases


def shop_matches(hit: dict, case: dict) -> bool:
    """店铺是否在允许范围内（不看文档类型）。"""
    allowed = case.get("expect_any_shop")
    return allowed is None or hit.get("shopId") in allowed


def is_correct(hit: dict, case: dict) -> bool:
    """严格判定：店铺对 + 文档类型也对。"""
    if not shop_matches(hit, case):
        return False
    expect_type = case.get("expect_type")
    return not expect_type or hit.get("docType") == expect_type


async def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--top-k", type=int, default=5)
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args()

    cases = load_cases()
    lines: list[str] = []
    hit_at_1 = hit_at_k = 0          # 严格：店铺 + 类型都命中
    reciprocal_rank = 0.0
    shop_at_k = 0                    # 宽松：只看店铺对不对（类型不限）
    failures: list[str] = []

    for case in cases:
        hits = await service.search(case["query"], top_k=args.top_k, doc_types=None)

        first_correct = None
        for rank, hit in enumerate(hits, start=1):
            if is_correct(hit, case):
                first_correct = rank
                break

        if any(shop_matches(hit, case) for hit in hits):
            shop_at_k += 1

        if first_correct == 1:
            hit_at_1 += 1
        if first_correct is not None:
            hit_at_k += 1
            reciprocal_rank += 1.0 / first_correct
        else:
            failures.append(case["query"])

        if args.verbose:
            mark = "OK " if first_correct else "MISS"
            rank_text = f"rank={first_correct}" if first_correct else "未命中"
            lines.append(f"[{mark}] {rank_text:10s} {case['query']}")
            for hit in hits[:3]:
                flag = "*" if is_correct(hit, case) else " "
                lines.append(
                    f"      {flag} {hit['docType']:8s} shop={str(hit['shopId']):4s} "
                    f"score={hit['score']:.4f} {hit['content'][:50]}"
                )

    total = len(cases)
    summary = [
        "",
        f"题目数          : {total}",
        f"店铺召回@{args.top_k}     : {shop_at_k / total:.3f}  ({shop_at_k}/{total})  只看店铺对不对",
        f"严格 recall@{1}    : {hit_at_1 / total:.3f}  ({hit_at_1}/{total})  店铺+类型都对，且排第一",
        f"严格 recall@{args.top_k}    : {hit_at_k / total:.3f}  ({hit_at_k}/{total})",
        f"严格 MRR        : {reciprocal_rank / total:.3f}",
    ]
    if failures:
        summary.append("")
        summary.append("未命中：")
        summary.extend(f"  - {q}" for q in failures)

    RESULT_FILE.write_text("\n".join(lines + summary) + "\n", encoding="utf-8")
    print("\n".join(summary).encode("ascii", "replace").decode())
    print(f"\n详细结果已写入 {RESULT_FILE}")

    await embedding_client.close()


if __name__ == "__main__":
    asyncio.run(main())
