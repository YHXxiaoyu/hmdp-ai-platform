#!/usr/bin/env python3
"""极简 HTTP 压测脚本（只用标准库，不需要 ab / wrk / k6）。

用法：
    python deploy/bench/bench_http.py \
        --url http://127.0.0.1:8083/shop/1 \
        --total 2000 --concurrency 50

输出：QPS、平均延迟、P50 / P95 / P99、错误数。

注意：
- 每个请求新建连接，测的是「连接 + 请求」的总耗时；
  真实网关开了 keep-alive，线上数字会更好看。
- 本机压本机，Java 和 Python 抢同一个 CPU，结果偏保守。
"""

import argparse
import http.client
import time
from concurrent.futures import ThreadPoolExecutor
from urllib.parse import urlsplit


def one_request(url: str, timeout: float, header: str | None):
    parts = urlsplit(url)
    path = parts.path + (f"?{parts.query}" if parts.query else "")
    start = time.perf_counter()
    conn = http.client.HTTPConnection(parts.hostname, parts.port or 80, timeout=timeout)
    try:
        headers = {}
        if header:
            name, _, value = header.partition(":")
            headers[name.strip()] = value.strip()
        conn.request("GET", path, headers=headers)
        resp = conn.getresponse()
        resp.read()
        return 200 <= resp.status < 400, (time.perf_counter() - start) * 1000
    except Exception:
        return False, (time.perf_counter() - start) * 1000
    finally:
        conn.close()


def percentile(values: list[float], p: float) -> float:
    if not values:
        return 0.0
    index = min(len(values) - 1, int(round(p / 100 * (len(values) - 1))))
    return values[index]


def main() -> None:
    parser = argparse.ArgumentParser(description="极简 HTTP 压测")
    parser.add_argument("--url", required=True)
    parser.add_argument("--total", type=int, default=1000)
    parser.add_argument("--concurrency", type=int, default=20)
    parser.add_argument("--timeout", type=float, default=10.0)
    parser.add_argument("--header", default=None, help='例如 "X-Internal-Token: xxx"')
    args = parser.parse_args()

    # 预热：让 JIT、连接池、缓存先进入状态，避免把冷启动算进结果
    for _ in range(5):
        one_request(args.url, args.timeout, args.header)

    started = time.perf_counter()
    with ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        results = list(pool.map(
            lambda _: one_request(args.url, args.timeout, args.header),
            range(args.total),
        ))
    elapsed = time.perf_counter() - started

    latencies = sorted(ms for ok, ms in results if ok)
    errors = sum(1 for ok, _ in results if not ok)

    print(f"URL        : {args.url}")
    print(f"并发 / 总数 : {args.concurrency} / {args.total}")
    print(f"总耗时      : {elapsed:.2f} s")
    print(f"QPS        : {args.total / elapsed:.1f}")
    print(f"错误数      : {errors}")
    if latencies:
        print(f"平均延迟    : {sum(latencies) / len(latencies):.2f} ms")
        print(f"P50 / P95 / P99 : "
              f"{percentile(latencies, 50):.2f} / "
              f"{percentile(latencies, 95):.2f} / "
              f"{percentile(latencies, 99):.2f} ms")
        print(f"最大延迟    : {latencies[-1]:.2f} ms")


if __name__ == "__main__":
    main()
