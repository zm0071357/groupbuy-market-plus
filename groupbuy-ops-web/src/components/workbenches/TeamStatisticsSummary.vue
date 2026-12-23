<script setup lang="ts">
import type { TeamStatistics } from '../../api/shop-workspace'

defineProps<{ statistics: TeamStatistics }>()
const percentage = new Intl.NumberFormat('zh-CN', { style: 'percent', maximumFractionDigits: 1 })
</script>

<template>
  <dl class="team-statistics" aria-label="组队成团统计">
    <div><dt>组队总数</dt><dd>{{ statistics.totalTeams }}</dd></div>
    <div><dt>总成团数</dt><dd>{{ statistics.completedTeams }}</dd></div>
    <div><dt>总成团率</dt><dd>{{ statistics.totalTeams ? percentage.format(statistics.completedTeams / statistics.totalTeams) : '—' }}</dd></div>
    <div><dt>虚拟成团数</dt><dd>{{ statistics.virtualCompletedTeams }}</dd></div>
  </dl>
</template>

<style scoped>
.team-statistics {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 7.5rem), 1fr));
  gap: .75rem 1rem;
  margin: 0;
  padding: .75rem 1rem;
  border-bottom: 1px solid var(--rule);
}
.team-statistics dt { font-size: .8rem; color: var(--muted-foreground); }
.team-statistics dd { margin: .15rem 0 0; font-weight: 600; font-variant-numeric: tabular-nums; }
</style>
