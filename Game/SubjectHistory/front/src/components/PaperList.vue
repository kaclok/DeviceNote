<script setup>
import { computed, ref, watch } from 'vue'
import { Document, Grid, List, Clock, CollectionTag } from '@element-plus/icons-vue'
import cfg from '@/data/cfg.json'
import { PROVINCE_CITY_MAP } from '@/data/regions'
import { GRADES, SUBJECTS } from '@/data/exams'
import { useViewport } from '@/composables/useViewport'

const props = defineProps({
  papers: { type: Array, required: true }
})

const emit = defineEmits(['preview', 'download'])

const listCfg = cfg.paperList
const pageCfg = listCfg.pagination

const { isMobile } = useViewport()
const viewMode = ref(listCfg.defaultViewMode)
const currentPage = ref(1)
const pageSize = ref(pageCfg.defaultPageSize)

const provinceOrder = new Map(PROVINCE_CITY_MAP.map((p, idx) => [p.name, idx]))
const gradeOrder = new Map(GRADES.map((g, idx) => [g, idx]))
const subjectOrder = new Map(SUBJECTS.map((s, idx) => [s, idx]))

watch(
  () => props.papers,
  () => {
    currentPage.value = 1
  }
)

// 默认按 年份降序 -> 省份 -> 类型 -> 学科 排序
const sortedPapers = computed(() => {
  const fallbackOrder = Number.MAX_SAFE_INTEGER
  return [...props.papers].sort((a, b) => {
    if (b.year !== a.year) return b.year - a.year
    const provDiff =
      (provinceOrder.get(a.province) ?? fallbackOrder) -
      (provinceOrder.get(b.province) ?? fallbackOrder)
    if (provDiff !== 0) return provDiff
    const gradeDiff =
      (gradeOrder.get(a.grade) ?? fallbackOrder) -
      (gradeOrder.get(b.grade) ?? fallbackOrder)
    if (gradeDiff !== 0) return gradeDiff
    return (
      (subjectOrder.get(a.subject) ?? fallbackOrder) -
      (subjectOrder.get(b.subject) ?? fallbackOrder)
    )
  })
})

const pagedPapers = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  return sortedPapers.value.slice(start, start + pageSize.value)
})

function getGradeTagType(grade) {
  return listCfg.gradeTagTypes[grade] || 'primary'
}
</script>

<template>
  <section class="paper-list-section card-surface">
    <!-- 工具栏 -->
    <div class="list-toolbar">
      <div class="toolbar-left">
        <span class="total-badge">
          {{ listCfg.totalPrefix }} <strong>{{ papers.length }}</strong> {{ listCfg.totalSuffix }}
        </span>
      </div>

      <div class="toolbar-right">
        <el-button-group class="view-toggle">
          <el-button
            size="small"
            :type="viewMode === 'list' ? 'primary' : 'default'"
            :icon="List"
            @click="viewMode = 'list'"
          />
          <el-button
            size="small"
            :type="viewMode === 'grid' ? 'primary' : 'default'"
            :icon="Grid"
            @click="viewMode = 'grid'"
          />
        </el-button-group>
      </div>
    </div>

    <!-- 列表主体区 -->
    <div class="list-body">
      <!-- 空状态 -->
      <el-empty
        v-if="papers.length === 0"
        :description="listCfg.emptyText"
        :image-size="listCfg.emptyImageSize"
      />

      <!-- 列表视图 -->
      <div v-else-if="viewMode === 'list'" class="papers-list-view">
        <article v-for="paper in pagedPapers" :key="paper.id" class="paper-row-item">
          <div class="paper-icon-box" :class="`type-${paper.grade}`">
            <el-icon :size="listCfg.iconSize"><Document /></el-icon>
          </div>

          <div class="paper-main-info">
            <div class="paper-title-line">
              <h3 class="paper-title" @click="emit('preview', paper)">
                {{ paper.title }}
              </h3>
              <el-tag
                v-if="paper.isFeatured"
                size="small"
                effect="light"
                type="warning"
                class="featured-tag"
              >
                {{ listCfg.featuredText }}
              </el-tag>
            </div>

            <div class="paper-meta-line">
              <el-tag size="small" :type="getGradeTagType(paper.grade)" effect="plain">
                {{ paper.grade }}
              </el-tag>
              <el-tag size="small" type="info" effect="plain">
                {{ paper.subject }}
              </el-tag>
              <span class="meta-item">
                <el-icon><CollectionTag /></el-icon>
                {{ paper.province }}
              </span>
              <span v-if="paper.paperLabel" class="meta-item">{{ paper.paperLabel }}</span>
              <span v-if="paper.totalScore && paper.duration" class="meta-item">
                {{ listCfg.scorePrefix }} {{ paper.totalScore }} {{ listCfg.scoreUnit }} /
                {{ paper.duration }} {{ listCfg.durationUnit }}
              </span>
              <span v-if="paper.hasAnswer" class="answer-badge">{{ listCfg.hasAnswerText }}</span>
            </div>
          </div>

          <div class="paper-actions-col">
            <el-button size="small" type="primary" plain @click="emit('preview', paper)">
              {{ listCfg.previewBtnText }}
            </el-button>
            <el-button size="small" type="primary" @click="emit('download', paper)">
              {{ listCfg.downloadBtnText }}
            </el-button>
          </div>
        </article>
      </div>

      <!-- 卡片视图 -->
      <div v-else class="papers-grid-view">
        <div v-for="paper in pagedPapers" :key="paper.id" class="paper-grid-card">
          <div class="grid-card-top">
            <div class="grid-tags">
              <el-tag size="small" :type="getGradeTagType(paper.grade)">
                {{ paper.grade }}
              </el-tag>
              <el-tag size="small" type="info" effect="plain">
                {{ paper.subject }}
              </el-tag>
            </div>
            <span class="grid-year-badge">
              <el-icon><Clock /></el-icon> {{ paper.year }}{{ listCfg.yearSuffix }}
            </span>
          </div>

          <h3 class="grid-card-title" @click="emit('preview', paper)">
            {{ paper.title }}
          </h3>

          <div class="grid-card-sub">
            <span>{{ listCfg.provincePrefix }}{{ paper.province }}</span>
            <span v-if="paper.paperLabel">{{ paper.paperLabel }}</span>
          </div>

          <div class="grid-card-footer">
            <span v-if="paper.totalScore" class="grid-score-info">
              {{ listCfg.scorePrefix }} {{ paper.totalScore }} {{ listCfg.scoreUnit }}
            </span>
            <div class="grid-btns">
              <el-button size="small" plain type="primary" @click="emit('preview', paper)">
                {{ listCfg.previewShortText }}
              </el-button>
              <el-button size="small" type="primary" @click="emit('download', paper)">
                {{ listCfg.downloadShortText }}
              </el-button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 吸附底部居中的分页结构 -->
    <div class="pagination-wrap">
      <el-pagination
        v-model:current-page="currentPage"
        v-model:page-size="pageSize"
        :size="isMobile ? 'small' : 'default'"
        :page-sizes="pageCfg.pageSizes"
        :pager-count="isMobile ? pageCfg.mobilePagerCount : pageCfg.desktopPagerCount"
        :layout="isMobile ? pageCfg.mobileLayout : pageCfg.desktopLayout"
        :total="papers.length"
        background
      />
    </div>
  </section>
