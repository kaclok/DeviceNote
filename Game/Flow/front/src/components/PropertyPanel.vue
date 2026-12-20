<script setup>
import { computed } from 'vue'
import { ElMessage } from 'element-plus'
import AppIcon from './AppIcon.vue'
import {
  state,
  selectedNodes,
  selectedEdge,
  updateNodeData,
  updateEdgeData,
  addNodeActor,
  removeNodeActor,
  changeEdgeTarget,
  clearSelection,
} from '@/store/designer'
import { KIND_META, KINDS } from '@/utils/flow'

const node = computed(() => (selectedNodes.value.length === 1 ? selectedNodes.value[0] : null))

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

function notOpen() {
  ElMessage.info('该配置项暂未开放')
}

function onTargetChange(targetId) {
  if (selectedEdge.value) changeEdgeTarget(selectedEdge.value.id, targetId)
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
        <div class="prop-row">
          <div class="prop-label">操作者</div>
          <div class="prop-value">
            <div class="actor-box">
              <span v-for="(name, i) in node.data.handlers || []" :key="i" class="actor-tag">
                {{ name }}
                <button
                  class="actor-remove"
                  type="button"
                  title="移除操作者"
                  @click="removeNodeActor(node.id, i)"
                >
                  ×
                </button>
              </span>
              <button class="actor-add" type="button" title="添加操作者" @click="addNodeActor(node.id)">
                +
              </button>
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
  </div>
</template>
