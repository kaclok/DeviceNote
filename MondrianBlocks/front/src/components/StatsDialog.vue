<template>
  <el-dialog
    :model-value="visible"
    :title="lang === 'CN' ? '棋盘填充与通关统计' : 'Board & Progress Stats'"
    width="420px"
    @update:model-value="$emit('update:visible', $event)"
    @opened="renderChart"
  >
    <div ref="chartRef" style="width: 100%; height: 260px"></div>
    <div class="stats-summary">
      <el-tag type="info" effect="plain">
        {{ lang === 'CN' ? `已通关数：${clearedCount}` : `Cleared Levels: ${clearedCount}` }}
      </el-tag>
      <el-tag type="success" effect="plain">
        {{ lang === 'CN' ? `当前已填格数：${placedCells} / 58` : `Filled Cells: ${placedCells} / 58` }}
      </el-tag>
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, watch, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'

const props = defineProps({
  visible: Boolean,
  lang: String,
  pieces: Array,
  clearedCount: Number,
  placedCells: Number,
  darkTheme: Boolean
})

defineEmits(['update:visible'])

const chartRef = ref(null)
let chartInstance = null

function renderChart() {
  if (!chartRef.value) return
  if (!chartInstance) {
    chartInstance = echarts.init(chartRef.value)
  }
  const labels = props.pieces.map((p) => p.baseLabel)
  const values = props.pieces.map((p) => ({
    value: p.solW * p.solH,
    itemStyle: {
      color: p.placed ? p.color.fill : '#cbd5e1'
    }
  }))

  chartInstance.setOption({
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'axis'
    },
    grid: { left: 36, right: 16, top: 24, bottom: 28 },
    xAxis: {
      type: 'category',
      data: labels,
      axisLabel: { color: props.darkTheme ? '#cbd5e1' : '#334155', fontSize: 11 }
    },
    yAxis: {
      type: 'value',
      name: props.lang === 'CN' ? '格数' : 'Cells',
      axisLabel: { color: props.darkTheme ? '#cbd5e1' : '#334155' }
    },
    series: [
      {
        name: props.lang === 'CN' ? '方块面积' : 'Area',
        type: 'bar',
        data: values,
        barWidth: '55%',
        borderRadius: [4, 4, 0, 0]
      }
    ]
  })
}

watch(
  () => [props.pieces, props.lang, props.darkTheme],
  () => {
    if (props.visible) renderChart()
  },
  { deep: true }
)

onBeforeUnmount(() => {
  if (chartInstance) {
    chartInstance.dispose()
    chartInstance = null
  }
})
</script>

<style scoped>
.stats-summary {
  display: flex;
  justify-content: space-between;
  margin-top: 12px;
}
</style>
