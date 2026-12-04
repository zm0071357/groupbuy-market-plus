<template>
  <span class="brand-mark" aria-hidden="true"><i></i><i></i><i></i></span>
</template>

<style scoped>
.brand-mark {
  position: relative;
  display: inline-block;
  width: 32px;
  height: 32px;
  flex: 0 0 32px;
  color: var(--primary);
}
.brand-mark i {
  position: absolute;
  width: 13px;
  height: 13px;
  border: 2px solid currentColor;
  border-radius: 5px;
}
.brand-mark i:first-child { top: 1px; left: 10px; }
.brand-mark i:nth-child(2) { top: 13px; left: 3px; }
.brand-mark i:last-child { top: 13px; left: 17px; background: currentColor; }
</style>
