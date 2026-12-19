<script setup lang="ts">
import { mallPermissions, type MallPermission } from '../../api/developer-malls'

const selected = defineModel<MallPermission[]>({ required: true })
</script>

<template>
  <fieldset class="mall-permission-fields">
    <legend>商城权限</legend>
    <label v-for="(label, permission) in mallPermissions" :key="permission">
      <input v-model="selected" type="checkbox" :value="permission" /> {{ label }}
    </label>
  </fieldset>
</template>

<style scoped>
.mall-permission-fields { display: flex; flex-wrap: wrap; gap: 0.75rem 1.125rem; }
.mall-permission-fields legend { margin-bottom: 0.375rem; font-weight: 600; }
.mall-permission-fields label { display: inline-flex; align-items: center; gap: 0.375rem; min-height: var(--control-height, 36px); }
.mall-permission-fields input { accent-color: var(--primary); }
</style>
