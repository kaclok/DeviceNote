<script setup lang="js">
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
    <div class="dsl" :class="{disabled}">
        <div v-if="$slots.head" class="dsl-row dsl-head" :class="{sticky: stickyHead}"
             :style="{gridTemplateColumns: cols}">
            <slot name="head"/>
        </div>
        <div class="dsl-body">
            <div v-for="(row, i) in rows" :key="keyOf(row, i)"
                 class="dsl-row"
                 :class="{dragging: dragFrom === i, over: dragOver === i && dragFrom !== i}"
                 :style="{gridTemplateColumns: cols}"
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
