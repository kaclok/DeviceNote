<template>
  <div class="app-shell">
    <LevelHub
      v-if="view === 'hub'"
      :levels="gameStore.levels"
      :best-records="gameStore.bestRecords"
      :initial-page="hubPage"
      @select-level="openLevel"
    />
    <WaterLabGame
      v-else
      :level="currentLevel"
      :has-next-level="hasNext"
      @back="backToHub"
      @level-cleared="onCleared"
      @next-level="goNext"
    />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import LevelHub from './components/LevelHub.vue'
import WaterLabGame from './components/WaterLabGame.vue'
import { gameStore } from './store/gameStore'

const view = ref('hub')
const currentLevel = ref(gameStore.levels[0])
const hubPage = ref(1)

const hasNext = computed(() => {
  if (!currentLevel.value || !currentLevel.value.id) return false
  return currentLevel.value.id < gameStore.levels.length
})

function openLevel(lvl) {
  currentLevel.value = lvl
  view.value = 'game'
}

function backToHub() {
  if (currentLevel.value && currentLevel.value.id) {
    hubPage.value = Math.ceil(currentLevel.value.id / 10)
  }
  view.value = 'hub'
}

function onCleared(payload) {
  gameStore.saveRecord(payload.levelId, payload.steps)
}

function goNext() {
  const idx = gameStore.levels.findIndex((l) => l.id === currentLevel.value.id)
  if (idx >= 0 && idx + 1 < gameStore.levels.length) {
    currentLevel.value = gameStore.levels[idx + 1]
  } else {
    backToHub()
  }
}
</script>

<style scoped>
.app-shell {
  min-height: 100vh;
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
}
</style>
