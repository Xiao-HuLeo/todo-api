<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  List,
  Flag,
  CircleCheck,
  Plus,
  Search,
  Check,
  Delete,
  Close,
  Sunny,
  Star,
  Calendar
} from '@element-plus/icons-vue'
import {
  listTodos,
  fetchCounts,
  createTodo,
  toggleTodo,
  updateTodo,
  deleteTodo
} from './api/todos'

const PAGE_SIZE = 20

// 四级重要程度。配色刻意避开纯红/纯橙/纯绿，统一降饱和度与明度，
// 保证四色在同一画面里不打架，同时保留"红=最紧急"的直觉。
const PRIORITIES = [
  { value: 'HIGH', label: '高', color: '#E5484D', soft: '#FDECEC' },
  { value: 'MEDIUM', label: '中', color: '#F08C2E', soft: '#FDF1E3' },
  { value: 'LOW', label: '低', color: '#3E9B6C', soft: '#E9F5EF' },
  { value: 'NONE', label: '不重要', color: '#B4B8BF', soft: '#F4F5F7' }
]

function priorityOf(value) {
  return PRIORITIES.find((p) => p.value === value) || PRIORITIES[3]
}

// 视图定义：query 会被原样传给后端，保证过滤与分页都在数据库侧完成
const views = [
  { key: 'all', name: '全部', icon: List, query: {} },
  { key: 'today', name: '我的一天', icon: Sunny, query: { dueDate: 'TODAY' } },
  { key: 'important', name: '重要', icon: Star, query: { priority: ['HIGH'] } },
  { key: 'planned', name: '计划', icon: Calendar, query: { hasDueDate: true, sort: 'DUE_DATE' } },
  { key: 'open', name: '未完成', icon: Flag, query: { done: false } },
  { key: 'done', name: '已完成', icon: CircleCheck, query: { done: true } }
]

const view = ref('all')
const keyword = ref('')
const searchInput = ref('')
const page = ref(1)
const todos = ref([])
const total = ref(0)
const loading = ref(false)
const counts = ref({ all: 0, open: 0, done: 0, today: 0, important: 0, planned: 0 })
const draftTitle = ref('')
const selected = ref(null)

const currentView = computed(() => views.find((v) => v.key === view.value))
const isEmpty = computed(() => !loading.value && todos.value.length === 0)
const todayText = computed(() => {
  const d = new Date()
  const week = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'][d.getDay()]
  return `${d.getFullYear()}年${d.getMonth() + 1}月${d.getDate()}日 ${week}`
})

