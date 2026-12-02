<script setup>
import { ref, onMounted, watch } from 'vue'
import UploadView from './views/UploadView.vue'
import VerifyView from './views/VerifyView.vue'
import SimilarView from './views/SimilarView.vue'
import ListView from './views/ListView.vue'
import { api } from './api'

const tabs = [
  { key: 'upload', label: '内容存证', comp: UploadView },
  { key: 'verify', label: '内容查证', comp: VerifyView },
  { key: 'similar', label: '相似检索', comp: SimilarView },
  { key: 'list', label: '存证记录', comp: ListView }
]

// 用 hash 记住当前页，刷新不丢，也方便直接打开 http://localhost:5173/#list
const fromHash = location.hash.replace('#', '')
const active = ref(tabs.some((t) => t.key === fromHash) ? fromHash : 'upload')
watch(active, (v) => history.replaceState(null, '', '#' + v))

// 浏览器前进/后退、或直接改地址栏 hash 时要跟着切页
window.addEventListener('hashchange', () => {
  const h = location.hash.replace('#', '')
  if (h && tabs.some((t) => t.key === h) && h !== active.value) {
    active.value = h
  }
})

const chain = ref({ connected: null, blockNumber: null, total: null, error: '' })

async function refreshStatus() {
  try {
    const d = await api.health()
    chain.value.connected = d.connected
    chain.value.blockNumber = d.blockNumber
    chain.value.error = ''
  } catch (e) {
    chain.value.connected = false
    chain.value.error = e.message
  }
  try {
    const c = await api.count()
    chain.value.total = c.totalCount
  } catch {
    chain.value.total = null
  }
}

onMounted(refreshStatus)
</script>

<template>
  <div class="shell">
    <header>
      <div class="brand">
        <div class="logo">AI</div>
        <div>
          <h1>AI 内容可信存证平台</h1>
          <div class="sub">内容指纹 · 区块链存证 · 库链对账</div>
        </div>
      </div>

      <div class="status">
        <span v-if="chain.connected === null" class="muted">检测中…</span>
        <span v-else-if="chain.connected">
          <i class="dot ok"></i>链已连接 · 区块 {{ chain.blockNumber }} · 链上
          <b>{{ chain.total ?? '—' }}</b> 条
        </span>
        <span v-else class="off">
          <i class="dot bad"></i>链未就绪
        </span>
        <button class="btn-ghost" @click="refreshStatus">刷新</button>
      </div>
    </header>

    <nav>
      <button
        v-for="t in tabs"
        :key="t.key"
        :class="['tab', { on: active === t.key }]"
        @click="active = t.key"
      >
        {{ t.label }}
      </button>
    </nav>

    <main>
      <component :is="tabs.find((t) => t.key === active).comp" />
    </main>

    <footer>
      前端仅用于本机联调与演示 · 后端 Spring Boot + FISCO BCOS · 指纹 CLIP ViT-B/32（512 维）
    </footer>
  </div>
</template>

<style scoped>
.shell {
  max-width: 1120px;
  margin: 0 auto;
  padding: 0 20px 40px;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

main { flex: 1; }

header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 22px 0 18px;
  flex-wrap: wrap;
}

.brand { display: flex; align-items: center; gap: 12px; }

.logo {
  width: 38px; height: 38px;
  border-radius: 10px;
  background: var(--primary);
  color: #fff;
  font-weight: 700;
  display: grid;
  place-items: center;
  font-size: 15px;
  letter-spacing: .5px;
}

h1 { font-size: 17px; }
.sub { font-size: 12px; color: var(--muted); }

.status {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--muted);
}
.status b { color: var(--text); }
.off { color: var(--danger); }
.muted { color: var(--muted); }

.dot {
  display: inline-block;
  width: 7px; height: 7px;
  border-radius: 50%;
  margin-right: 6px;
  vertical-align: 1px;
}
.dot.ok { background: var(--ok); }
.dot.bad { background: var(--danger); }

nav {
  display: flex;
  gap: 4px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 18px;
}

.tab {
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  border-radius: 0;
  padding: 9px 16px;
  color: var(--muted);
  font-size: 14px;
}
.tab:hover { color: var(--text); }
.tab.on {
  color: var(--primary);
  border-bottom-color: var(--primary);
  font-weight: 600;
}

footer {
  margin-top: 28px;
  padding-top: 14px;
  border-top: 1px solid var(--line);
  font-size: 12px;
  color: var(--muted);
  text-align: center;
}
</style>
