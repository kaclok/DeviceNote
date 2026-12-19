<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { GridComponent, MarkLineComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { GROUPS, MIN_STAFF } from '../data/team'
import { WEEKDAY_CN, md } from '../utils/date'

echarts.use([LineChart, GridComponent, TooltipComponent, MarkLineComponent, CanvasRenderer])

const props = defineProps({
  daily: { type: Array, required: true },
  monthDate: { type: Date, required: true },
  headcount: { type: Number, default: 15 }
})

const chartEl = ref(null)
let chart = null
let observer = null

const minStaff = MIN_STAFF.total
const monthNumber = computed(() => props.monthDate.getMonth() + 1)

const lowest = computed(() => {
  if (!props.daily.length) return 0
  return Math.min(...props.daily.map((day) => day.onDuty))
})

const lowestDays = computed(() => props.daily.filter((day) => day.onDuty === lowest.value))

const lowestDates = computed(() => {
  const list = lowestDays.value
  if (!list.length) return ''
  const shown = list.slice(0, 4).map((day) => md(day.date)).join('、')
  return list.length > 4 ? `${shown} 等 ${list.length} 天` : shown
})

const lowestTone = computed(() => {
  if (lowest.value < minStaff) return 'danger'
  if (lowest.value === minStaff) return 'warn'
  return 'ok'
})

const lowestText = computed(() => {
  if (lowest.value < minStaff) return `低于底线 ${minStaff - lowest.value} 人`
  if (lowest.value === minStaff) return '正好触及底线'
  return `高于底线 ${lowest.value - minStaff} 人`
})

function issuesOf(day) {
  const issues = []
  if (day.totalDeficit > 0) issues.push(`团队缺口 ${day.totalDeficit} 人（底线 ${MIN_STAFF.total} 人）`)
  for (const key of GROUPS.map((group) => group.key)) {
    const deficit = day.groupDeficit?.[key]
    if (deficit > 0) issues.push(`${GROUPS.find((g) => g.key === key).short}缺口 ${deficit} 人`)
  }
  return issues
}

function tooltipHtml(day) {
  if (!day) return ''
  const issues = issuesOf(day)
  const pointColor = day.hasDeficit ? '#ff9d93' : day.onDuty <= minStaff ? '#ffd188' : '#d8f26c'
  const names = day.offNames || []
  const namesHtml = names.length
    ? `<div style="margin-top:6px;color:#a9b9b4;font-size:11px;line-height:1.5">休假：${names.slice(0, 5).join('、')}${names.length > 5 ? ` 等 ${names.length} 人` : ''}</div>`
    : '<div style="margin-top:6px;color:#a9b9b4;font-size:11px">全员在岗</div>'
  const issueHtml = issues.length
    ? `<div style="margin-top:7px;padding:5px 7px;border-radius:6px;background:rgba(214,69,61,.24);color:#ffb7b0;font-size:11px;font-weight:650;line-height:1.45">${issues.join('；')}</div>`
    : `<div style="margin-top:7px;font-size:11px;font-weight:650;color:${day.onDuty <= minStaff ? '#ffd188' : '#9fe0c0'}">${day.onDuty <= minStaff ? '正好达到最低在岗底线' : '满足最低在岗要求'}</div>`

  return `
    <div style="min-width:178px;font-family:inherit">
      <div style="margin-bottom:4px;color:#9fb0ab;font-size:11px">${monthNumber.value}月${day.day}日 周${WEEKDAY_CN[day.weekday]}</div>
      <div style="display:flex;align-items:baseline;gap:4px">
        <b style="font-size:21px;line-height:1.1;color:${pointColor}">${day.onDuty}</b>
        <span style="color:#dbe5e1;font-size:11.5px">人在岗</span>
        <span style="margin-left:auto;color:#a9b9b4;font-size:11px">${day.onLeave} 人休假</span>
      </div>
      ${issueHtml}
      ${namesHtml}
    </div>`
}

function buildOption() {
  const data = props.daily
  const values = data.map((day) => day.onDuty)
  const yMin = Math.max(0, Math.min(minStaff, ...values) - 3)
  const yMax = props.headcount + 1
  const month = monthNumber.value

  const seriesData = data.map((day) => {
    const color = day.hasDeficit ? '#d6453d' : day.onDuty <= minStaff ? '#e9981a' : '#146854'
    return {
      value: day.onDuty,
      itemStyle: { color, borderColor: '#fff', borderWidth: 2 },
      symbolSize: day.hasDeficit ? 9 : 6
    }
  })

  return {
    animationDuration: 520,
    animationEasing: 'cubicOut',
    grid: { left: 42, right: 16, top: 30, bottom: 26 },
    tooltip: {
      trigger: 'axis',
      confine: true,
      backgroundColor: '#11231e',
      borderWidth: 0,
      padding: [11, 13],
      textStyle: { color: '#fff', fontSize: 12 },
      extraCssText: 'border-radius:12px;box-shadow:0 18px 40px -16px rgba(8,20,17,.55);',
      axisPointer: {
        type: 'line',
        lineStyle: { color: '#b9c6c1', width: 1, type: 'dashed' }
      },
      formatter(params) {
        const item = Array.isArray(params) ? params[0] : params
        return tooltipHtml(data[item?.dataIndex])
      }
    },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: data.map((day) => String(day.day)),
      axisLine: { lineStyle: { color: '#e1e6de' } },
      axisTick: { show: false },
      axisLabel: {
        color: '#8a9792',
        fontSize: 10.5,
        fontWeight: 600,
        margin: 12,
        interval: (index) => index === 0 || index === data.length - 1 || index % 3 === 0,
        formatter: (value) => `${month}/${value}`
      }
    },
    yAxis: {
      type: 'value',
      min: yMin,
      max: yMax,
      interval: 2,
      axisLine: { show: false },
      axisTick: { show: false },
      splitLine: { lineStyle: { color: '#edf0ea', type: 'dashed' } },
      axisLabel: {
        color: '#8a9792',
        fontSize: 10.5,
        fontWeight: 600,
        formatter: '{value} 人'
      }
    },
    series: [
      {
        name: '在岗人数',
        type: 'line',
        data: seriesData,
        smooth: 0.2,
        symbol: 'circle',
        showSymbol: true,
        lineStyle: { width: 2.4, color: '#146854' },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: 'rgba(20, 104, 84, 0.24)' },
              { offset: 1, color: 'rgba(20, 104, 84, 0.015)' }
            ]
          }
        },
        emphasis: {
          scale: 1.35,
          itemStyle: { borderWidth: 2, borderColor: '#fff', shadowBlur: 8, shadowColor: 'rgba(14,36,31,.35)' }
        },
        markLine: {
          silent: true,
          symbol: 'none',
          animation: false,
          lineStyle: { color: '#e9981a', type: 'dashed', width: 1.3 },
          label: {
            formatter: `最低在岗 ${minStaff} 人`,
            position: 'insideEndTop',
            distance: 4,
            color: '#8a5200',
            fontSize: 10.5,
            fontWeight: 700,
            backgroundColor: 'rgba(255, 242, 216, 0.94)',
            padding: [3, 6],
            borderRadius: 5
          },
          data: [{ yAxis: minStaff }]
        }
      }
    ]
  }
}