function todayStr() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${m}-${day}`
}

function buildQuery() {
  const q = { ...currentView.value.query }
  if (q.dueDate === 'TODAY') {
    q.dueDate = todayStr()
  }
  return q
}

async function loadTodos() {
  loading.value = true
  try {
    const data = await listTodos({
      ...buildQuery(),
      keyword: keyword.value,
      page: page.value - 1,
      size: PAGE_SIZE
    })
    todos.value = data.items
    total.value = data.total
    if (selected.value) {
      const still = data.items.find((i) => i.id === selected.value.id)
      selected.value = still || null
    }
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function loadCounts() {
  try {
    counts.value = await fetchCounts()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function refresh() {
  loadTodos()
  loadCounts()
}

function switchView(key) {
  view.value = key
  // 视图过滤与搜索词是"与"关系，切换视图时清掉搜索词，
  // 否则新视图会被上一个搜索词继续过滤成空列表
  keyword.value = ''
  searchInput.value = ''
  page.value = 1
  selected.value = null
  loadTodos()
}

function applySearch() {
  keyword.value = searchInput.value.trim()
  page.value = 1
  loadTodos()
}

function clearSearch() {
  keyword.value = ''
  searchInput.value = ''
  page.value = 1
  loadTodos()
}

function onPageChange(next) {
  page.value = next
  loadTodos()
}

// 判断一条待办在当前视图（含搜索词）下是否可见，用于添加后给出明确反馈
function isVisibleInCurrentView(item) {
  const q = currentView.value.query
  if (keyword.value && !item.title.toLowerCase().includes(keyword.value.toLowerCase())) {
    return false
  }
  if (q.done !== undefined && item.done !== q.done) {
    return false
  }
  if (q.priority && !q.priority.includes(item.priority)) {
    return false
  }
  if (q.hasDueDate && !item.dueDate) {
    return false
  }
  if (q.dueDate === 'TODAY' && item.dueDate !== todayStr()) {
    return false
  }
  return true
}

async function addTodo() {
  const title = draftTitle.value.trim()
  if (!title) {
    return
  }
  try {
    const created = await createTodo({ title, priority: 'NONE' })
    draftTitle.value = ''
    page.value = 1
    refresh()
    if (!isVisibleInCurrentView(created)) {
      ElMessage.info(`已添加，但当前视图「${currentView.value.name}」不显示它`)
    }
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function onToggleDone(row) {
  try {
    await toggleTodo(row.id)
    refresh()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function saveTodo(row, patch) {
  const payload = {
    title: row.title,
    description: row.description,
    priority: row.priority,
    dueDate: row.dueDate,
    ...patch
  }
  try {
    const updated = await updateTodo(row.id, payload)
    const index = todos.value.findIndex((i) => i.id === row.id)
    if (index >= 0) {
      todos.value[index] = updated
    }
    if (selected.value && selected.value.id === row.id) {
      selected.value = updated
    }
    // 重要程度与完成状态会影响各视图的归属，需要刷新侧边栏计数
    if ('priority' in patch || 'dueDate' in patch || 'done' in patch) {
      loadCounts()
    }
  } catch (e) {
    ElMessage.error(e.message)
    loadTodos()
  }
}

function setPriority(row, priority) {
  if (row.priority === priority) {
    return
  }
  saveTodo(row, { priority })
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除「${row.title}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await deleteTodo(row.id)
    if (selected.value && selected.value.id === row.id) {
      selected.value = null
    }
    if (todos.value.length === 1 && page.value > 1) {
      page.value = page.value - 1
    }
    refresh()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(refresh)
</script>

<template>
  <div class="app">
    <aside class="side">
      <div class="profile">
        <div class="avatar">我</div>
        <div class="profile-name">我的待办</div>
      </div>

      <nav class="nav">
        <button
          v-for="v in views"
          :key="v.key"
          class="nav-item"
          :class="{ active: view === v.key }"
          @click="switchView(v.key)"
        >
          <el-icon :size="16"><component :is="v.icon" /></el-icon>
          <span class="nav-name">{{ v.name }}</span>
          <span class="nav-count">{{ counts[v.key] }}</span>
        </button>
      </nav>

      <div class="legend">
        <div class="legend-title">重要程度</div>
        <div v-for="p in PRIORITIES" :key="p.value" class="legend-item">
          <span class="legend-bar" :style="{ background: p.color }"></span>
          <span>{{ p.label }}</span>
        </div>
      </div>
    </aside>

    <main class="main">
      <header class="head">
        <div>
          <h1 class="head-title">{{ currentView.name }}</h1>
          <div class="head-sub">{{ todayText }} · {{ total }} 项</div>
        </div>
        <el-input
          v-model="searchInput"
          class="search"
          placeholder="搜索"
          clearable
          :prefix-icon="Search"
          @keyup.enter="applySearch"
          @clear="clearSearch"
        />
      </header>

      <div class="add">
        <button
          class="add-btn"
          title="添加任务"
          :disabled="!draftTitle.trim()"
          @click="addTodo"
        >
          <el-icon :size="14"><Plus /></el-icon>
        </button>
        <input
          v-model="draftTitle"
          class="add-input"
          placeholder="添加任务"
          @keyup.enter="addTodo"
        />
      </div>

      <div class="list" v-loading="loading">
        <div v-if="isEmpty" class="empty">没有任务</div>

        <div
          v-for="row in todos"
          :key="row.id"
          class="row"
          :class="{ active: selected && selected.id === row.id }"
          :style="{
            '--p': priorityOf(row.priority).color,
            '--p-soft': priorityOf(row.priority).soft
          }"
          @click="selected = row"
        >
          <button
            class="check"
            :class="{ on: row.done }"
            :title="row.done ? '标记为未完成' : '标记为已完成'"
            @click.stop="onToggleDone(row)"
          >
            <el-icon v-if="row.done" :size="12"><Check /></el-icon>
          </button>

          <span class="row-title" :class="{ done: row.done }">{{ row.title }}</span>
          <span v-if="row.dueDate" class="row-date">{{ row.dueDate }}</span>
          <span class="row-prio">{{ priorityOf(row.priority).label }}</span>
        </div>
      </div>

      <footer class="foot">
        <span class="foot-hint">数据保存在本机</span>
        <el-pagination
          v-if="total > PAGE_SIZE"
          layout="prev, pager, next"
          :current-page="page"
          :page-size="PAGE_SIZE"
          :total="total"
          @current-change="onPageChange"
        />
      </footer>
    </main>

    <aside v-if="selected" class="detail">
      <div class="detail-head">
        <button class="icon-btn" title="关闭" @click="selected = null">
          <el-icon :size="14"><Close /></el-icon>
        </button>
      </div>

      <div class="detail-body">
        <input
          class="detail-title"
          :value="selected.title"
          @change="(e) => saveTodo(selected, { title: e.target.value.trim() || selected.title })"
        />

        <div class="field">
          <label class="field-label">备注</label>
          <textarea
            class="field-textarea"
            rows="4"
            placeholder="添加备注"
            :value="selected.description || ''"
            @change="(e) => saveTodo(selected, { description: e.target.value })"
          ></textarea>
        </div>

        <div class="field">
          <label class="field-label">截止日期</label>
          <el-date-picker
            :model-value="selected.dueDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            clearable
            style="width: 100%"
            @update:model-value="(v) => saveTodo(selected, { dueDate: v })"
          />
        </div>

        <div class="field">
          <label class="field-label">重要程度</label>
          <div class="prio-picker">
            <button
              v-for="p in PRIORITIES"
              :key="p.value"
              class="prio-chip"
              :class="{ active: selected.priority === p.value }"
              :style="{
                '--p': p.color,
                '--p-soft': p.soft
              }"
              @click="setPriority(selected, p.value)"
            >
              <span class="prio-dot"></span>
              <span>{{ p.label }}</span>
            </button>
          </div>
        </div>

        <button class="delete-btn" @click="onDelete(selected)">
          <el-icon :size="14"><Delete /></el-icon>
          <span>删除任务</span>
        </button>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.app {
  --accent: #0067c0;
  --accent-hover: #005ba8;
  --side-bg: #f3f3f3;
  --hover-bg: #f5f5f5;
  --line: #e5e5e5;
  --text: #1b1b1b;
  --text-sub: #5d5d5d;
  display: flex;
  height: 100vh;
  font-family: 'Segoe UI', 'Microsoft YaHei UI', 'Microsoft YaHei', sans-serif;
  color: var(--text);
  background: #fff;
}

.side {
  width: 220px;
  flex: none;
  background: var(--side-bg);
  border-right: 1px solid var(--line);
  padding: 16px 8px;
  display: flex;
  flex-direction: column;
}

.profile {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 12px 18px;
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--accent);
  color: #fff;
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.profile-name {
  font-size: 14px;
  font-weight: 600;
}

.nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  height: 36px;
  padding: 0 12px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--text);
  font-size: 14px;
  font-family: inherit;
  cursor: pointer;
  text-align: left;
  position: relative;
}

.nav-item:hover {
  background: #e9e9e9;
}

.nav-item.active {
  background: #e5e5e5;
  font-weight: 600;
}

.nav-item.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 8px;
  bottom: 8px;
  width: 3px;
  border-radius: 2px;
  background: var(--accent);
}

.nav-name {
  flex: 1;
}

.nav-count {
  font-size: 12px;
  color: var(--text-sub);
  font-weight: 400;
}

.legend {
  margin-top: auto;
  padding: 12px 12px 4px;
  border-top: 1px solid var(--line);
}

.legend-title {
  font-size: 11px;
  color: var(--text-sub);
  margin-bottom: 8px;
  letter-spacing: 0.5px;
}

.legend-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--text-sub);
  height: 22px;
}

.legend-bar {
  width: 14px;
  height: 4px;
  border-radius: 2px;
  flex: none;
}

.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  padding: 24px 28px 12px;
}

.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.head-title {
  margin: 0;
  font-size: 28px;
  font-weight: 600;
  line-height: 1.2;
}

.head-sub {
  margin-top: 6px;
  font-size: 13px;
  color: var(--text-sub);
}

.search {
  width: 200px;
}

.add {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 44px;
  padding: 0 10px;
  border-radius: 6px;
  border: 1px solid transparent;
}

.add:hover {
  background: var(--hover-bg);
  border-color: var(--line);
}

.add-btn {
  width: 20px;
  height: 20px;
  flex: none;
  border: none;
  border-radius: 50%;
  background: var(--accent);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background 0.12s, opacity 0.12s;
}

.add-btn:hover {
  background: var(--accent-hover);
}

/* 标题为空时禁用：把"点了没反应"变成"一眼就知道点不了" */
.add-btn:disabled {
  background: #c8c8c8;
  cursor: not-allowed;
}

.add-btn:disabled:hover {
  background: #c8c8c8;
}

.add-input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
  font-family: inherit;
  color: var(--text);
}

.list {
  flex: 1;
  overflow: auto;
  margin-top: 6px;
}

.empty {
  padding: 48px 0;
  text-align: center;
  font-size: 14px;
  color: var(--text-sub);
}

.row {
  display: flex;
  align-items: center;
  gap: 12px;
  height: 44px;
  padding: 0 12px;
  margin-bottom: 6px;
  border-radius: 8px;
  /* 重要程度用左侧色条 + 浅色描边表达，不占用行内空间 */
  border: 1px solid color-mix(in srgb, var(--p) 22%, #fff);
  border-left: 4px solid var(--p);
  background: color-mix(in srgb, var(--p) 5%, #fff);
  cursor: pointer;
  transition: background 0.14s, border-color 0.14s, box-shadow 0.14s;
}

.row:hover {
  background: color-mix(in srgb, var(--p) 9%, #fff);
  border-color: color-mix(in srgb, var(--p) 34%, #fff);
  border-left-color: var(--p);
}

.row.active {
  background: color-mix(in srgb, var(--p) 13%, #fff);
  border-color: color-mix(in srgb, var(--p) 45%, #fff);
  box-shadow: 0 1px 6px color-mix(in srgb, var(--p) 16%, transparent);
}

.check {
  width: 20px;
  height: 20px;
  flex: none;
  border-radius: 50%;
  border: 1.5px solid #8a8a8a;
  background: transparent;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  padding: 0;
}

.check:hover {
  border-color: var(--accent);
}

.check.on {
  background: var(--accent);
  border-color: var(--accent);
}

.row-title {
  flex: 1;
  min-width: 0;
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-title.done {
  color: var(--text-sub);
  text-decoration: line-through;
}

.row-date {
  font-size: 12px;
  color: var(--text-sub);
  flex: none;
}

.row-prio {
  flex: none;
  min-width: 20px;
  padding: 1px 7px;
  border-radius: 999px;
  background: color-mix(in srgb, var(--p) 14%, #fff);
  color: color-mix(in srgb, var(--p) 72%, #333);
  font-size: 11px;
  font-weight: 600;
  text-align: center;
  letter-spacing: 0.5px;
}

.prio-picker {
  display: flex;
  gap: 6px;
}

.prio-chip {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 34px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: #fff;
  color: var(--text-sub);
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
  transition: background 0.12s, border-color 0.12s, color 0.12s;
}

.prio-chip:hover {
  background: var(--p-soft);
  border-color: color-mix(in srgb, var(--p) 40%, #fff);
}

.prio-chip.active {
  background: var(--p-soft);
  border-color: var(--p);
  color: color-mix(in srgb, var(--p) 78%, #222);
  font-weight: 600;
}

.prio-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--p);
  flex: none;
}

.foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 8px;
  min-height: 32px;
}

.foot-hint {
  font-size: 12px;
  color: var(--text-sub);
}

.detail {
  width: 300px;
  flex: none;
  border-left: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  background: #fff;
}

.detail-head {
  display: flex;
  justify-content: flex-end;
  padding: 10px 10px 0;
}

.icon-btn {
  width: 28px;
  height: 28px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--text-sub);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.icon-btn:hover {
  background: var(--hover-bg);
}

.detail-body {
  padding: 8px 20px 20px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  overflow: auto;
}

.detail-title {
  border: none;
  outline: none;
  font-size: 18px;
  font-weight: 600;
  font-family: inherit;
  color: var(--text);
  background: transparent;
  padding: 4px 0;
  border-bottom: 1px solid transparent;
}

.detail-title:focus {
  border-bottom-color: var(--accent);
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field-label {
  font-size: 12px;
  color: var(--text-sub);
}

.field-textarea {
  border: 1px solid var(--line);
  border-radius: 6px;
  padding: 8px;
  font-size: 13px;
  font-family: inherit;
  color: var(--text);
  resize: vertical;
  outline: none;
}

.field-textarea:focus {
  border-color: var(--accent);
}

.delete-btn {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  padding: 8px 12px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: #fff;
  color: #c42b1c;
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
}

.delete-btn:hover {
  background: #fdf3f2;
}
</style>
