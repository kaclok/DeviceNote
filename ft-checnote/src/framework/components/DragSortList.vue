<script setup>
// nextTick 不在 auto-import 清单里，漏了的话 mounted 钩子静默报错、列宽量不出来
import {nextTick} from "vue"

/**
 * 拖拽排序列表（原生 HTML5 拖拽，零依赖，与 cghtz「模板表头预览」同一套交互）
 *
 * 只负责「行怎么拖、往哪落」：不持有数据、也不改传进来的数组 —— drop 后把重排好的新数组
 * emit 出去，落不落库、失败怎么回滚由调用方决定（通常失败就重拉，比手拼回滚可靠）。
 *
 * 用法：
 *   <DragSortList :rows="rows" row-key="orgCode" :cols="COLS" :disabled="saving" @reorder="onReorder">
 *       <template #head><span/><span>名称</span><span>编码</span></template>
 *       <template #row="{row, index}">
 *           <span class="dsl-grip">⠿</span><span>{{ row.name }}</span><span>{{ index + 1 }}</span>
 *       </template>
 *       <template #empty>暂无数据</template>
 *   </DragSortList>
 *
 * 约定：表头与数据行必须用同一份 cols（CSS grid-template-columns），组件把它套到每一行上；
 * 列宽/对齐写在调用方的 scoped 样式里（slot 内容归调用方作用域），
 * 手柄直接用 `class="dsl-grip"`，样式由本组件统一给。
 *
 * 列宽拖拽（el-table 同款交互，内置在本组件里，调用方零成本获得）：
 * 表头每条列边界有一个拖拽手柄；首帧按 cols 流式量出每列实际宽度，之后整份模板转成 px，
 * 拖动时宽度只在被拖边界的左右两列之间转移（总宽不变，列表不会横向撑破面板），
 * 两列各有最小宽兜底。fr / minmax 流式布局只在首帧有效，量完即定 —— 与 el-table 定宽后的行为一致。
 */
const props = defineProps({
    rows: {type: Array, default: () => []},
    // 行 key：属性名，或 (row, index) => string|number
    rowKey: {type: [String, Function], default: 'id'},
    // 列定义：CSS grid-template-columns，表头与数据行共用
    cols: {type: String, default: '1fr'},
    // 保存中等场景整表禁拖（仍可滚动、可选中）
    disabled: {type: Boolean, default: false},
    // 表头吸顶：长列表在滚动容器里滚时保持列名可见（要求外层是滚动容器，本组件不设 overflow）
    stickyHead: {type: Boolean, default: true},
})

const emit = defineEmits(['reorder'])

const dragFrom = ref(-1)
const dragOver = ref(-1)

/* ---------------- 列宽（量一次转 px，之后拖拽只改这份） ---------------- */

// 与下方样式里的 .dsl-row 保持一致：行内边距 12px、列间距 10px（handleLeft 按它们算边界位置）
const ROW_PAD_X = 12
const COL_GAP = 10
const MIN_COL = 48

const headRef = ref()
// 实测列宽（px）；空数组 = 还没量过，仍用 props.cols 的流式模板
const colWidths = ref([])
const resizing = ref(-1)

const gridCols = computed(() =>
    colWidths.value.length
        ? colWidths.value.map(w => `${w}px`).join(' ')
        : props.cols)

/** 量表头每个格子：grid 单元格默认拉伸，offsetWidth 就是轨道宽 */
function measureCols() {
    const head = headRef.value
    if (!head) return
    const cells = [...head.children].filter(el => !el.classList.contains('dsl-resizer'))
    const ws = cells.map(el => el.offsetWidth)
    if (ws.length && ws.every(w => w > 0)) colWidths.value = ws
}

onMounted(() => nextTick(measureCols))
// 调用方改列结构（增删列 / 改模板）后重新量
watch(() => props.cols, () => {
    colWidths.value = []
    nextTick(measureCols)
})

/** 第 i 条边界（第 i 列与 i+1 列之间）的 x 坐标：行首内边距 + 前面各列宽与列间距 + 半个列间距 */
function handleLeft(i) {
    let sum = ROW_PAD_X
    for (let k = 0; k <= i; k++) sum += colWidths.value[k] ?? 0
    return sum + i * COL_GAP + COL_GAP / 2
}

/**
 * 拖边界：宽度只在左右两列之间转移（总宽不变）。
 * 量过之前（colWidths 为空）手柄本来就不该出现，所以这里不做兜底量宽。
 */
function startResize(i, e) {
    const ws = colWidths.value
    if (!ws.length || i >= ws.length - 1) return
    resizing.value = i
    const startX = e.clientX
    const wL = ws[i]
    const wR = ws[i + 1]
    const move = ev => {
        const dx = ev.clientX - startX
        // 两列各留最小宽：左列加多少，右列就减多少
        const nl = Math.max(MIN_COL, Math.min(wL + dx, wL + wR - MIN_COL))
        colWidths.value[i] = nl
        colWidths.value[i + 1] = wL + wR - nl
    }
    const up = () => {
        window.removeEventListener('mousemove', move)
        window.removeEventListener('mouseup', up)
        document.body.style.cursor = ''
        document.body.style.userSelect = ''
        resizing.value = -1
    }
    document.body.style.cursor = 'col-resize'
    document.body.style.userSelect = 'none'
    window.addEventListener('mousemove', move)
    window.addEventListener('mouseup', up)
}

/* ---------------- 行拖拽 ---------------- */

