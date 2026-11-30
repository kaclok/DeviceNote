<script setup lang="js">
/**
 * 字母索引栏（纯展示 + 选择，不发请求、不认识业务）
 *
 * 通讯录式竖向字母条：第一格是「全部」，后面按传入的字母清单逐个排。
 * 组件只管「现在选中哪个、点了哪个」，筛选口径、分页、取数全由父级决定 ——
 * 父级把选中的值 v-model 进来，组件在改变时 emit 出去，和拖拽排序组件一样是受控组件。
 *
 * 交互约定（点当前项 = 取消这一项）：
 * - 点未选中的字母 → 选中它，emit('change', 'A')
 * - 再点已选中的字母 → 回到「全部」，emit('change', '')，父级按「全部」的逻辑取数
 * - 点「全部」且已经在「全部」→ 不发事件（避免白跑一次请求）
 *
 * 字母清单是**固定**的：不随数据增减、不随筛选结果变化 ——
 * 栏位长度永远一致，点哪个都不会跳一下；某个字母下没人由父级给空态文案。
 */
defineOptions({name: 'LetterRail'})

const props = defineProps({
    // 当前选中的字母，'' = 全部（受控值）
    modelValue: {type: String, default: ''},
    // 可选字母清单：默认就是拼音首字母全集（没有 I / U / V 开头的音节）
    letters: {type: Array, default: () => 'ABCDEFGHJKLMNOPQRSTWXYZ'.split('')},
    // 第一格的文案：别的场景可能叫「所有」「不限」
    allText: {type: String, default: '全部'},
    ariaLabel: {type: String, default: '按首字母筛选'},
})

const emit = defineEmits(['update:modelValue', 'change'])

function pick(v) {
    // 再点当前项 = 取消选中，落回「全部」；本来就在「全部」时点「全部」什么都不做
    const next = v === props.modelValue ? '' : v
    if (next === props.modelValue) return
    emit('update:modelValue', next)
    emit('change', next)
}
</script>

<template>
    <nav class="letter-rail" :aria-label="ariaLabel">
        <button type="button" class="rail-item" :class="{on: !modelValue}"
                :aria-pressed="!modelValue" @click="pick('')">{{ allText }}
        </button>
        <button v-for="l in letters" :key="l" type="button" class="rail-item"
                :class="{on: modelValue === l}" :aria-pressed="modelValue === l"
                @click="pick(l)">{{ l }}
        </button>
    </nav>
</template>

<style lang="scss" scoped>
/* 通讯录式字母条：钉在容器左侧，父级纵向滚动时跟着停在顶部。
 * 固定 24 个格（全部 + 23 个字母）× 17px ≈ 410px，常见一屏都装得下；
 * 窗口再矮就细滚动条兜底，不撑破版式。 */
.letter-rail {
    flex: none;
    width: 40px;
    position: sticky;
    top: 0;
    z-index: 3;
    max-height: calc(100vh - 220px);
    overflow-y: auto;
    scrollbar-width: thin;
    scrollbar-color: #e2e8f0 transparent;
    display: flex;
    flex-direction: column;
    padding: 2px 0;
    // 吸顶时下方内容会滚过去，必须给底色挡住
    background: #fff;

    &::-webkit-scrollbar {
        width: 3px;
    }

    &::-webkit-scrollbar-thumb {
        background: #e2e8f0;
        border-radius: 2px;
    }

    .rail-item {
        flex: none;
        height: 17px;
        padding: 0;
        border: 0;
        border-radius: 3px;
        background: transparent;
        color: #64748b;
        font-size: 12px;
        line-height: 17px;
        font-family: inherit;
        cursor: pointer;
        transition: background-color .15s, color .15s;

        &:hover {
            background: #eef2f7;
            color: #1e293b;
        }

        // 「全部」与当前字母用深蓝实心块，与右侧表格的浅色底区分开
        &.on {
            background: #1b3f7a;
            color: #fff;
            font-weight: 600;
        }
    }
}
</style>
