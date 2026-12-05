<template>
  <div style="padding: 12px; min-height: 100vh;">
    <LevelHub
      v-if="currentView === 'hub'"
      :levels="gameStore.levels"
      :records="gameStore.records"
      :initial-page="hubPage"
      @select-level="handleSelectLevel"
    />
    <WaterLabGame
      v-else
      :level="activeLevel"
      :has-next-level="hasNextLevel"
      @back="handleBack"
      @level-cleared="handleCleared"
      @next-level="handleNextLevel"
    />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import LevelHub from './components/LevelHub.vue'
import WaterLabGame from './components/WaterLabGame.vue'
import { gameStore } from './store/gameStore'

const currentView = ref('hub')
const activeLevel = ref(gameStore.levels[0])
const hubPage = ref(1)

onMounted(() => {
  gameStore.loadLocalFileRecords()
})

const hasNextLevel = computed(() => activeLevel.value && activeLevel.value.id < gameStore.levels.length)

function handleSelectLevel(lvl) {
  activeLevel.value = lvl
  currentView.value = 'game'
}

function handleBack() {
  if (activeLevel.value && activeLevel.value.id) {
    hubPage.value = Math.ceil(activeLevel.value.id / 10)
  }
  currentView.value = 'hub'
}

function handleCleared({ levelId, steps }) {
  gameStore.saveRecord(levelId, steps)
}

function handleNextLevel() {
  const idx = gameStore.levels.findIndex(item => item.id === activeLevel.value.id)
  if (idx >= 0 && idx + 1 < gameStore.levels.length) {
    activeLevel.value = gameStore.levels[idx + 1]
  } else {
    handleBack()
  }
}
</script>
