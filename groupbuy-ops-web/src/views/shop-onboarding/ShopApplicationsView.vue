<script setup lang="ts">
import { computed, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { RefreshCw } from 'lucide-vue-next'
import { opsApi } from '../../api/ops'
import Button from '../../components/ui/Button.vue'
import WorkflowList from '../../components/workflows/WorkflowList.vue'
import { useWorkflowList } from '../../components/workflows/useWorkflowList'
import { formatWorkflowTime, shopApplicationLabels, statusFilter } from '../../components/workflows/workflowDisplay'
import '../../components/workflows/workflows.css'

const route = useRoute()
const router = useRouter()
const status = computed(() => statusFilter(route.query.status, shopApplicationLabels))
const { rows, cursors, loading, hasNext, error, load, previous, next } = useWorkflowList(
  async (cursor, limit, signal) => {
    const applications = await opsApi.listShopApplications(cursor, limit, status.value, signal)
    return applications.map(application => ({ ...application, id: application.applicationId }))
  },
)

function setStatus(event: Event) {
  const value = (event.target as HTMLSelectElement).value
  void router.replace({ query: value ? { status: value } : {} })
}

watch(status, () => void load([0]), { immediate: true })
</script>

<template>
  <section class="workflow-view" aria-labelledby="shop-applications-title">
    <header class="workflow-heading">
      <h1 id="shop-applications-title" tabindex="-1">商铺入驻</h1>
      <Button variant="secondary" :disabled="loading" @click="load()">
        <RefreshCw :size="16" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <WorkflowList
      :loading="loading" :error="error" :count="rows.length" :page="cursors.length" :has-next="hasNext"
      :empty="status ? `暂无${shopApplicationLabels[status]}的商铺申请。` : '暂无商城提交的商铺入驻申请。'"
      @retry="load()" @previous="previous" @next="next"
    >
      <template #filters>
        <label for="shop-application-status" class="field-label">
          申请状态
          <select id="shop-application-status" class="field-input" :value="status ?? ''" @change="setStatus">
            <option value="">全部状态</option>
            <option v-for="(label, value) in shopApplicationLabels" :key="value" :value="value">{{ label }}</option>
          </select>
        </label>
      </template>
      <table class="workflow-table">
        <thead>
          <tr>
            <th scope="col">商铺</th>
            <th scope="col">申请状态</th>
            <th scope="col" class="workflow-mobile-secondary">提交时间（北京时间）</th>
            <th scope="col" class="workflow-row-action">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <th scope="row">
              <span class="workflow-identity">
                <span class="shop-application-name" :title="row.shopName">{{ row.shopName }}</span>
                <small>所属商城 <span class="technical-id">{{ row.mallId }}</span></small>
                <small>申请编号 <span class="technical-id">{{ row.applicationId }}</span></small>
              </span>
            </th>
            <td><span class="workflow-status" :data-state="row.status">{{ shopApplicationLabels[row.status] }}</span></td>
            <td class="workflow-mobile-secondary"><time :datetime="row.createdAt">{{ formatWorkflowTime(row.createdAt) }}</time></td>
            <td class="workflow-row-action">
              <RouterLink
                :to="{ name: 'shop-application', params: { id: row.applicationId }, query: status ? { status } : {} }"
                class="button button-secondary"
              >
                查看详情
              </RouterLink>
            </td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>
  </section>
</template>

<style scoped>
.shop-application-name { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; }
@media (max-width: 600px) {
  .workflow-row-action .button { min-height: 44px; padding-inline: .5rem; }
}
</style>