function keyOf(row, i) {
    if (typeof props.rowKey === 'function') return props.rowKey(row, i)
    return row?.[props.rowKey] ?? i
}

function onDragStart(i, e) {
    if (props.disabled) return
    dragFrom.value = i
    // 必须 setData：Firefox 下不设置数据就不会真正进入拖拽
    if (e?.dataTransfer) {
        e.dataTransfer.effectAllowed = 'move'
        e.dataTransfer.setData('text/plain', String(i))
    }
}

function onDragOver(i) {
    if (props.disabled || dragFrom.value < 0) return
    dragOver.value = i
}

function endDrag() {
    dragFrom.value = -1
    dragOver.value = -1
}

/** 把第 from 行挪到第 to 行（其余顺移），只改顺序，不动数据本身 */
function onDrop(i) {
    const from = dragFrom.value
    endDrag()
    if (props.disabled || from < 0 || from === i) return
    const next = [...props.rows]
    next.splice(i, 0, next.splice(from, 1)[0])
    emit('reorder', {from, to: i, rows: next})
}
</script>

<template>
    <div class="dsl" :class="{disabled, resizing: resizing >= 0}">
        <!-- 拖动列宽时的贯穿线：从表头一直划到列表底部，边界落在哪一眼可见（el-table 同款） -->
        <div v-if="resizing >= 0" class="dsl-resize-line" :style="{left: handleLeft(resizing) + 'px'}"/>
        <div v-if="$slots.head" ref="headRef" class="dsl-row dsl-head" :class="{sticky: stickyHead}"
             :style="{gridTemplateColumns: gridCols}">
            <slot name="head"/>
            <!-- 列边界拖拽手柄：absolute 定位不占 grid 轨道，位置由列宽算出 -->
            <span v-for="i in Math.max(colWidths.length - 1, 0)" :key="i"
                  class="dsl-resizer" :class="{active: resizing === i - 1}"
                  :style="{left: handleLeft(i - 1) + 'px'}"
                  title="拖动调整列宽"
                  @mousedown.stop.prevent="startResize(i - 1, $event)"/>
        </div>
        <div class="dsl-body">
            <div v-for="(row, i) in rows" :key="keyOf(row, i)"
                 class="dsl-row"
                 :class="{dragging: dragFrom === i, over: dragOver === i && dragFrom !== i}"
                 :style="{gridTemplateColumns: gridCols}"
                 :draggable="!disabled"
                 @dragstart="onDragStart(i, $event)"
                 @dragover.prevent="onDragOver(i)"
                 @drop.prevent="onDrop(i)"
                 @dragend="endDrag">
                <slot name="row" :row="row" :index="i"/>
            </div>
            <div v-if="!rows.length" class="dsl-empty">
                <slot name="empty">暂无数据</slot>
            </div>
        </div>
    </div>
</template>

<style lang="scss" scoped>
.dsl {
    position: relative;
    border: 1px solid #e2e8f0;
    border-radius: 8px;

    .dsl-row {
        display: grid;
        align-items: center;
        gap: 0 10px;
        padding: 8px 12px;
        font-size: 13px;
        line-height: 1.5;
        background: #fff;
        border-bottom: 1px solid #f1f5f9;
        cursor: grab;
        // 拖拽行里不要选中文本，否则一拖就变成选词
        user-select: none;

        &:hover {
            background: #fafcff;
        }

        &.dsl-head {
            position: relative;
            background: #f8fafc;
            color: #475569;
            font-size: 12px;
            font-weight: 600;
            cursor: default;

            &:hover {
                background: #f8fafc;
            }

            &.sticky {
                position: sticky;
                top: 0;
                z-index: 1;
                // 吸顶时和下面滚过去的行只差 1px 浅边，压一层细阴影把表头和数据分开
                box-shadow: 0 1px 0 #e2e8f0;
            }
        }

        /* 被拖起的那一行淡出、落点行整行高亮 —— 不用猜"会插到哪一行" */
        &.dragging {
            opacity: .4;
        }

        &.over {
            background: #eff6ff;
            box-shadow: inset 0 0 0 1px #bfdbfe;
        }
    }

    // 列边界手柄：平时表头上就露一条浅灰竖线（边界在哪不用猜），悬停变蓝，拖动时另有贯穿线
    .dsl-resizer {
        position: absolute;
        top: 0;
        bottom: 0;
        width: 9px;
        transform: translateX(-50%);
        cursor: col-resize;
        z-index: 2;

        &::after {
            content: '';
            position: absolute;
            top: 6px;
            bottom: 6px;
            left: 4px;
            width: 1px;
            background: #dbe3ee;
        }

        &:hover::after,
        &.active::after {
            background: #7ea3ee;
        }
    }

    // 拖动中的贯穿线：2px 蓝线从表头划到列表底部，跟着手柄实时走
    .dsl-resize-line {
        position: absolute;
        top: 0;
        bottom: 0;
        width: 2px;
        transform: translateX(-50%);
        background: #93b4f0;
        pointer-events: none;
        z-index: 3;
    }

    .dsl-empty {
        padding: 28px 0;
        text-align: center;
        font-size: 12px;
        color: #94a3b8;
    }

    &.disabled .dsl-row {
        cursor: default;
    }
}

/* 调用方在 slot 里写 <span class="dsl-grip">⠿</span> 就够，手柄观感由这里统一 */
:slotted(.dsl-grip) {
    color: #cbd5e1;
    text-align: center;
    letter-spacing: -2px;
    cursor: grab;
}
</style>
