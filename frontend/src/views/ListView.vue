<script setup>
import { ref, computed, onMounted } from 'vue'
import { api, fmtTime, short } from '../api'

const items = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const error = ref('')

const reconciling = ref(false)
const report = ref(null)

const pageCount = computed(() => Math.max(1, Math.ceil(total.value / size)))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const d = await api.list(page.value, size)
    items.value = d.items || []
    total.value = Number(d.total || 0)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function doReconcile() {
  reconciling.value = true
  report.value = null
  try {
    report.value = await api.reconcile()
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    reconciling.value = false
  }
}

function go(p) {
  if (p < 1 || p > pageCount.value || p === page.value) return
  page.value = p
  load()
}

onMounted(load)
</script>

<template>
  <div>
    <!-- 顶部统计条 -->
    <div class="bar card">
      <div class="stat">
        <div class="stat-n">{{ total }}</div>
        <div class="stat-l">索引库记录数</div>
      </div>
      <div class="bar-actions">
        <button class="btn-ghost" :disabled="loading" @click="load">刷新</button>
        <button class="btn-primary" :disabled="reconciling" @click="doReconcile">
          <span v-if="reconciling" class="spin"></span>{{ reconciling ? '对账中…' : '与链对账' }}
        </button>
      </div>
    </div>

    <!-- 对账报告 -->
    <div v-if="report" class="card report">
      <div class="head">
        <span :class="['badge', report.countMatched ? 'badge-ok' : 'badge-warn']">
          {{ report.countMatched ? '库链一致' : '库链数量不一致' }}
        </span>
        <span class="head-sub">
          库 {{ report.dbCount }} 条 · 链 {{ report.chainCount }} 条
        </span>
      </div>
      <dl class="kv" style="grid-template-columns: 96px 1fr 96px 1fr">
        <dt>核对</dt><dd>{{ report.checked }} 条</dd>
        <dt>确认</dt><dd>{{ report.confirmed }} 条</dd>
        <dt>清除</dt><dd>{{ report.removed }} 条</dd>
        <dt>跳过</dt><dd>{{ report.skipped }} 条</dd>
      </dl>
      <p class="note">
        对账以链为准：链上查得到的记录保留并标记已确认；链上查不到的库内记录会被删除；
        链不可达时只跳过不删（避免因网络问题误删真实数据）。
        数量不一致时先看「清除」是否为 0 —— 为 0 说明库里的记录全部能在链上找到，
        差额来自链上有、库里没有的历史记录（早期测试数据或由其他客户端写入），属于正常情况。
      </p>
    </div>

    <div v-if="error" class="card alert">{{ error }}</div>

    <!-- 表格 -->
    <div class="card table-card">
      <table v-if="items.length">
        <thead>
          <tr>
            <th style="width: 56px">#</th>
            <th>指纹摘要</th>
            <th style="width: 76px">类型</th>
            <th>生成模型</th>
            <th>交易哈希</th>
            <th style="width: 78px">区块</th>
            <th style="width: 150px">上链时间</th>
            <th style="width: 86px">状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in items" :key="r.id">
            <td class="muted">{{ r.id }}</td>
            <td class="mono" :title="r.fingerprintKey">{{ short(r.fingerprintKey, 12, 6) }}</td>
            <td>{{ r.contentType || '—' }}</td>
            <td>{{ r.aiModel || '—' }}</td>
            <td class="mono" :title="r.txHash">{{ r.txHash ? short(r.txHash, 10, 6) : '—' }}</td>
            <td class="mono">{{ r.blockNumber ?? '—' }}</td>
            <td>{{ fmtTime(r.timestamp) }}</td>
            <td>
              <span v-if="r.synced && r.txHash" class="badge badge-ok">已上链</span>
              <span v-else-if="r.synced" class="badge badge-muted" title="链上已存在同一指纹，本地记录未回填交易哈希">
                链上已存在
              </span>
              <span v-else class="badge badge-warn">仅本地</span>
            </td>
          </tr>
        </tbody>
      </table>

      <div v-else-if="loading" class="empty">加载中…</div>
      <div v-else class="empty">还没有存证记录，去「内容存证」上传第一张图</div>

      <div class="pager" v-if="total > size">
        <button class="btn-ghost" :disabled="page <= 1" @click="go(page - 1)">上一页</button>
        <span class="pager-info">{{ page }} / {{ pageCount }}</span>
        <button class="btn-ghost" :disabled="page >= pageCount" @click="go(page + 1)">下一页</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  margin-bottom: 14px;
}
.stat { display: flex; align-items: baseline; gap: 10px; }
.stat-n { font-size: 22px; font-weight: 700; color: var(--primary); }
.stat-l { font-size: 12.5px; color: var(--muted); }
.bar-actions { display: flex; gap: 10px; }

.report { margin-bottom: 14px; }
.head { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; }
.head-sub { font-size: 12.5px; color: var(--muted); }
.note {
  margin-top: 12px;
  font-size: 12.5px;
  color: var(--muted);
  line-height: 1.6;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
}

.alert {
  margin-bottom: 14px;
  background: var(--danger-soft);
  color: var(--danger);
  font-size: 13px;
}

.table-card { padding: 0; overflow: hidden; }
table { width: 100%; }

.muted { color: var(--muted); }

.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  padding: 12px;
  border-top: 1px solid var(--line);
}
.pager-info { font-size: 12.5px; color: var(--muted); }
</style>
