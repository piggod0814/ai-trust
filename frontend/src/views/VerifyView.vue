<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { api, fmtTime } from '../api'

const file = ref(null)
const previewUrl = ref('')
const loading = ref(false)
const result = ref(null)
const error = ref('')

function pick(f) {
  if (!f) return
  if (!f.type.startsWith('image/')) {
    error.value = '先只支持图片（jpg / png / webp）。'
    return
  }
  file.value = f
  error.value = ''
  result.value = null
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = URL.createObjectURL(f)
}
function onDrop(e) { pick(e.dataTransfer.files?.[0]) }
function onChange(e) { pick(e.target.files?.[0]) }

/** 切到「相似检索」页：摘要查不到时最常用的下一步，别让用户自己找入口 */
function goSimilar() {
  location.hash = 'similar'
}

async function submit() {
  if (!file.value) { error.value = '请先选择要查证的内容'; return }
  loading.value = true
  error.value = ''
  result.value = null
  try {
    result.value = await api.queryByFile(file.value)
  } catch (e) {
    error.value = e.code === 503
      ? '指纹服务或链不可用，暂时无法查证。'
      : e.message
  } finally {
    loading.value = false
  }
}

onBeforeUnmount(() => {
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
})
</script>

<template>
  <div class="grid">
    <div class="card">
      <h3>上传待查证内容</h3>
      <p class="hint">系统会重新计算指纹，再去链上核对是否存在。</p>

      <label class="drop" @dragover.prevent @drop.prevent="onDrop">
        <input type="file" accept="image/*" hidden @change="onChange" />
        <template v-if="!previewUrl">
          <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#9aa4b8"
               stroke-width="1.6" stroke-linecap="round">
            <circle cx="10.5" cy="10.5" r="5.5" />
            <path d="M15 15l4 4" />
          </svg>
          <div class="drop-t">拖拽图片到这里，或点击选择</div>
        </template>
        <template v-else>
          <img :src="previewUrl" alt="预览" />
          <div class="drop-name">{{ file?.name }}</div>
        </template>
      </label>

      <div class="actions">
        <button class="btn-primary" :disabled="loading || !file" @click="submit">
          <span v-if="loading" class="spin"></span>{{ loading ? '查证中…' : '开始查证' }}
        </button>
      </div>

      <div v-if="error" class="alert bad">{{ error }}</div>
    </div>

    <div class="card">
      <template v-if="!result">
        <div class="empty">
          <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="#c3cbd9"
               stroke-width="1.6" stroke-linecap="round" style="margin-bottom: 10px">
            <circle cx="10.5" cy="10.5" r="5.5" />
            <path d="M15 15l4 4" />
          </svg>
          <div>查证结果会显示在这里</div>
        </div>
      </template>

      <!-- 命中 -->
      <template v-else-if="result.found">
        <div class="head">
          <span class="badge badge-ok">已存证</span>
          <span class="head-sub">该内容在链上存在记录</span>
        </div>

        <dl class="kv">
          <dt>指纹摘要</dt>
          <dd class="mono">{{ result.fingerprintKey }}</dd>

          <dt>内容类型</dt>
          <dd>{{ result.record?.contentType || '—' }}</dd>

          <dt>生成模型</dt>
          <dd>{{ result.record?.aiModel || '—' }}</dd>

          <dt>生成方</dt>
          <dd>{{ result.record?.creator || '—' }}</dd>

          <dt>上链时间</dt>
          <dd>{{ fmtTime(result.record?.timestamp) }}</dd>

          <dt>元数据</dt>
          <dd class="mono">{{ result.record?.metadata || '—' }}</dd>

          <dt>算法</dt>
          <dd>{{ result.algorithm || 'CLIP-ViT-B/32' }}</dd>
        </dl>

        <div class="tip ok">
          核对通过：这张图（或它的近似版本）曾经被存证，且链上摘要与本次计算结果一致。
        </div>
      </template>

      <!-- 未命中：这是正常业务结果，不是错误 -->
      <template v-else>
        <div class="head">
          <span class="badge badge-muted">未存证</span>
          <span class="head-sub">链上查不到这条指纹</span>
        </div>

        <p class="explain">
          这是一条<b>正常的业务结果</b>，不是故障。说明该内容此前没有走过存证流程。
          任何人都可以随时把它登记上去，登记后即获得不可篡改的存证凭证。
        </p>

        <dl class="kv">
          <dt>本次指纹</dt>
          <dd class="mono">{{ result.fingerprintKey }}</dd>
          <dt>算法</dt>
          <dd>{{ result.algorithm || 'CLIP-ViT-B/32' }}</dd>
        </dl>

        <div class="tip warn">
          提示：如果你确信这张图已经存证过却查不到，可能是模型版本变了导致指纹偏移，
          这时应改用「相似内容检索」，按向量相似度而不是摘要去匹配。
        </div>

        <div class="actions" style="margin-top: 12px">
          <button class="btn-ghost" @click="goSimilar">用相似检索再找一次</button>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  align-items: start;
}
@media (max-width: 860px) {
  .grid { grid-template-columns: 1fr; }
}

h3 { font-size: 15px; margin-bottom: 4px; }
.hint { font-size: 12px; color: var(--muted); margin-bottom: 12px; }

.drop {
  display: grid;
  place-items: center;
  min-height: 200px;
  border: 1.5px dashed #c8d0e0;
  border-radius: 10px;
  background: #fbfcfe;
  cursor: pointer;
  padding: 14px;
  text-align: center;
  transition: all .15s;
}
.drop:hover { border-color: var(--primary); background: var(--primary-soft); }
.drop img { max-width: 100%; max-height: 200px; border-radius: 6px; display: block; }
.drop-ico { font-size: 24px; }
.drop-t { font-size: 13px; margin-top: 8px; }
.drop-name { font-size: 12px; color: var(--muted); margin-top: 8px; word-break: break-all; }

.actions { display: flex; gap: 10px; margin-top: 16px; }

.alert {
  margin-top: 14px;
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 13px;
  background: var(--danger-soft);
  color: var(--danger);
}

.head { display: flex; align-items: center; gap: 10px; margin-bottom: 14px; }
.head-sub { font-size: 12.5px; color: var(--muted); }

.explain { font-size: 13px; color: var(--muted); margin-bottom: 14px; line-height: 1.7; }

.tip {
  margin-top: 16px;
  padding: 10px 12px;
  border-radius: 6px;
  font-size: 12.5px;
  line-height: 1.6;
  border-left: 3px solid;
}
.tip.ok { background: var(--ok-soft); border-color: var(--ok); color: #1a5c30; }
.tip.warn { background: var(--warn-soft); border-color: var(--warn); color: #8a4d13; }
</style>
