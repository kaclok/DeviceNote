<script setup>
import { computed } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { TEAM } from '../data/team'
import { cnDateWeek } from '../utils/date'

const props = defineProps({
  tab: { type: String, default: 'calendar' },
  today: { type: Date, required: true },
  pendingCount: { type: Number, default: 0 }
})

defineEmits(['update:tab', 'new-plan'])

const dateLabel = computed(() => cnDateWeek(props.today))
</script>

<template>
  <header class="topbar">
    <div class="topbar-inner">
      <div class="brand" aria-label="休瞰 Leave Pulse">
        <span class="brand-mark" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
            <path d="M3.8 12.2a8.2 8.2 0 0 1 16.4 0H3.8Z" fill="currentColor" fill-opacity=".16" />
            <path d="M12 12.2v5.4a2.1 2.1 0 0 0 4.2 0" />
            <path d="M12 4v1" />
          </svg>
        </span>
        <span class="brand-text">
          <strong>休瞰</strong>
          <small>LEAVE PULSE</small>
        </span>
      </div>

      <nav class="top-nav" aria-label="主导航">
        <button
          type="button"
          :class="{ active: tab === 'calendar' }"
          :aria-current="tab === 'calendar' ? 'page' : undefined"
          :aria-label="tab === 'calendar' && pendingCount > 0 ? `团队日历，${pendingCount} 件待审批` : '团队日历'"
          @click="$emit('update:tab', 'calendar')"
        >
          团队日历
          <i v-if="pendingCount > 0" class="nav-dot" aria-hidden="true"></i>
        </button>
        <button
          type="button"
          :class="{ active: tab === 'records' }"
          :aria-current="tab === 'records' ? 'page' : undefined"
          @click="$emit('update:tab', 'records')"
        >
          休假记录
        </button>
      </nav>

      <div class="top-right">
        <span class="team-chip" :title="`${TEAM.name} · ${TEAM.leader}（${TEAM.leaderTitle}）`">
          <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M16 19v-1.5a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4V19" />
            <circle cx="9" cy="7" r="3.2" />
            <path d="M22 19v-1.5a4 4 0 0 0-3-3.85" />
            <path d="M16 4a3.2 3.2 0 0 1 0 6.2" />
          </svg>
          <span class="team-name">{{ TEAM.name }}</span>
          <i class="divider"></i>
          <em>15 人</em>
        </span>

        <span class="top-date">{{ dateLabel }}</span>

        <button type="button" class="btn btn-lime btn-sm top-cta" @click="$emit('new-plan')">
          <el-icon><Plus /></el-icon>
          <span class="cta-text">新建计划</span>
        </button>
      </div>
    </div>
  </header>
</template>

<style scoped>
.topbar {
  position: sticky;
  top: 0;
  z-index: 50;
  color: #fff;
  background:
    radial-gradient(620px 180px at 74% -60%, rgba(216, 242, 108, 0.2), transparent 70%),
    var(--forest);
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
}

.topbar-inner {
  display: flex;
  align-items: center;
  gap: 26px;
  max-width: 1560px;
  height: 64px;
  margin: 0 auto;
  padding: 0 28px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: none;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 11px;
  background: var(--lime);
  color: var(--forest);
  box-shadow: inset 0 -2px 0 rgba(14, 36, 31, 0.14);
}

.brand-text {
  display: flex;
  flex-direction: column;
  gap: 4px;
  line-height: 1;
}

.brand-text strong {
  font-size: 18px;
  font-weight: 800;
  letter-spacing: 0.1em;
  color: #fff;
}

.brand-text small {
  font-size: 8px;
  font-weight: 750;
  letter-spacing: 0.21em;
  color: rgba(255, 255, 255, 0.48);
}

.top-nav {
  display: flex;
  gap: 2px;
  padding: 4px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.07);
}

.top-nav button {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 34px;
  padding: 0 16px;
  border-radius: 9px;
  color: rgba(255, 255, 255, 0.72);
  font-size: 13px;
  font-weight: 650;
  transition: background-color 0.18s ease, color 0.18s ease;
}

.top-nav button:hover {
  color: #fff;
}

.top-nav button.active {
  background: var(--lime);
  color: var(--forest);
  font-weight: 780;
}

.top-nav button:focus-visible {
  outline-color: var(--lime);
}

.nav-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #ff8d70;
}

.top-nav button.active .nav-dot {
  background: var(--forest);
}

.top-right {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-left: auto;
  min-width: 0;
}

.team-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 34px;
  padding: 0 12px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.07);
  color: rgba(255, 255, 255, 0.88);
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
}

.team-chip em {
  font-style: normal;
  color: rgba(255, 255, 255, 0.52);
  font-weight: 600;
}

.team-chip .divider {
  width: 1px;
  height: 12px;
  background: rgba(255, 255, 255, 0.18);
}

.top-date {
  color: rgba(255, 255, 255, 0.62);
  font-size: 12px;
  font-weight: 550;
  white-space: nowrap;
}

.top-cta {
  height: 36px;
  padding: 0 14px;
  border-radius: 10px;
  font-weight: 750;
}

.top-cta:hover {
  box-shadow: 0 10px 22px -14px rgba(216, 242, 108, 0.9);
}

@media (max-width: 1180px) {
  .team-chip {
    display: none;
  }
}

@media (max-width: 900px) {
  .top-date {
    display: none;
  }
}

@media (max-width: 720px) {
  .topbar-inner {
    gap: 10px;
    height: 58px;
    padding: 0 14px;
  }

  .brand {
    gap: 8px;
  }

  .brand-mark {
    width: 32px;
    height: 32px;
    border-radius: 10px;
  }

  .brand-text small {
    display: none;
  }

  .brand-text strong {
    font-size: 16px;
    letter-spacing: 0.06em;
  }

  .top-nav {
    margin-left: auto;
  }

  .top-nav button {
    height: 32px;
    padding: 0 10px;
    font-size: 12.5px;
    gap: 5px;
  }

  .top-right {
    margin-left: 0;
    gap: 0;
  }

  .top-cta {
    width: 34px;
    height: 34px;
    padding: 0;
  }

  .cta-text {
    display: none;
  }
}

@media (max-width: 345px) {
  .brand-text {
    display: none;
  }
}
</style>
