<script setup>
import { computed } from 'vue'
import AppIcon from './AppIcon.vue'
import StatsChart from './StatsChart.vue'
import {
  state,
  selectedNodes,
  selectedEdge,
  updateMeta,
  updateNodeData,
  updateEdgeLabel,
  updateEdgeCondition,
  nodeLabel,
  alignSelected,
} from '@/store/designer'
import { ALIGN_MIN, KIND_META, KINDS } from '@/utils/flow'
import { CATEGORIES } from '@/store/sample'

const node = computed(() => (selectedNodes.value.length === 1 ? selectedNodes.value[0] : null))

const selectionTitle = computed(() => {
  if (selectedNodes.value.length === 1) return '节点属性'
  if (selectedEdge.value && !selectedNodes.value.length) return '连线属性'
  if (selectedNodes.value.length > 1) return '批量操作'
  return '属性'
})

const conditionCount = computed(
  () => state.nodes.filter((n) => n.data?.kind === 'condition').length,
)

const quickAlign = [
  { key: 'left', label: '左对齐' },
  { key: 'hcenter', label: '水平居中' },
  { key: 'right', label: '右对齐' },
  { key: 'top', label: '顶对齐' },
  { key: 'vcenter', label: '垂直居中' },
  { key: 'bottom', label: '底对齐' },
  { key: 'hdist', label: '水平分布' },
  { key: 'vdist', label: '垂直分布' },
].map((a) => ({ ...a, min: ALIGN_MIN[a.key] }))
</script>

<template>
  <div class="property-panel">
    <div class="panel-header">
      <span class="panel-title">流程信息</span>
      <span class="panel-badge">{{ state.nodes.length }} 节点 · {{ state.edges.length }} 连线</span>
    </div>

    <div class="panel-body">
      <section class="panel-section">
        <h4 class="section-title">基础信息</h4>
        <div class="form-item">
          <label>路径名称</label>
          <el-input
            :model-value="state.meta.name"
            placeholder="请输入流程名称"
            maxlength="40"
            @update:model-value="(v) => updateMeta('name', v)"
          />
        </div>
        <div class="form-item">
          <label>流程分类</label>
          <el-select
            :model-value="state.meta.category"
            placeholder="请选择分类"
            style="width: 100%"
            @update:model-value="(v) => updateMeta('category', v)"
          >
            <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
          </el-select>
        </div>
        <div class="form-item">
          <label>流程说明</label>
          <el-input
            type="textarea"
            :rows="2"
            resize="none"
            :model-value="state.meta.description"
            placeholder="补充流程适用场景与审批规则"
            maxlength="120"
            @update:model-value="(v) => updateMeta('description', v)"
          />
        </div>
      </section>

      <section class="panel-section">
        <h4 class="section-title">
          <span>{{ selectionTitle }}</span>
          <span v-if="selectedNodes.length > 1" class="section-tag">{{ selectedNodes.length }} 个节点</span>
        </h4>

        <template v-if="node">
          <div class="form-item">
            <label>节点名称</label>
            <el-input
              :model-value="node.data.label"
              maxlength="24"
              placeholder="请输入节点名称"
              @update:model-value="(v) => updateNodeData(node.id, { label: v }, 'label')"
            />
          </div>
          <div class="form-item">
            <label>节点类型</label>
            <el-select
              :model-value="node.data.kind"
              style="width: 100%"
              @update:model-value="(v) => updateNodeData(node.id, { kind: v })"
            >
              <el-option
                v-for="k in KINDS"
                :key="k"
                :label="`${KIND_META[k].label} · ${KIND_META[k].desc}`"
                :value="k"
              />
            </el-select>
          </div>
          <div class="form-item">
            <label>处理人 / 角色</label>
            <el-input
              :model-value="node.data.handler"
              placeholder="如：部门负责人"
              maxlength="20"
              @update:model-value="(v) => updateNodeData(node.id, { handler: v }, 'handler')"
            />
          </div>
          <div class="form-item">
            <label>节点说明</label>
            <el-input
              type="textarea"
              :rows="2"
              resize="none"
              :model-value="node.data.desc"
              placeholder="办理要求或需提交的材料"
              maxlength="80"
              @update:model-value="(v) => updateNodeData(node.id, { desc: v }, 'desc')"
            />
          </div>
        </template>

        <template v-else-if="selectedEdge">
          <div class="form-item">
            <label>连线走向</label>
            <div class="edge-route">
              <span>{{ nodeLabel(selectedEdge.source) }}</span>
              <AppIcon name="arrow-right" :size="14" />
              <span>{{ nodeLabel(selectedEdge.target) }}</span>
            </div>
          </div>
          <div class="form-item">
            <label>连线标签</label>
            <el-input
              :model-value="selectedEdge.label"
              placeholder="如：同意 / 需招标"
              maxlength="16"
              @update:model-value="(v) => updateEdgeLabel(selectedEdge.id, v)"
            />
          </div>
          <div class="form-item">
            <label>流转条件</label>
            <el-input
              :model-value="selectedEdge.data?.condition"
              placeholder="如：金额 ≥ 50 万"
              maxlength="60"
              @update:model-value="(v) => updateEdgeCondition(selectedEdge.id, v)"
            />
          </div>
        </template>

        <template v-else-if="selectedNodes.length > 1">
          <div class="hint-box">
            已选中 {{ selectedNodes.length }} 个节点，可快速对齐或等距分布（分布需至少 3 个节点）。
          </div>
          <div class="quick-align">
            <button
              v-for="a in quickAlign"
              :key="a.key"
              class="quick-align-btn"
              type="button"
              :disabled="selectedNodes.length < a.min"
              @click="alignSelected(a.key)"
            >
              {{ a.label }}
            </button>
          </div>
        </template>

        <template v-else>
          <div class="hint-box">
            在画布中点击节点或连线以编辑属性；悬停节点后从边缘圆点拖拽即可连线，双击节点可快速重命名。
          </div>
        </template>
      </section>

      <section class="panel-section stats-section">
        <h4 class="section-title">流程统计</h4>
        <div class="stat-grid">
          <div class="stat-card">
            <b>{{ state.nodes.length }}</b>
            <span>节点总数</span>
          </div>
          <div class="stat-card">
            <b>{{ state.edges.length }}</b>
            <span>连线总数</span>
          </div>
          <div class="stat-card">
            <b>{{ conditionCount }}</b>
            <span>条件路由</span>
          </div>
          <div class="stat-card">
            <b>{{ state.test.active ? state.test.steps.length : '—' }}</b>
            <span>测试步数</span>
          </div>
        </div>
        <StatsChart />
      </section>
    </div>
  </div>
</template>
