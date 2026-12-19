<script setup lang="ts">
import { Primitive } from 'reka-ui'

withDefaults(defineProps<{
  variant?: 'primary' | 'secondary' | 'ghost' | 'danger'
  type?: 'button' | 'submit' | 'reset'
}>(), { variant: 'primary', type: 'button' })
</script>

<template>
  <Primitive as="button" :type="type" class="button" :class="`button-${variant}`">
    <slot />
  </Primitive>
</template>
