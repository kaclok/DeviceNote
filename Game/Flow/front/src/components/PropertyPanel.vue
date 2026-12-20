<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AppIcon from './AppIcon.vue'
import OperatorDialog from './OperatorDialog.vue'
import {
  state,
  selectedNodes,
  selectedEdge,
  updateNodeData,
  updateEdgeData,
  changeEdgeTarget,
  updateNodeOperators,
  clearSelection,
} from '@/store/designer'
import { KIND_META, KINDS, kindNeedsOperator } from '@/utils/flow'

const node = computed(() => (selectedNodes.value.length === 1 ? selectedNodes.value[0] : null))

/** 操作组显示名称：优先自定义操作组名称，默认与节点名称一致 */
const groupName = computed(() => {
  const n = node.value
  if (!n) return ''
  return (n.data?.operatorGroupName || '').trim() || n.data?.label || '未命名操作组'
})

const title = computed(() => {
  if (node.value) return '节点信息'
  if (selectedEdge.value) return '出口信息'
  return '已选节点'
})

const targetOptions = computed(() => {
  const edge = selectedEdge.value
  if (!edge) return []
  return state.nodes
    .filter((n) => n.id !== edge.source)
    .map((n) => ({ id: n.id, label: n.data?.label || '未命名节点' }))
})

const OA_GEAR_ROWS = ['操作菜单', '节点前附加操作', '节点后附加操作', '标题显示设置']

const operatorDialog = ref(false)

function onPlusClick() {
  if (!node.value || !kindNeedsOperator(node.value.data?.kind)) return
  operatorDialog.value = true
}

function notOpen() {
  ElMessage.info('该配置项暂未开放')
}

function onTargetChange(targetId) {
  if (selectedEdge.value) changeEdgeTarget(selectedEdge.value.id, targetId)
}

function onRemoveGroup() {
  if (!node.value) return
  updateNodeOperators(node.value.id, { rows: [], operatorConfig: null, groupName: '' })
  ElMessage.success('操作组已删除')
}
</script>

<template>
  <div class="property-panel">
    <div class="panel-header">
      <span class="panel-title">{{ title }}</span>
      <button class="panel-close" type="button" title="关闭" @click="clearSelection">
        <AppIcon name="close" :size="16" />
      </button>
    </div>

    <div class="panel-body">
      <template v-if="node">
        <div class="prop-row">
          <div class="prop-label">节点名称</div>
          <div class="prop-value">
            <el-input
              :model-value="node.data.label"
              maxlength="24"
              placeholder="请输入节点名称"
              @update:model-value="(v) => updateNodeData(node.id, { label: v }, 'label')"
            />
          </div>
        </div>
        <div v-if="kindNeedsOperator(node.data.kind)" class="prop-row">
          <div class="prop-label">操作组</div>
          <div class="prop-value">
            <div
              class="actor-box actor-trigger"
              title="点击配置操作组"
              @click="operatorDialog = true"
            >
              <span class="actor-add-wrap" @click.stop>
                <button
                  class="actor-add"
                  type="button"
                  :disabled="!!(node.data.handlers || []).length"
                  :title="(node.data.handlers || []).length ? '已设置操作者' : '添加操作者'"
                  @click="onPlusClick"
                >
                  +
                </button>
              </span>
              <span v-if="(node.data.handlers || []).length" class="actor-tag" :title="`操作组：${groupName}`">
                {{ groupName }}
                <button
                  class="actor-tag-del"
                  type="button"
                  title="删除操作组"
                  @click.stop="onRemoveGroup"
                >
                  <AppIcon name="close" :size="9" />
                </button>
              </span>
              <span v-else class="actor-placeholder">点击选择操作者</span>
            </div>
          </div>
        </div>
        <div class="prop-row">
          <div class="prop-label">表单内容</div>
          <div class="prop-value">
            <button class="prop-link" type="button" @click="notOpen">Html模式</button>
          </div>
        </div>
        <div v-for="label in OA_GEAR_ROWS" :key="label" class="prop-row">
          <div class="prop-label">{{ label }}</div>
          <div class="prop-value">
            <button class="gear-btn" type="button" :title="label" @click="notOpen">
              <AppIcon name="gear" :size="17" />
            </button>
          </div>
        </div>
        <div class="prop-row">
          <div class="prop-label">类型</div>
          <div class="prop-value">
            <el-select
              :model-value="node.data.kind"
              style="width: 100%"
              @update:model-value="(v) => updateNodeData(node.id, { kind: v })"
            >
              <el-option v-for="k in KINDS" :key="k" :label="KIND_META[k].label" :value="k" />
            </el-select>
          </div>
        </div>
      </template>

      <template v-else-if="selectedEdge">
        <div class="prop-row">
          <div class="prop-label">出口名称</div>
          <div class="prop-value">
            <el-input
              :model-value="selectedEdge.data?.name || ''"
              placeholder="如：出口11"
              maxlength="30"
              @update:model-value="(v) => updateEdgeData(selectedEdge.id, { name: v }, 'edge-name')"
            />
          </div>
        </div>
        <div class="prop-row">
          <div class="prop-label">目标节点</div>
          <div class="prop-value">
            <el-select
              :model-value="selectedEdge.target"
              placeholder="请选择目标节点"
              style="width: 100%"
              @update:model-value="onTargetChange"
            >
              <el-option v-for="opt in targetOptions" :key="opt.id" :label="opt.label" :value="opt.id" />
            </el-select>
          </div>
        </div>
        <div class="prop-row">
          <div class="prop-label">是否退回</div>
          <div class="prop-value">
            <el-checkbox
              :model-value="!!selectedEdge.data?.isReject"
              @update:model-value="(v) => updateEdgeData(selectedEdge.id, { isReject: !!v }, 'edge-reject')"
            />
          </div>
        </div>
        <div class="prop-row">
          <div class="prop-label">生成编号</div>
          <div class="prop-value">
            <el-checkbox
              :model-value="!!selectedEdge.data?.generateNo"
              @update:model-value="(v) => updateEdgeData(selectedEdge.id, { generateNo: !!v }, 'edge-genno')"
            />
          </div>
        </div>
        <div class="prop-row">
          <div class="prop-label">条件</div>
          <div class="prop-value">
            <el-input
              :model-value="selectedEdge.data?.condition || ''"
              placeholder="如：金额 ≥ 50 万"
              maxlength="60"
              @update:model-value="(v) => updateEdgeData(selectedEdge.id, { condition: v }, 'edge-cond')"
            />
          </div>
        </div>
      </template>

      <div v-else class="hint-box panel-hint">
        已选择 {{ selectedNodes.length }} 个节点，按 <kbd>Delete</kbd> 可批量删除。
      </div>
    </div>

    <OperatorDialog
      v-if="operatorDialog && node && kindNeedsOperator(node.data.kind)"
      v-model="operatorDialog"
      :node-id="node.id"
    />
  </div>
</template>
