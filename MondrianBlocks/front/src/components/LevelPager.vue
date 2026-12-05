<template>
  <nav class="pager" aria-label="pagination">
    <button
      type="button"
      class="pg-btn pg-arrow"
      :disabled="modelValue <= 1"
      @click="go(modelValue - 1)"
    >
      <span class="tri tri-left" />
    </button>

    <template v-for="(item, idx) in items" :key="`${item}-${idx}`">
      <span v-if="item === '...'" class="pg-gap">•••</span>
      <button
        v-else
        type="button"
        class="pg-btn pg-num"
        :class="{ 'is-active': item === modelValue }"
        :aria-current="item === modelValue ? 'page' : undefined"
        @click="go(item)"
      >
        {{ item }}
      </button>
    </template>

    <button
      type="button"
      class="pg-btn pg-arrow"
      :disabled="modelValue >= total"
      @click="go(modelValue + 1)"
    >
      <span class="tri tri-right" />
    </button>
  </nav>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  total: { type: Number, required: true },
  modelValue: { type: Number, default: 1 }
})

const emit = defineEmits(['update:modelValue'])

// 当前页附近固定展示 5 个数字，其余首尾 + 省略号
const WINDOW = 5

const items = computed(() => {
  const total = Math.max(1, props.total)
  const cur = Math.min(Math.max(1, props.modelValue), total)
  if (total <= WINDOW + 2) {
    return Array.from({ length: total }, (_, i) => i + 1)
  }

  let start = Math.max(1, cur - Math.floor((WINDOW - 1) / 2))
  let end = start + WINDOW - 1
  if (end > total) {
    end = total
    start = end - WINDOW + 1
  }

  const out = []
  if (start > 1) {
    out.push(1)
    if (start > 2) out.push('...')
  }
  for (let i = start; i <= end; i += 1) out.push(i)
  if (end < total) {
    if (end < total - 1) out.push('...')
    out.push(total)
  }
  return out
})

function go(page) {
  const next = Math.min(Math.max(1, page), Math.max(1, props.total))
  if (next === props.modelValue) return
  emit('update:modelValue', next)
}
</script>

<style scoped>
.pager {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: center;
  gap: 6px;
  width: 100%;
  max-width: 100%;
  box-sizing: border-box;
  overflow-x: auto;
  overflow-y: hidden;
  padding: 2px 0 4px;
  scrollbar-width: none;
  -ms-overflow-style: none;
}

.pager::-webkit-scrollbar {
  display: none;
}

.pg-btn {
  flex: 0 0 auto;
  width: 30px;
  height: 30px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 9px;
  background: rgba(130, 140, 160, 0.16);
  color: inherit;
  font-family: inherit;
  font-size: 12px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  line-height: 1;
  cursor: pointer;
  padding: 0;
  transition: background-color 0.14s ease, color 0.14s ease, transform 0.14s ease;
}

.pg-btn:hover:not(:disabled):not(.is-active) {
  background: rgba(130, 140, 160, 0.3);
}

.pg-btn:active:not(:disabled) {
  transform: scale(0.94);
}

.pg-btn.is-active {
  background: #ffd233;
  color: #1a1a1a;
  cursor: default;
}

.pg-btn:disabled {
  opacity: 0.32;
  cursor: not-allowed;
}

.pg-arrow {
  border-radius: 9px;
}

.tri {
  width: 0;
  height: 0;
  display: block;
}

.tri-left {
  border-top: 5px solid transparent;
  border-bottom: 5px solid transparent;
  border-right: 7px solid currentColor;
  margin-left: -1px;
}

.tri-right {
  border-top: 5px solid transparent;
  border-bottom: 5px solid transparent;
  border-left: 7px solid currentColor;
  margin-right: -1px;
}

.pg-gap {
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  font-size: 10px;
  letter-spacing: 1px;
  opacity: 0.55;
  user-select: none;
}
</style>
