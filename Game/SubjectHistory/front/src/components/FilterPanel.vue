<script setup>
import cfg from '@/data/cfg.json'
import { PROVINCE_CITY_MAP } from '@/data/regions'
import { QUICK_YEARS, GRADES, SUBJECTS } from '@/data/exams'

const unlimitedVal = cfg.app.unlimitedValue
const labels = cfg.filters.labels

defineProps({
  year: { type: [Number, String], default: () => cfg.app.unlimitedValue },
  province: { type: String, default: () => cfg.app.unlimitedValue },
  grade: { type: String, default: () => cfg.app.unlimitedValue },
  subject: { type: String, default: () => cfg.app.unlimitedValue }
})

const emit = defineEmits([
  'update:year',
  'update:province',
  'update:grade',
  'update:subject'
])

function selectYear(val) {
  emit('update:year', val)
}

function selectProvince(provName) {
  emit('update:province', provName)
}
</script>

<template>
  <section class="filter-panel card-surface">
    <!-- 年份行 -->
    <div class="filter-row">
      <div class="filter-label">{{ labels.year }}</div>
      <div class="filter-options">
        <button
          type="button"
          class="filter-chip"
          :class="{ active: year === unlimitedVal }"
          @click="selectYear(unlimitedVal)"
        >
          {{ unlimitedVal }}
        </button>

        <button
          v-for="y in QUICK_YEARS"
          :key="y"
          type="button"
          class="filter-chip"
          :class="{ active: year === y }"
          @click="selectYear(y)"
        >
          {{ y }}
        </button>
      </div>
    </div>

    <!-- 省份行 -->
    <div class="filter-row">
      <div class="filter-label">{{ labels.province }}</div>
      <div class="filter-options province-options">
        <button
          type="button"
          class="filter-chip"
          :class="{ active: province === unlimitedVal }"
          @click="selectProvince(unlimitedVal)"
        >
          {{ unlimitedVal }}
        </button>

        <button
          v-for="prov in PROVINCE_CITY_MAP"
          :key="prov.name"
          type="button"
          class="filter-chip"
          :class="{ active: province === prov.name }"
          @click="selectProvince(prov.name)"
        >
          {{ prov.name }}
        </button>
      </div>
    </div>

    <div class="filter-divider" />

    <!-- 类型行 -->
    <div class="filter-row">
      <div class="filter-label">{{ labels.grade }}</div>
      <div class="filter-options">
        <button
          v-for="t in GRADES"
          :key="t"
          type="button"
          class="filter-chip"
          :class="{ active: grade === t }"
          @click="emit('update:grade', t)"
        >
          {{ t }}
        </button>
      </div>
    </div>

    <!-- 学科行 -->
    <div class="filter-row last-row">
      <div class="filter-label">{{ labels.subject }}</div>
      <div class="filter-options">
        <button
          v-for="s in SUBJECTS"
          :key="s"
          type="button"
          class="filter-chip"
          :class="{ active: subject === s }"
          @click="emit('update:subject', s)"
        >
          {{ s }}
        </button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.filter-panel {
  padding: 20px 26px;
}

.filter-row {
  display: flex;
  align-items: flex-start;
  margin-bottom: 12px;
}

.filter-row.last-row {
  margin-bottom: 0;
}

.filter-label {
  flex: 0 0 56px;
  font-size: 14px;
  color: #606266;
  line-height: 30px;
  text-align: left;
  user-select: none;
}

.filter-options {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 12px;
}

.filter-chip {
  appearance: none;
  border: none;
  background: transparent;
  color: #1f2329;
  font-size: 14px;
  line-height: 22px;
  padding: 4px 10px;
  border-radius: 4px;
  cursor: pointer;
  transition: all 0.16s ease;
  font-family: inherit;
  white-space: nowrap;
}

.filter-chip:hover {
  color: var(--brand-primary);
  background-color: var(--brand-hover);
}

.filter-chip.active {
  color: #2b73f7;
  background-color: #e8f2ff;
  font-weight: 500;
}

.filter-divider {
  height: 1px;
  background-color: #f0f2f5;
  margin: 14px 0;
}

@media (max-width: 768px) {
  .filter-panel {
    padding: 14px 14px;
  }

  .filter-row {
    margin-bottom: 10px;
  }

  .filter-label {
    flex: 0 0 46px;
    font-size: 13px;
    line-height: 28px;
  }

  .filter-options {
    gap: 6px 6px;
  }

  .filter-chip {
    font-size: 13px;
    padding: 4px 9px;
    min-height: 30px;
  }

  .filter-divider {
    margin: 10px 0;
  }
}

@media (max-width: 480px) {
  .filter-row {
    flex-direction: column;
    gap: 4px;
  }

  .filter-label {
    flex: none;
    line-height: 22px;
    font-weight: 600;
    color: #4e5969;
  }
}
</style>
