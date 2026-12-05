<script setup lang="ts">
import { Check, Link2, UserRound } from 'lucide-vue-next'
</script>

<template>
  <div class="group-illustration" aria-hidden="true" inert>
    <div class="invite-card">
      <span class="invite-icon"><Link2 :size="20" /></span>
      <span>邀请参团</span>
    </div>

    <div class="group-card">
      <div class="group-title">3 人团</div>
      <div class="group-members">
        <span v-for="slot in 3" :key="slot" class="member-slot">
          <span class="member-icon"><UserRound :size="24" /></span>
        </span>
      </div>
      <div class="progress-label">
        <span>参团进度</span>
        <span class="member-count">
          <span class="count-steps">
            <span>1/3</span><span>2/3</span><span>3/3</span>
          </span>
        </span>
      </div>
      <div class="progress-track"><span class="progress-fill"></span></div>
    </div>

    <div class="complete-card">
      <span class="complete-icon"><Check :size="17" :stroke-width="2.5" /></span>
      <span>拼团成功</span>
    </div>
  </div>
</template>

<style scoped>
.group-illustration {
  position: relative;
  container-type: inline-size;
  isolation: isolate;
  width: min(100%, 560px);
  aspect-ratio: 1.22;
  margin-inline: auto;
  pointer-events: none;
}

.group-illustration::before {
  position: absolute;
  inset: 4% -7%;
  z-index: -1;
  background: radial-gradient(ellipse at 52% 52%, var(--active), transparent 68%);
  content: '';
}

.invite-card,
.group-card,
.complete-card {
  position: absolute;
  border-radius: 15px;
  background: var(--sheet);
  box-shadow: 0 14px 34px rgb(111 52 25 / 13%);
}

.invite-card,
.complete-card {
  display: flex;
  align-items: center;
  gap: clamp(7px, 2.3cqi, 11px);
  padding: clamp(7px, 2.4cqi, 11px) clamp(10px, 3.3cqi, 15px);
  font-size: clamp(12px, 3.5cqi, 17px);
  font-weight: 600;
  white-space: nowrap;
}

.invite-card {
  top: 7%;
  right: 4%;
  color: var(--primary-hover);
  rotate: 8deg;
}

.invite-icon,
.complete-icon {
  display: grid;
  width: clamp(23px, 7.6cqi, 35px);
  aspect-ratio: 1;
  place-items: center;
  border-radius: 9px;
}

.invite-icon {
  background: var(--muted);
}

.invite-icon svg,
.complete-icon svg {
  width: 60%;
  height: 60%;
}

.group-card {
  top: 25%;
  left: 5%;
  width: 79%;
  padding: clamp(12px, 5.2cqi, 28px);
  rotate: -5deg;
}

.group-title {
  font-size: clamp(17px, 6.2cqi, 32px);
  font-weight: 600;
  line-height: 1.2;
}

.group-members {
  display: flex;
  justify-content: space-between;
  max-width: 284px;
  margin-block: clamp(12px, 4.4cqi, 24px);
}

.member-slot {
  position: relative;
  width: clamp(32px, 12.2cqi, 64px);
  aspect-ratio: 1;
  border: 1px dashed var(--control-border);
  border-radius: 50%;
  background: var(--muted);
}

.member-icon {
  position: absolute;
  inset: -1px;
  display: grid;
  place-items: center;
  border-radius: inherit;
  background: var(--active);
  color: var(--primary-hover);
}

.member-slot:first-child .member-icon {
  background: var(--primary);
  color: var(--primary-foreground);
}

.member-icon svg {
  width: 46%;
  height: 46%;
}

.progress-label {
  display: flex;
  justify-content: space-between;
  color: var(--muted-foreground);
  font-size: clamp(11px, 3.3cqi, 15px);
  line-height: 1.25;
}

.member-count {
  height: 1.25em;
  overflow: hidden;
  color: var(--primary-hover);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.count-steps {
  display: grid;
  transform: translateY(-66.6667%);
}

.progress-track {
  height: clamp(5px, 1.6cqi, 7px);
  margin-top: clamp(5px, 1.7cqi, 8px);
  overflow: hidden;
  border-radius: 999px;
  background: var(--active);
}

.progress-fill {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--primary);
  transform-origin: left;
}

.complete-card {
  top: 78%;
  right: 0;
  color: var(--positive);
  rotate: 5deg;
}

.complete-icon {
  background: var(--positive);
  color: var(--sheet);
}

@container (max-width: 320px) {
  .complete-card { top: 84%; }
}

@media (min-width: 761px) and (prefers-reduced-motion: no-preference) {
  .group-illustration { --sequence-duration: 3200ms; }

  .member-slot:nth-child(2) .member-icon {
    animation: join-second var(--sequence-duration) linear both;
  }

  .member-slot:nth-child(3) .member-icon {
    animation: join-third var(--sequence-duration) linear both;
  }

  .count-steps { animation: count-members var(--sequence-duration) steps(1, end) both; }
  .progress-fill { animation: fill-progress var(--sequence-duration) ease-out both; }
  .complete-card { animation: show-complete var(--sequence-duration) ease-out both; }
}

@keyframes join-second {
  0%, 20% { opacity: 0; transform: translate(12px, -14px) scale(.78); }
  35%, 100% { opacity: 1; transform: none; }
}

@keyframes join-third {
  0%, 48% { opacity: 0; transform: translate(12px, -14px) scale(.78); }
  63%, 100% { opacity: 1; transform: none; }
}

@keyframes count-members {
  0% { transform: translateY(0); }
  35% { transform: translateY(-33.3333%); }
  63%, 100% { transform: translateY(-66.6667%); }
}

@keyframes fill-progress {
  0%, 35% { transform: scaleX(.3333); }
  43%, 63% { transform: scaleX(.6667); }
  72%, 100% { transform: none; }
}

@keyframes show-complete {
  0%, 72% { opacity: 0; transform: translateY(8px); }
  86%, 100% { opacity: 1; transform: none; }
}
</style>
