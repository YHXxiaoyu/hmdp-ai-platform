#!/usr/bin/env bash
# 初始化 Milvus：建库 hmdp + 集合 hmdp_doc + HNSW/COSINE 索引。
#
# 用 REST 接口而不是 pymilvus，避免依赖 Python 环境：
#   Milvus 2.4+ 在 19530 端口同时提供 HTTP REST（/v2/vectordb/...）。
#
# 用法：bash init_collection.sh [http://127.0.0.1:19530]
set -euo pipefail

BASE="${1:-http://127.0.0.1:19530}"

api() {
  local path="$1" body="$2"
  curl -sS -m 30 -X POST "${BASE}${path}" \
    -H 'Content-Type: application/json' \
    -d "${body}"
  echo
}

echo "[1/3] 建库 hmdp"
api /v2/vectordb/databases/create '{"dbName":"hmdp"}'

echo "[2/3] 建集合 hmdp_doc（1024 维 / HNSW / COSINE）"
api /v2/vectordb/collections/create '{
  "dbName":"hmdp","collectionName":"hmdp_doc",
  "schema":{"autoId":true,"enableDynamicField":false,"fields":[
    {"fieldName":"id","dataType":"Int64","isPrimary":true,"autoID":true},
    {"fieldName":"shop_id","dataType":"Int64"},
    {"fieldName":"doc_type","dataType":"VarChar","elementTypeParams":{"max_length":32}},
    {"fieldName":"content","dataType":"VarChar","elementTypeParams":{"max_length":4096}},
    {"fieldName":"embedding","dataType":"FloatVector","elementTypeParams":{"dim":1024}},
    {"fieldName":"created_at","dataType":"Int64"}
  ]},
  "indexParams":[{"fieldName":"embedding","indexName":"idx_embedding","metricType":"COSINE","indexType":"HNSW","params":{"M":16,"efConstruction":200}}]
}'

echo "[3/3] 校验"
api /v2/vectordb/collections/has '{"dbName":"hmdp","collectionName":"hmdp_doc"}'