</template>

<style scoped>
.paper-list-section {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 18px 24px 0;
}

.list-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding-bottom: 14px;
  border-bottom: 1px solid #f0f2f5;
}

.total-badge {
  font-size: 14px;
  color: #4e5969;
}

.total-badge strong {
  color: var(--brand-primary);
  font-size: 16px;
}

.toolbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.list-body {
  flex: 1;
}

.papers-list-view {
  display: flex;
  flex-direction: column;
}

.paper-row-item {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px 8px;
  border-bottom: 1px solid #f2f3f5;
  transition: background-color 0.16s ease;
}

.paper-row-item:hover {
  background-color: #fafcff;
}

.paper-icon-box {
  flex: 0 0 44px;
  height: 44px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #eff6ff;
  color: #2563eb;
}

.paper-icon-box.type-高考 {
  background-color: #fef2f2;
  color: #dc2626;
}

.paper-icon-box.type-中考 {
  background-color: #eff6ff;
  color: #2563eb;
}

.paper-main-info {
  flex: 1;
  min-width: 0;
}

.paper-title-line {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.paper-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: #1f2329;
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.paper-title:hover {
  color: var(--brand-primary);
}

.paper-meta-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  font-size: 12px;
  color: #86909c;
}

.meta-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.answer-badge {
  color: #059669;
  background-color: #ecfdf5;
  padding: 1px 6px;
  border-radius: 4px;
  font-weight: 500;
}

.paper-actions-col {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 8px;
}

.papers-grid-view {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  padding-top: 16px;
}

.paper-grid-card {
  border: 1px solid #ebedf0;
  border-radius: 8px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  background: #ffffff;
  transition: all 0.2s ease;
}

.paper-grid-card:hover {
  border-color: #bfdbfe;
  box-shadow: 0 6px 18px rgba(37, 99, 235, 0.08);
  transform: translateY(-2px);
}

.grid-card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.grid-tags {
  display: flex;
  gap: 6px;
}

.grid-year-badge {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 12px;
  color: #86909c;
}

.grid-card-title {
  margin: 0 0 10px;
  font-size: 14px;
  line-height: 1.5;
  font-weight: 600;
  color: #1f2329;
  cursor: pointer;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.grid-card-title:hover {
  color: var(--brand-primary);
}

.grid-card-sub {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: #86909c;
  margin-bottom: 14px;
}

.grid-card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-top: 10px;
  border-top: 1px dashed #ebeef5;
}

.grid-score-info {
  font-size: 12px;
  color: #86909c;
}

.grid-btns {
  display: flex;
  gap: 6px;
  margin-left: auto;
}

/* 吸附底部居中分页 */
.pagination-wrap {
  position: sticky;
  bottom: 0;
  z-index: 15;
  margin-top: auto;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 14px 12px;
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(8px);
  border-top: 1px solid #f0f2f5;
  border-radius: 0 0 10px 10px;
}

.pagination-wrap :deep(.el-pagination) {
  flex-wrap: wrap;
  justify-content: center;
  row-gap: 6px;
}

@media (max-width: 992px) {
  .papers-grid-view {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 768px) {
  .paper-list-section {
    padding: 14px 14px 0;
  }

  .paper-row-item {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
    padding: 14px 2px;
  }

  .paper-icon-box {
    display: none;
  }

  .paper-title {
    white-space: normal;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
  }

  .paper-actions-col {
    width: 100%;
    justify-content: flex-end;
  }

  .papers-grid-view {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .pagination-wrap {
    padding: 12px 6px;
    border-radius: 0 0 8px 8px;
  }
}
</style>
