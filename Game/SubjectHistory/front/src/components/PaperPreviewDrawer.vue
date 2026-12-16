<script setup>
import { computed, ref, watch } from 'vue'
import { Download } from '@element-plus/icons-vue'
import { FileViewer } from '@file-viewer/vue3'
import '@file-viewer/vue3/dist/file-viewer3.css'
import { wordRenderer } from '@file-viewer/renderer-word'
import cfg from '@/data/cfg.json'
import { useViewport } from '@/composables/useViewport'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  paper: { type: Object, default: null }
})

const emit = defineEmits(['update:modelValue', 'download'])

const drawerCfg = cfg.previewDrawer
const { isMobile } = useViewport()

const isLoading = ref(false)
const loadError = ref('')

watch(
  () => props.paper?.id,
  () => {
    loadError.value = ''
    isLoading.value = Boolean(props.paper?.fileUrl)
  },
  { immediate: true }
)

const normalizedFileName = computed(() => {
  const name = props.paper?.fileName || ''
  return name.replace(/\.(docx|doc)$/i, (ext) => ext.toLowerCase())
})

const viewerOptions = computed(() => ({
  theme: drawerCfg.viewerTheme,
  locale: drawerCfg.viewerLocale,
  rendererMode: 'replace',
  renderers: wordRenderer,
  docx: {
    worker: false
  },
  toolbar: {
    position: 'bottom-right',
    search: true,
    zoom: true,
    download: false,
    print: true,
    theme: false
  }
}))

function handleLoadStart() {
  isLoading.value = true
  loadError.value = ''
}

function handleLoadComplete() {
  isLoading.value = false
}

function handleViewerError(message) {
  isLoading.value = false
  loadError.value = message || drawerCfg.loadErrorText
}

function closeDrawer() {
  emit('update:modelValue', false)
}
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    :size="isMobile ? drawerCfg.mobileSize : drawerCfg.desktopSize"
    destroy-on-close
    class="word-preview-drawer"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <template #header>
      <div class="drawer-header-wrap">
        <span class="drawer-title">{{ drawerCfg.title }}</span>
        <div v-if="paper" class="drawer-actions">
          <el-button size="small" type="primary" :icon="Download" @click="emit('download', paper)">
            {{ drawerCfg.downloadBtnText }}
          </el-button>
        </div>
      </div>
    </template>

    <div v-if="paper" class="preview-layout">
      <!-- 试卷基础信息条 -->
      <div class="paper-info-strip">
        <h2 class="paper-info-title">{{ paper.title }}</h2>
        <div class="paper-info-meta">
          <span>{{ drawerCfg.metaLabels.year }}{{ paper.year }}{{ drawerCfg.metaLabels.yearSuffix }}</span>
          <span>{{ drawerCfg.metaLabels.province }}{{ paper.province }}</span>
          <span>{{ drawerCfg.metaLabels.grade }}{{ paper.grade }}</span>
          <span>{{ drawerCfg.metaLabels.subject }}{{ paper.subject }}</span>
          <span v-if="paper.paperLabel">{{ drawerCfg.metaLabels.paperLabel }}{{ paper.paperLabel }}</span>
        </div>
      </div>

      <!-- 文档预览区域 -->
      <div class="viewer-stage">
        <el-empty v-if="!paper.fileUrl" :description="drawerCfg.emptyFileText" />

        <div v-else-if="loadError" class="viewer-error-box">
          <el-alert type="warning" :title="drawerCfg.loadErrorText" :closable="false" show-icon />
          <el-button type="primary" :icon="Download" @click="emit('download', paper)">
            {{ drawerCfg.downloadBtnText }}
          </el-button>
        </div>

        <div v-else v-loading="isLoading" :element-loading-text="drawerCfg.loadingText" class="viewer-container">
          <FileViewer
            :key="paper.id"
            :url="paper.fileUrl"
            :filename="normalizedFileName"
            :name="normalizedFileName"
            :options="viewerOptions"
            @load-start="handleLoadStart"
            @load-complete="handleLoadComplete"
            @error="handleViewerError"
          />
        </div>
      </div>
    </div>

    <template #footer>
      <div class="drawer-footer">
        <el-button @click="closeDrawer">{{ drawerCfg.closeBtnText }}</el-button>
        <el-button v-if="paper" type="primary" :icon="Download" @click="emit('download', paper)">
          {{ drawerCfg.downloadBtnText }}
        </el-button>
      </div>
    </template>
  </el-drawer>
</template>

<style scoped>
.drawer-header-wrap {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  width: 100%;
  padding-right: 12px;
}

.drawer-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2329;
}

.drawer-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.preview-layout {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.paper-info-strip {
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  padding: 12px 16px;
  flex-shrink: 0;
}

.paper-info-title {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: #1f2329;
  line-height: 1.45;
}

.paper-info-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  font-size: 12px;
  color: #606266;
}

.viewer-stage {
  flex: 1;
  min-height: 360px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  overflow: hidden;
  background: #ececec;
  display: flex;
  flex-direction: column;
}

.viewer-container {
  flex: 1;
  width: 100%;
  height: 100%;
  min-height: 360px;
}

.viewer-error-box {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  padding: 24px;
  background: #ffffff;
}

.drawer-footer {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 10px;
}

@media (max-width: 768px) {
  .paper-info-strip {
    padding: 10px 12px;
  }

  .paper-info-title {
    font-size: 14px;
  }
}
</style>

<style>
.word-preview-drawer .el-drawer__body {
  padding: 14px 18px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

@media (max-width: 768px) {
  .word-preview-drawer .el-drawer__body {
    padding: 10px 12px;
  }
}
</style>
