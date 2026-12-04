<template>
  <div class="app-shell">
    <main
      class="app-main"
      :class="{ container: !route.meta.fullBleed, 'with-tab': showTab }"
    >
      <router-view v-slot="{ Component }">
        <transition name="fade-up" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>

    <TabBar v-if="showTab" />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import TabBar from '../components/TabBar.vue'

const route = useRoute()

/** fullBleed 页面自己管内边距（首页、店铺详情）；其余页面沿用 16px */
const showTab = computed(() => !route.meta.hideTab)
</script>
