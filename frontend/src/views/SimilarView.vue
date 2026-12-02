<script setup>
import { ref, computed, onBeforeUnmount } from 'vue'
import { api, fmtTime, short } from '../api'

const file = ref(null)
const previewUrl = ref('')
const topK = ref(3)
const minSimilarity = ref(0.85)
const loading = ref(false)
const result = ref(null)
const error = ref('')
const errorHint = ref('')

const THRESHOLD_NOTE = [
  { from: 0.93, label: '几乎同一张图', hint: '压缩、缩放、轻微裁剪后仍会落在这里' },
  { from: 0.85, label: '高度相似', hint: '同一内容经过较明显加工，或同批次近似生成' }
]

function pick(f) {
  if (!f) return
  if (!f.type.startsWith('image/')) {
    error.value = '先只支持图片（jpg / png / webp）。'
    return
  }
  file.value = f
  error.value = ''
  errorHint.value = ''
  result.value = null
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = URL.createObjectURL(f)
}
function onDrop(e) { pick(e.dataTransfer.files?.[0]) }
function onChange(e) { pick(e.target.files?.[0]) }
function reset() {
  file.value = null
  result.value = null
  error.value = ''
  errorHint.value = ''
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = ''
}

async function submit() {
  if (!file.value) { error.value = '请先选择要检索的图片'; return }
  loading.value = true
  error.value = ''
  errorHint.value = ''
  result.value = null
  try {
    const k = Math.max(1, Math.min(Number(topK.value) || 3, 50))
    const s = Math.max(0, Math.min(Number(minSimilarity.value) || 0.85, 1))
    topK.value = k
    minSimilarity.value = s
    result.value = await api.similar(file.value, k, s)
  } catch (e) {
    error.value = e.message
    if (e.code === 503) {
      errorHint.value =
        '指纹服务不可用。相似检索也必须先算指纹，检查 ai-trust\\fingerprint-local\\启动本地指纹服务.bat 是否已运行（端口 8100）。'
    }
  } finally {
    loading.value = false
  }
}

function pct(v) { return (Number(v) * 100).toFixed(2) + '%' }
function barWidth(v) { return Math.max(3, Math.min(100, Number(v) * 100)) + '%' }
function tier(v) { return Number(v) >= 0.93 ? 'strong' : 'near' }

const matches = computed(() => result.value?.matches || [])

onBeforeUnmount(() => {
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
})
</script>

<template>
  <div class="grid">
    <!-- 左：上传与参数 -->
    <div class="card">
      <h3>按向量找相似内容</h3>
      <p class="hint">
        不用摘要匹配，改比 512 维向量的余弦相似度。
        压缩、缩放、轻微裁剪后摘要会变，但向量几乎不变，所以能认出来。
      </p>

      <label class="drop" @dragover.prevent @drop.prevent="onDrop">
        <input type="file" accept="image/*" hidden @change="onChange" />
        <template v-if="!previewUrl">
          <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#9aa4b8"
               stroke-width="1.6" stroke-linecap="round">
            <path d="M9.5 12h5" />
            <path d="M10.5 8H8a4 4 0 0 0 0 8h2.5" />
            <path d="M13.5 8H16a4 4 0 0 1 0 8h-2.5" />
          </svg>
          <div class="drop-t">拖拽图片到这里，或点击选择</div>
        </template>
        <template v-else>
          <img :src="previewUrl" alt="预览" />
          <div class="drop-name">{{ file?.name }}</div>
        </template>
      </label>

      <div class="field-row" style="margin-top: 14px">
        <div class="field">
          <label>返回条数 topK（1–50）</label>
          <input v-model="topK" type="text" placeholder="3" />
        </div>
        <div class="field">
          <label>相似度下限（0–1）</label>
          <input v-model="minSimilarity" type="text" placeholder="0.85" />
        </div>
      </div>

      <div class="actions">
        <button class="btn-primary" :disabled="loading || !file" @click="submit">
          <span v-if="loading" class="spin"></span>{{ loading ? '检索中…' : '开始检索' }}
        </button>
        <button class="btn-ghost" :disabled="loading" @click="reset">清空</button>
      </div>

      <div v-if="error" class="alert bad">
        <b>{{ error }}</b>
        <p v-if="errorHint">{{ errorHint }}</p>
      </div>

      <div class="legend">
        <div class="legend-t">相似度怎么看</div>
        <div v-for="t in THRESHOLD_NOTE" :key="t.from" class="legend-row">
          <span class="legend-num mono">≥ {{ t.from }}</span>
          <span class="legend-label">{{ t.label }}</span>
          <span class="legend-hint">{{ t.hint }}</span>
        </div>
        <div class="legend-row">
          <span class="legend-num mono">&lt; 0.85</span>
          <span class="legend-label">不返回</span>
          <span class="legend-hint">CLIP 对两张无关的图也能算出 0.79，低于阈值的结果没有意义</span>
        </div>
      </div>
    </div>

    <!-- 右：结果 -->
    <div class="card result">
      <template v-if="!result">
        <div class="empty">
          <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="#c3cbd9"
               stroke-width="1.6" stroke-linecap="round" style="margin-bottom: 10px">
            <circle cx="10.5" cy="10.5" r="5.5" />
            <path d="M15 15l4 4" />
          </svg>
          <div>检索结果会显示在这里</div>
        </div>
      </template>

      <template v-else>
        <div class="head">
          <span :class="['badge', matches.length ? 'badge-ok' : 'badge-muted']">
            {{ matches.length ? `找到 ${matches.length} 条相似` : '没有相似记录' }}
          </span>
          <span class="head-sub">扫描 {{ result.scanned }} 条 · 阈值 {{ result.threshold }}</span>
        </div>

        <template v-if="matches.length">
          <p class="explain">
            相似度只用来<b>缩小范围</b>，是否可信看右边的链上核对标记：
            命中的摘要会回源链上查询，<b>链上没有的一律不算存证</b>。
          </p>

          <div class="hits">
            <div v-for="(m, i) in matches" :key="m.fingerprintKey" class="hit">
              <div class="hit-top">
                <span class="hit-idx">#{{ i + 1 }}</span>
                <span class="hit-sim mono">{{ pct(m.similarity) }}</span>
                <span v-if="m.foundOnChain" class="badge badge-ok">链上已确认</span>
                <span v-else class="badge badge-warn">链上查无此条</span>
              </div>

              <div class="bar">
                <i :class="['bar-fill', tier(m.similarity)]" :style="{ width: barWidth(m.similarity) }"></i>
              </div>

              <dl class="kv">
                <dt>指纹摘要</dt>
                <dd class="mono">{{ m.fingerprintKey }}</dd>

                <template v-if="m.foundOnChain && m.record">
                  <dt>内容类型</dt>
                  <dd>{{ m.record.contentType || '—' }}</dd>

                  <dt>生成模型</dt>
                  <dd>{{ m.record.aiModel || '—' }}</dd>

                  <dt>生成方</dt>
                  <dd>{{ m.record.creator || '—' }}</dd>

                  <dt>上链时间</dt>
                  <dd>{{ fmtTime(m.record.timestamp) }}</dd>

                  <dt>元数据</dt>
                  <dd class="mono">{{ m.record.metadata || '—' }}</dd>
                </template>
                <template v-else>
                  <dt>说明</dt>
                  <dd class="muted">索引里算出了高相似度，但链上没有对应记录，不作为存证展示。</dd>
                </template>
              </dl>
            </div>
          </div>

          <div class="tip warn">
            相似检索是「发现并指认」，不是「阻止篡改」。能认 JPEG 压缩、缩放、小幅裁剪；
            <b>认不出</b>大角度旋转、水平翻转、大面积涂抹、重新生成过的图。
          </div>
        </template>

        <template v-else>
          <p class="explain">
            索引里没有相似度超过 {{ result.threshold }} 的记录。
            这可能是内容确实没存证过，也可能加工幅度超出了 CLIP 的辨识范围。
          </p>
          <div class="tip warn">
            可以先把「相似度下限」调到 0.75 再试一次，看看最低能到多少 ——
            这是演示阈值作用的常用做法。
          </div>
        </template>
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
.hint { font-size: 12px; color: var(--muted); margin-bottom: 12px; line-height: 1.7; }

