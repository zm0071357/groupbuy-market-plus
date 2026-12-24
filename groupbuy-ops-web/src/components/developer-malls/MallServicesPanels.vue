<script setup lang="ts">
import { ref } from 'vue'
import type { MallServicesApi } from '../../api/mall-services'
import MallBearerPolicyPanel from './MallBearerPolicyPanel.vue'
import MallEndpointPanel from './MallEndpointPanel.vue'
import MallSkuServicePanel from './MallSkuServicePanel.vue'

defineProps<{ mallId: string; api: MallServicesApi; titleTag: 'h2' | 'h3' }>()
const globalBearerEnabled = ref<boolean | null>(null)
</script>

<template>
  <MallBearerPolicyPanel v-model="globalBearerEnabled" :mall-id="mallId" :api="api" :title-tag="titleTag" />
  <MallEndpointPanel kind="shopAuthorization" :mall-id="mallId" :api="api" :title-tag="titleTag"
    :global-enabled="globalBearerEnabled" />
  <MallEndpointPanel kind="shopDirectory" :mall-id="mallId" :api="api" :title-tag="titleTag"
    :global-enabled="globalBearerEnabled" />
  <MallSkuServicePanel :mall-id="mallId" :api="api" :title-tag="titleTag" :global-enabled="globalBearerEnabled" />
  <MallEndpointPanel kind="customerProfile" :mall-id="mallId" :api="api" :title-tag="titleTag"
    :global-enabled="globalBearerEnabled" />
</template>