function renderChart() {
  if (!chart) return
  chart.setOption(buildOption(), true)
}

onMounted(() => {
  if (!chartEl.value) return
  chart = echarts.init(chartEl.value)
  renderChart()
  observer = new ResizeObserver(() => {
    if (chart) chart.resize()
  })
  observer.observe(chartEl.value)
})

watch(() => [props.daily, props.monthDate], renderChart)

onBeforeUnmount(() => {
  if (observer) observer.disconnect()
  observer = null
  if (chart) chart.dispose()
  chart = null
})
</script>

<template>
  <section class="panel water-card" aria-label="人力水位趋势">
    <header class="water-head">
      <div>
        <p class="eyebrow">CAPACITY CURVE</p>
        <h3>人力水位 · 每日在岗人数</h3>
        <p class="panel-sub">仅统计已批准与已休完休假，待审批申请尚未计入曲线</p>
      </div>
      <div class="chart-legend" aria-label="图表图例">
        <span><i class="cl-dot ok"></i>在岗人数</span>
        <span><i class="cl-dot warn"></i>正好触底</span>
        <span><i class="cl-dot danger"></i>低于底线</span>
      </div>
    </header>

    <div class="chart-wrap">
      <div
        ref="chartEl"
        class="chart-canvas"
        role="img"
        aria-label="当月每日在岗人数折线图，包含最低在岗人数底线"
      ></div>
    </div>

    <footer class="water-foot">
      <span class="wf-label">本月最低水位</span>
      <strong class="num">{{ lowest }} 人</strong>
      <span class="wf-date">{{ lowestDates }}</span>
      <em :class="lowestTone">{{ lowestText }}</em>
    </footer>
  </section>
</template>

<style scoped>
.water-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: 18px 20px 14px;
}

.water-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px 18px;
  flex-wrap: wrap;
}

.water-head h3 {
  margin-top: 3px;
  font-size: 17px;
  font-weight: 750;
  letter-spacing: -0.01em;
}

.chart-legend {
  display: flex;
  align-items: center;
  gap: 6px 13px;
  flex-wrap: wrap;
  padding-top: 3px;
  color: var(--ink-2);
  font-size: 11px;
  font-weight: 600;
}

.chart-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  white-space: nowrap;
}

.cl-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  display: inline-block;
}

.cl-dot.ok {
  background: #146854;
}

.cl-dot.warn {
  background: #e9981a;
}

.cl-dot.danger {
  background: #d6453d;
}

.chart-wrap {
  margin-top: 8px;
}

.chart-canvas {
  width: 100%;
  height: 252px;
}

.water-foot {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px 9px;
  margin-top: 2px;
  padding-top: 11px;
  border-top: 1px dashed var(--line);
  font-size: 11.5px;
  line-height: 1.5;
}

.wf-label {
  color: var(--muted);
  font-weight: 550;
}

.water-foot strong {
  color: var(--ink);
  font-size: 14px;
  font-weight: 780;
}

.wf-date {
  color: var(--muted);
  font-weight: 550;
  font-variant-numeric: tabular-nums;
}

.water-foot em {
  margin-left: auto;
  padding: 3px 8px;
  border-radius: 7px;
  font-style: normal;
  font-size: 11px;
  font-weight: 750;
  white-space: nowrap;
}

.water-foot em.ok {
  background: var(--green-soft);
  color: #136b4c;
}

.water-foot em.warn {
  background: var(--amber-soft);
  color: var(--amber-deep);
}

.water-foot em.danger {
  background: var(--red-soft);
  color: var(--red-deep);
}

@media (max-width: 720px) {
  .water-card {
    padding: 16px 14px 12px;
  }

  .chart-canvas {
    height: 220px;
  }
}
</style>
