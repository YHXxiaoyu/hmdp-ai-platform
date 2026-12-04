<template>
  <div class="page">
    <div class="page-header">
      <h2 class="page-title">评价回复</h2>
      <el-button :loading="loading" @click="load(page)">刷新</el-button>
    </div>

    <el-empty v-if="!shop" description="请先选择店铺" />

    <template v-else>
      <el-tabs v-model="tab" @tab-change="onTabChange">
        <el-tab-pane label="待回复" name="pending" />
        <el-tab-pane label="已回复" name="replied" />
      </el-tabs>

      <el-table v-if="tab === 'pending'" v-loading="loading" :data="pending" stripe>
        <el-table-column prop="content" label="评价内容" min-width="300" />
        <el-table-column prop="name" label="用户" width="140" />
        <el-table-column label="评价时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button
              class="ai-draft-btn"
              size="small"
              :loading="draftingId === row.id"
              @click="aiDraft(row)"
            >
              AI 回复
            </el-button>
            <el-button type="primary" size="small" @click="openReply(row)">回复</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-table v-else v-loading="loading" :data="replied" stripe>
        <el-table-column prop="commentContent" label="原评价" min-width="240" />
        <el-table-column prop="content" label="我的回复" min-width="240" />
        <el-table-column label="回复时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        style="margin-top: 16px; justify-content: flex-end"
        layout="prev, pager, next"
        :total="total"
        :page-size="10"
        :current-page="page"
        @current-change="load"
      />
    </template>

    <el-dialog v-model="dialogVisible" :title="editingReplyId ? '编辑回复' : '回复评价'" width="520px">
      <p v-if="editingComment" class="muted" style="margin-top: 0; line-height: 1.7">
        原评价：{{ editingComment }}
      </p>
      <el-input v-model="content" type="textarea" :rows="4" maxlength="200" show-word-limit />
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { merchantApi } from '../api/merchant'
import { getShop } from '../session'
import type { Comment, Reply, Shop } from '../types'

const shop = ref<Shop | null>(getShop())
const tab = ref<'pending' | 'replied'>('pending')
const pending = ref<Comment[]>([])
const replied = ref<Reply[]>([])
const total = ref(0)
const page = ref(1)
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const content = ref('')
const editingComment = ref('')
const editingCommentId = ref<number | null>(null)
const editingReplyId = ref<number | null>(null)
const draftingId = ref<number | null>(null)

function formatTime(value?: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

async function load(current = 1) {
  if (!shop.value) return
  page.value = current
  loading.value = true
  try {
    if (tab.value === 'pending') {
      const res = await merchantApi.pendingComments(shop.value.id, current)
      pending.value = res.list
      total.value = res.total
    } else {
      const res = await merchantApi.replies(shop.value.id, current)
      replied.value = res.list
      total.value = res.total
    }
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  load(1)
}

function openReply(row: Comment) {
  editingReplyId.value = null
  editingCommentId.value = row.id
  editingComment.value = row.content
  content.value = ''
  dialogVisible.value = true
}

/** 让 AI 先生成草稿，商家在弹窗里改完再保存 */
async function aiDraft(row: Comment) {
  if (!shop.value) return
  openReply(row)
  draftingId.value = row.id
  try {
    const res = await merchantApi.aiReplyDraft(shop.value.id, row.id)
    content.value = res?.content?.reply || res?.text || ''
    if (res?.degraded) {
      ElMessage.warning('AI 暂时不可用，已填入通用回复，请手动修改')
    }
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    draftingId.value = null
  }
}

function openEdit(row: Reply) {
  editingReplyId.value = row.id
  editingCommentId.value = null
  editingComment.value = row.commentContent || ''
  content.value = row.content
  dialogVisible.value = true
}

async function submit() {
  if (!shop.value) return
  if (!content.value.trim()) {
    ElMessage.warning('回复内容不能为空')
    return
  }
  saving.value = true
  try {
    if (editingReplyId.value) {
      await merchantApi.updateReply(shop.value.id, editingReplyId.value, content.value.trim())
      ElMessage.success('已更新回复')
    } else if (editingCommentId.value) {
      await merchantApi.reply(shop.value.id, editingCommentId.value, content.value.trim())
      ElMessage.success('回复成功')
    }
    dialogVisible.value = false
    await load(page.value)
  } catch (e) {
    ElMessage.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

async function remove(row: Reply) {
  if (!shop.value) return
  try {
    await ElMessageBox.confirm('删除回复后可以重新回复这条评价，确定删除？', '删除回复', {
      type: 'warning',
    })
    await merchantApi.deleteReply(shop.value.id, row.id)
    ElMessage.success('已删除')
    await load(page.value)
  } catch (e) {
    if (e !== 'cancel') ElMessage.error((e as Error).message)
  }
}

onMounted(() => load(1))
</script>

<style scoped>
/* AI 按钮用紫蓝，和橙色业务按钮区分 */
.ai-draft-btn {
  --el-button-text-color: #5b6cff;
  --el-button-border-color: #d9d4ff;
  --el-button-bg-color: #f7f5ff;
  --el-button-hover-text-color: #fff;
  --el-button-hover-bg-color: #5b6cff;
  --el-button-hover-border-color: #5b6cff;
}
</style>