.drop {
  display: grid;
  place-items: center;
  min-height: 180px;
  border: 1.5px dashed #c8d0e0;
  border-radius: 10px;
  background: #fbfcfe;
  cursor: pointer;
  padding: 14px;
  text-align: center;
  transition: all .15s;
}
.drop:hover { border-color: var(--primary); background: var(--primary-soft); }
.drop img { max-width: 100%; max-height: 180px; border-radius: 6px; display: block; }
.drop-t { font-size: 13px; margin-top: 8px; }
.drop-name { font-size: 12px; color: var(--muted); margin-top: 8px; word-break: break-all; }

.actions { display: flex; gap: 10px; margin-top: 16px; }

.alert {
  margin-top: 14px;
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 13px;
}
.alert.bad { background: var(--danger-soft); color: var(--danger); }
.alert p { margin-top: 5px; font-size: 12px; opacity: .85; }

.legend {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}
.legend-t { font-size: 12px; color: var(--muted); margin-bottom: 8px; }
.legend-row {
  display: grid;
  grid-template-columns: 58px 74px 1fr;
  gap: 8px;
  font-size: 12px;
  padding: 3px 0;
}
.legend-num { color: var(--primary); }
.legend-label { font-weight: 600; }
.legend-hint { color: var(--muted); }

.result { min-height: 300px; }
.head { display: flex; gap: 8px; align-items: center; margin-bottom: 14px; flex-wrap: wrap; }
.head-sub { font-size: 12.5px; color: var(--muted); }

.explain { font-size: 13px; color: var(--muted); margin-bottom: 14px; line-height: 1.7; }
.muted { color: var(--muted); }

.hits { display: grid; gap: 12px; }
.hit {
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 12px 14px;
  background: #fcfdff;
}
.hit-top { display: flex; align-items: center; gap: 10px; margin-bottom: 8px; }
.hit-idx { font-size: 12px; color: var(--muted); }
.hit-sim { font-size: 15px; font-weight: 700; color: var(--primary); margin-right: auto; }

.bar {
  height: 5px;
  border-radius: 4px;
  background: #eef0f4;
  overflow: hidden;
  margin-bottom: 12px;
}
.bar-fill { display: block; height: 100%; border-radius: 4px; }
.bar-fill.strong { background: var(--ok); }
.bar-fill.near { background: var(--warn); }

.tip {
  margin-top: 16px;
  padding: 10px 12px;
  border-radius: 6px;
  font-size: 12.5px;
  line-height: 1.6;
  border-left: 3px solid;
}
.tip.warn { background: var(--warn-soft); border-color: var(--warn); color: #8a4d13; }
</style>
