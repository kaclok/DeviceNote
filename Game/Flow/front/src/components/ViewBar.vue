<script setup>
import { computed, unref } from 'vue'
import { useVueFlow } from '@vue-flow/core'
import AppIcon from './AppIcon.vue'
import { state, toggleSetting } from '@/store/designer'
import { FLOW_ID } from '@/utils/flow'

const flow = useVueFlow(FLOW_ID)

const vp = computed(() => unref(flow.viewport) || { x: 0, y: 0, zoom: 1 })
const zoomPct = computed(() => Math.round((vp.value.zoom || 1) * 100))

function onSlider(val) {
  flow.zoomTo((Number(val) || 100) / 100, { duration: 0 })
}

function zoomIn() {
  flow.zoomIn({ duration: 150 })
}

function zoomOut() {
  flow.zoomOut({ duration: 150 })
}

function resetZoom() {
  flow.zoomTo(1, { duration: 180 })
}

function fit() {
  flow.fitView({ padding: 0.14, maxZoom: 1.1, duration: 220 })
}
</script>

<template>
  <div class="view-bar">
    <el-tooltip content="显示 / 隐藏网格" placement="bottom" :show-after="320">
      <button
        class="vb-btn"
        :class="{ active: state.settings.grid }"
        type="button"
        @click="toggleSetting('grid')"
      >
        <AppIcon name="grid" :size="17" />
      </button>
    </el-tooltip>
    <el-tooltip
      :content="state.settings.snap ? '网格吸附：已开启（拖动吸附 10px 网格）' : '网格吸附：已关闭（自由拖动）'"
      placement="bottom"
      :show-after="320"
    >
      <button
        class="vb-btn"
        :class="{ active: state.settings.snap }"
        type="button"
        @click="toggleSetting('snap')"
      >
        <AppIcon name="magnet" :size="17" />
      </button>
    </el-tooltip>
    <el-tooltip content="显示 / 隐藏缩略图" placement="bottom" :show-after="320">
      <button
        class="vb-btn"
        :class="{ active: state.settings.minimap }"
        type="button"
        @click="toggleSetting('minimap')"
      >
        <AppIcon name="map" :size="17" />
      </button>
    </el-tooltip>

    <span class="vb-divider"></span>

    <el-tooltip content="缩小" placement="bottom" :show-after="320">
      <button class="vb-btn" type="button" @click="zoomOut">
        <AppIcon name="zoom-out" :size="17" />
      </button>
    </el-tooltip>
    <el-slider
      class="vb-zoom-slider"
      :model-value="zoomPct"
      :min="30"
      :max="250"
      :step="1"
      :show-tooltip="false"
      @update:model-value="onSlider"
    />
    <el-tooltip content="放大" placement="bottom" :show-after="320">
      <button class="vb-btn" type="button" @click="zoomIn">
        <AppIcon name="zoom-in" :size="17" />
      </button>
    </el-tooltip>
    <button class="vb-zoom-text" type="button" title="点击恢复 100%" @click="resetZoom">
      {{ zoomPct }}%
    </button>
    <el-tooltip content="适应画布" placement="bottom" :show-after="320">
      <button class="vb-btn" type="button" @click="fit">
        <AppIcon name="fit" :size="17" />
      </button>
    </el-tooltip>
  </div>
</template>
