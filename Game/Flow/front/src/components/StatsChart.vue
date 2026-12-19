<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use } from 'echarts/core'
import { PieChart } from 'echarts/charts'
import { LegendComponent, TitleComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { state } from '@/store/designer'
import { KIND_COLORS, KIND_META, KINDS } from '@/utils/flow'

use([PieChart, TitleComponent, TooltipComponent, LegendComponent, CanvasRenderer])

const elRef = ref(null)
let chart = null
let ro = null

const chartData = computed(() => {
  const counts = Object.fromEntries(KINDS.map((k) => [k, 0]))
  state.nodes.forEach((n) => {
    const k = n.data?.kind
    if (k in counts) counts[k] += 1
  })
  return KINDS.filter((k) => counts[k] > 0).map((k) => ({
    name: KIND_META[k].label,
    value: counts[k],
    itemStyle: { color: KIND_COLORS[k] },
  }))
})

const total = computed(() => state.nodes.length)

function buildOption() {
  return {
    title: {
      text: String(total.value),
      subtext: '节点',
      left: '49%',
      top: '22%',
      textAlign: 'center',
      itemGap: 2,
      textStyle: { fontSize: 20, fontWeight: 700, color: '#1f2937' },
      subtextStyle: { fontSize: 11, color: '#8b95a5' },
    },
    tooltip: {
      trigger: 'item',
      confine: true,
      formatter: '{b}：{c} 个（{d}%）',
      textStyle: { fontSize: 12 },
    },
    legend: {
      bottom: 0,
      left: 'center',
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      itemGap: 10,
      textStyle: { color: '#64748b', fontSize: 11 },
      data: chartData.value.map((d) => d.name),
    },
    series: [
      {
        name: '节点类型',
        type: 'pie',
        radius: ['46%', '68%'],
        center: ['50%', '40%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: '#ffffff', borderWidth: 2, borderRadius: 4 },
        label: { show: false },
        labelLine: { show: false },
        emphasis: { scale: true, scaleSize: 4 },
        data: chartData.value,
      },
    ],
  }
}

function render() {
  if (!chart) return
  chart.setOption(buildOption(), { notMerge: true })
}

onMounted(() => {
  if (!elRef.value) return
  chart = init(elRef.value)
  render()
  ro = new ResizeObserver(() => {
    chart?.resize()
  })
  ro.observe(elRef.value)
})

watch([chartData, total], render, { deep: true })

onBeforeUnmount(() => {
  ro?.disconnect()
  ro = null
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div class="stats-chart">
    <div ref="elRef" class="stats-chart-canvas"></div>
    <div v-if="!total" class="stats-chart-empty">暂无节点数据</div>
  </div>
</template>
