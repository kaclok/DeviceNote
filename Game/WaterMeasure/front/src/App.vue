<template>
  <div class="app-shell">
    <router-view />
  </div>
</template>

<script setup>
import { onMounted } from 'vue'
import { gameStore } from './store/gameStore'

onMounted(() => {
  gameStore.loadRecords()
})
</script>

<style scoped>
.app-shell {
  width: 100%;
  min-height: 100vh;
  padding: 12px;
  display: flex;
  flex-direction: column;
  align-items: center;
}
</style>
