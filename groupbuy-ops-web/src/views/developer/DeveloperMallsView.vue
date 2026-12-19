<script setup lang="ts">
import { RouterLink } from 'vue-router'
import { ChevronRight, Plus, RefreshCw } from 'lucide-vue-next'
import { developerMallsApi } from '../../api/developer-malls'
import Button from '../../components/ui/Button.vue'
import DeveloperListState from '../../components/developer-malls/DeveloperListState.vue'
import { permissionText } from '../../components/developer-malls/display'
import { useCursorPage } from '../../components/developer-malls/useCursorPage'
import '../../components/developer-malls/developer-malls.css'

const { rows, after, loading, error, load } = useCursorPage(developerMallsApi.list)
void load()
</script>

<template>
  <section class="developer-page" aria-labelledby="developer-malls-title">
    <header class="developer-heading">
      <h1 id="developer-malls-title" tabindex="-1">我的商城</h1>
      <div class="developer-actions">
        <Button variant="ghost" :disabled="loading" @click="load()">
          <RefreshCw :size="16" aria-hidden="true" /> 刷新
        </Button>
        <RouterLink :to="{ name: 'merchant-application-create' }" class="button button-primary">
          <Plus :size="16" aria-hidden="true" /> 申请接入
        </RouterLink>
      </div>
    </header>
    <section class="developer-list" aria-label="已加入的商城">
      <DeveloperListState :count="rows.length" :loading="loading" :error="error" :after="after"
        empty="你还没有加入商城。可申请接入，或在「邀请与交接」接受邀请。"
        @refresh="load()" @more="load(true)">
        <table class="developer-table">
          <caption class="sr-only">我可以访问的商城及权限</caption>
          <thead>
            <tr>
              <th scope="col">商城</th>
              <th scope="col" class="developer-table-wide">我的角色</th>
              <th scope="col" class="developer-table-wide">权限范围</th>
              <th scope="col" class="developer-table-action">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="mall in rows" :key="mall.mallId">
              <th scope="row">
                <span class="developer-row-title">{{ mall.mallName }}</span>
                <span class="developer-row-meta technical-id">{{ mall.mallId }}</span>
                <span class="developer-row-meta developer-table-compact">
                  {{ mall.owner ? '接入负责人' : `成员 · ${permissionText(mall.permissions)}` }}
                </span>
              </th>
              <td class="developer-table-wide">{{ mall.owner ? '接入负责人' : '成员' }}</td>
              <td class="developer-table-wide">{{ mall.owner ? '全部接入权限' : permissionText(mall.permissions) }}</td>
              <td class="developer-table-action">
                <RouterLink class="button button-ghost" :to="{ name: 'developer-mall', params: { mallId: mall.mallId } }"
                  :aria-label="`管理 ${mall.mallName} 接入`">
                  管理接入 <ChevronRight :size="15" aria-hidden="true" />
                </RouterLink>
              </td>
            </tr>
          </tbody>
        </table>
      </DeveloperListState>
    </section>
  </section>
</template>
