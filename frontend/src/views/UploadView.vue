<script setup>
import { ref, onBeforeUnmount } from 'vue'
import { api, short } from '../api'

const file = ref(null)
const previewUrl = ref('')
const aiModel = ref('StableDiffusion-v2')
const creator = ref('platform_A')
const loading = ref(false)
const result = ref(null)
const error = ref('')
const errorHint = ref('')

function pick(f) {
  if (!f) return
  if (!f.type.startsWith('image/')) {
    error.value = '先只支持图片（jpg / png / webp）。文本与视频的指纹接口尚未开放。'
    return
  }
  file.value = f
  error.value = ''
  errorHint.value = ''
  result.value = null
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = URL.createObjectURL(f)
}

function onDrop(e) {
  pick(e.dataTransfer.files?.[0])
}
function onChange(e) {
  pick(e.target.files?.[0])
}
function reset() {
  file.value = null
  result.value = null
  error.value = ''
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = ''
}

async function submit() {
  if (!file.value) {
    error.value = '请先选择要存证的内容'
    return
  }
  loading.value = true
  error.value = ''
  errorHint.value = ''
  result.value = null
  try {
    result.value = await api.upload(file.value, aiModel.value, creator.value)
  } catch (e) {
    error.value = e.message
    if (e.code === 503) {
      errorHint.value =
        '指纹服务不可用。检查 ai-trust\\fingerprint-local\\启动本地指纹服务.bat 是否已运行（端口 8100）。'
    }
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
    <!-- 左：上传 -->
    <div class="col">
      <div class="card">
        <h3>① 上传要存证的内容</h3>
        <p class="hint">文件只在本地算指纹，不会上传到第三方服务。</p>

        <label class="drop" @dragover.prevent @drop.prevent="onDrop">
          <input type="file" accept="image/*" hidden @change="onChange" />
          <template v-if="!previewUrl">
            <div class="drop-ico">＋</div>
            <div class="drop-t">拖拽图片到这里，或点击选择</div>
            <div class="drop-s">jpg / png / webp，≤ 20 MB</div>
          </template>
          <template v-else>
            <img :src="previewUrl" alt="预览" />
            <div class="drop-name">{{ file?.name }}</div>
          </template>
        </label>

        <div class="field-row" style="margin-top: 14px">
          <div class="field">
            <label>生成模型 aiModel</label>
            <input v-model="aiModel" type="text" placeholder="StableDiffusion-v2" />
          </div>
          <div class="field">
            <label>生成方 creator</label>
            <input v-model="creator" type="text" placeholder="platform_A" />
          </div>
        </div>

        <div class="actions">
          <button class="btn-primary" :disabled="loading || !file" @click="submit">
            <span v-if="loading" class="spin"></span>{{ loading ? '上链中…' : '开始存证' }}
          </button>
          <button class="btn-ghost" :disabled="loading" @click="reset">清空</button>
        </div>

        <div v-if="error" class="alert bad">
          <b>{{ error }}</b>
          <p v-if="errorHint">{{ errorHint }}</p>
        </div>
      </div>
    </div>

    <!-- 右：结果 -->
    <div class="col">
      <div class="card result">
        <template v-if="!result">
          <div class="empty">
            <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="#c3cbd9"
                 stroke-width="1.6" stroke-linecap="round" style="margin-bottom: 10px">
              <path d="M9.5 12h5" />
              <path d="M10.5 8H8a4 4 0 0 0 0 8h2.5" />
              <path d="M13.5 8H16a4 4 0 0 1 0 8h-2.5" />
            </svg>
            <div>存证完成后，这里显示链上凭证</div>
          </div>
        </template>

        <template v-else>
          <div class="head">
            <span :class="['badge', result.alreadyExists ? 'badge-warn' : 'badge-ok']">
              {{ result.alreadyExists ? '该内容已存证过' : '存证成功' }}
            </span>
            <span v-if="result.indexed === false" class="badge badge-muted">索引待补</span>
          </div>

          <p v-if="result.message" class="msg">{{ result.message }}</p>

          <dl class="kv">
            <dt>指纹摘要</dt>
            <dd class="mono">{{ result.fingerprintKey }}</dd>

            <dt>交易哈希</dt>
            <dd class="mono">
              <template v-if="result.transactionHash">{{ result.transactionHash }}</template>
              <template v-else-if="result.record?.transactionHash">
                {{ result.record.transactionHash }}
              </template>
              <span v-else class="muted">— （本次未产生新交易，该内容此前已存证）</span>
            </dd>

            <dt>区块高度</dt>
            <dd class="mono">{{ result.blockNumber ?? result.record?.blockNumber ?? '—' }}</dd>

            <dt>内容类型</dt>
            <dd>{{ result.contentType || result.record?.contentType || '—' }}</dd>

            <dt>生成模型</dt>
            <dd>{{ result.record?.aiModel || result.aiModel || aiModel || '—' }}</dd>

            <dt>生成方</dt>
            <dd>{{ result.record?.creator || result.creator || creator || '—' }}</dd>

            <dt>指纹算法</dt>
            <dd>{{ result.algorithm || 'CLIP-ViT-B/32' }}<span v-if="result.vectorDim"> · {{ result.vectorDim }} 维</span></dd>
          </dl>

          <div class="tip">
            链上只保存指纹的 SHA-256 摘要（64 字符），原始 512 维向量留在本地库，
            按向量检索时才会用到。摘要单向不可逆，链上数据不泄露原图内容。
          </div>
        </template>
      </div>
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
  min-height: 190px;
  border: 1.5px dashed #c8d0e0;
  border-radius: 10px;
  background: #fbfcfe;
  cursor: pointer;
  padding: 14px;
  transition: all .15s;
  text-align: center;
}
.drop:hover { border-color: var(--primary); background: var(--primary-soft); }
.drop img {
  max-width: 100%;
  max-height: 200px;
  border-radius: 6px;
  display: block;
}
.drop-ico { font-size: 26px; color: #9aa4b8; line-height: 1; }
.drop-t { font-size: 13px; margin-top: 8px; }
.drop-s { font-size: 12px; color: var(--muted); margin-top: 3px; }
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

.result { min-height: 300px; }
.head { display: flex; gap: 8px; align-items: center; margin-bottom: 14px; }
.msg { font-size: 13px; color: var(--muted); margin-bottom: 12px; }
.muted { color: var(--muted); }

.tip {
  margin-top: 16px;
  padding: 10px 12px;
  background: var(--primary-soft);
  border-left: 3px solid var(--primary);
  border-radius: 6px;
  font-size: 12.5px;
  color: #33406b;
  line-height: 1.6;
}
</style>
