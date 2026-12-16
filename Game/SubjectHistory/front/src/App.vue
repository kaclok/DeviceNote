<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Reading, RefreshLeft } from '@element-plus/icons-vue'
import cfg from '@/data/cfg.json'
import { ALL_PAPERS } from '@/data/exams'
import FilterPanel from '@/components/FilterPanel.vue'
import PaperList from '@/components/PaperList.vue'
import PaperPreviewDrawer from '@/components/PaperPreviewDrawer.vue'

const appCfg = cfg.app
const tagPrefixes = cfg.filters.tagPrefixes
const unlimitedVal = appCfg.unlimitedValue

// 默认全部选中“不限”
const filterYear = ref(unlimitedVal)
const filterProvince = ref(unlimitedVal)
const filterGrade = ref(unlimitedVal)
const filterSubject = ref(unlimitedVal)

const previewVisible = ref(false)
const currentPaper = ref(null)

onMounted(() => {
  document.title = appCfg.pageTitle
})

const filteredPapers = computed(() => {
  return ALL_PAPERS.filter((paper) => {
    if (filterYear.value !== unlimitedVal && paper.year !== filterYear.value) return false
    if (filterProvince.value !== unlimitedVal && paper.province !== filterProvince.value) return false
    if (filterGrade.value !== unlimitedVal && paper.grade !== filterGrade.value) return false
    if (filterSubject.value !== unlimitedVal && paper.subject !== filterSubject.value) return false
    return true
  })
})

const activeConditions = computed(() => {
  const tags = []
  if (filterYear.value !== unlimitedVal) {
    tags.push({
      key: 'year',
      label: `${tagPrefixes.year}${filterYear.value}${tagPrefixes.yearSuffix}`
    })
  }
  if (filterProvince.value !== unlimitedVal) {
    tags.push({ key: 'province', label: `${tagPrefixes.province}${filterProvince.value}` })
  }
  if (filterGrade.value !== unlimitedVal) {
    tags.push({ key: 'grade', label: `${tagPrefixes.grade}${filterGrade.value}` })
  }
  if (filterSubject.value !== unlimitedVal) {
    tags.push({ key: 'subject', label: `${tagPrefixes.subject}${filterSubject.value}` })
  }
  return tags
})

function removeCondition(key) {
  if (key === 'year') filterYear.value = unlimitedVal
  if (key === 'province') filterProvince.value = unlimitedVal
  if (key === 'grade') filterGrade.value = unlimitedVal
  if (key === 'subject') filterSubject.value = unlimitedVal
}

function resetAllFilters() {
  filterYear.value = unlimitedVal
  filterProvince.value = unlimitedVal
  filterGrade.value = unlimitedVal
  filterSubject.value = unlimitedVal
}

function handlePreview(paper) {
  currentPaper.value = paper
  previewVisible.value = true
}

async function handleDownload(paper) {
  if (!paper?.fileUrl) {
    ElMessage.warning(appCfg.downloadUnavailableText)
    return
  }

  const downloadName = paper.fileName || `${paper.title}.docx`
  try {
    const response = await fetch(paper.fileUrl)
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`)
    }
    const blob = await response.blob()
    const blobUrl = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = blobUrl
    link.download = downloadName
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    setTimeout(() => URL.revokeObjectURL(blobUrl), 1000)
    ElMessage.success(appCfg.downloadSuccessTemplate.replace('{fileName}', downloadName))
  } catch {
    ElMessage.error(appCfg.downloadErrorText)
  }
}
</script>

<template>
  <div class="app-shell">
    <!-- 顶部导航栏 -->
    <header class="top-header">
      <div class="page-container header-inner">
        <div class="brand-area">
          <div class="brand-logo">
            <el-icon :size="appCfg.brandIconSize"><Reading /></el-icon>
          </div>
          <div class="brand-text">
            <h1 class="brand-title">{{ appCfg.brandTitle }}</h1>
            <p class="brand-subtitle">{{ appCfg.brandSubtitle }}</p>
          </div>
        </div>
      </div>
    </header>

    <!-- 主内容区 -->
    <main class="page-container main-content">
      <!-- 多维度筛选面板（年份/省份/类型/学科） -->
      <FilterPanel
        v-model:year="filterYear"
        v-model:province="filterProvince"
        v-model:grade="filterGrade"
        v-model:subject="filterSubject"
      />

      <!-- 当前已选条件栏（重置条件位于“当前已选：”后面，选中条件前面） -->
      <div class="active-bar">
        <span class="active-bar-label">{{ appCfg.activeLabel }}</span>
        <el-button
          link
          type="primary"
          size="small"
          :icon="RefreshLeft"
          :disabled="activeConditions.length === 0"
          @click="resetAllFilters"
        >
          {{ appCfg.resetText }}
        </el-button>
        <template v-if="activeConditions.length > 0">
          <el-tag
            v-for="tag in activeConditions"
            :key="tag.key"
            closable
            size="small"
            effect="light"
            @close="removeCondition(tag.key)"
          >
            {{ tag.label }}
          </el-tag>
        </template>
        <span v-else class="active-empty-hint">{{ appCfg.activeEmptyText }}</span>
      </div>

      <!-- 试卷列表 -->
      <PaperList
        :papers="filteredPapers"
        @preview="handlePreview"
        @download="handleDownload"
      />
    </main>

    <!-- 试卷在线预览抽屉 -->
    <PaperPreviewDrawer
      v-model="previewVisible"
      :paper="currentPaper"
      @download="handleDownload"
    />
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  padding-bottom: 16px;
}

.top-header {
  background: #ffffff;
  border-bottom: 1px solid #e5e7eb;
  position: sticky;
  top: 0;
  z-index: 20;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.04);
}

.header-inner {
  min-height: 68px;
  padding-top: 10px;
  padding-bottom: 10px;
  display: flex;
  align-items: center;
  justify-content: flex-start;
}

.brand-area {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.brand-logo {
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: linear-gradient(135deg, #2563eb 0%, #3b82f6 100%);
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.25);
}

.brand-text {
  min-width: 0;
}

.brand-title {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: #1f2329;
  line-height: 1.2;
}

.brand-subtitle {
  margin: 2px 0 0;
  font-size: 12px;
  color: #86909c;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.main-content {
  flex: 1;
  padding-top: 18px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.active-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 4px 6px;
}

.active-bar-label {
  font-size: 13px;
  color: #606266;
}

.active-empty-hint {
  font-size: 13px;
  color: #86909c;
}

@media (max-width: 768px) {
  .app-shell {
    padding-bottom: 8px;
  }

  .header-inner {
    min-height: 58px;
    padding-top: 8px;
    padding-bottom: 8px;
  }

  .brand-logo {
    width: 34px;
    height: 34px;
    border-radius: 8px;
  }

  .brand-title {
    font-size: 16px;
  }

  .brand-subtitle {
    font-size: 11px;
  }

  .main-content {
    padding-top: 12px;
    gap: 10px;
  }
}
</style>
