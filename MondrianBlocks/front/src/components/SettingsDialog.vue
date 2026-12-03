<template>
  <el-dialog
    :model-value="visible"
    :title="t.settingsTitle"
    width="340px"
    align-center
    @update:model-value="$emit('update:visible', $event)"
  >
    <div class="settings-list">
      <div class="setting-row">
        <span class="setting-label">{{ t.language }}</span>
        <el-radio-group
          :model-value="lang"
          size="small"
          @update:model-value="$emit('update:lang', $event)"
        >
          <el-radio-button value="CN">中文</el-radio-button>
          <el-radio-button value="EN">English</el-radio-button>
        </el-radio-group>
      </div>

      <div class="setting-row">
        <span class="setting-label">{{ t.theme }}</span>
        <el-radio-group
          :model-value="darkTheme"
          size="small"
          @update:model-value="$emit('update:darkTheme', $event)"
        >
          <el-radio-button :value="false">{{ t.lightTheme }}</el-radio-button>
          <el-radio-button :value="true">{{ t.darkTheme }}</el-radio-button>
        </el-radio-group>
      </div>
      <div class="setting-row">
        <span class="setting-label">{{ t.progressData }}</span>
        <el-button size="small" type="primary" @click="$emit('export-data')">
          {{ t.exportData }}
        </el-button>
      </div>
    </div>
  </el-dialog>
</template>

<script setup>
defineProps({
  visible: Boolean,
  lang: String,
  darkTheme: Boolean,
  t: Object
})

defineEmits(['update:visible', 'update:lang', 'update:darkTheme', 'export-data'])
</script>

<style scoped>
.settings-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.setting-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.setting-label {
  font-size: 14px;
  font-weight: 600;
}
</style>
