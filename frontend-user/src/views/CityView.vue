<template>
  <div class="city-page">
    <!-- 顶部：返回 + 搜索城市 -->
    <div class="city-nav">
      <button class="back-btn" @click="router.back()">
        <svg
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path d="M15 18l-6-6 6-6" />
        </svg>
      </button>
      <div class="city-search">
        <svg
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
        >
          <circle cx="11" cy="11" r="7" />
          <path d="m20 20-3.5-3.5" />
        </svg>
        <input v-model="keyword" placeholder="搜索城市" />
        <button v-if="keyword" class="clear-search" @click="keyword = ''">取消</button>
      </div>
    </div>

    <!-- 当前城市 + 热门城市：搜索时隐藏 -->
    <template v-if="!keyword">
      <section class="city-section">
        <h3>当前城市</h3>
        <button class="current-city" @click="pick(CURRENT)">
          <svg
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0z" />
            <circle cx="12" cy="10" r="3" />
          </svg>
          <span>{{ CURRENT }}</span>
          <em>GPS 已定位</em>
        </button>
      </section>

      <section class="city-section">
        <h3>热门城市</h3>
        <div class="hot-grid">
          <button
            v-for="city in hotCities"
            :key="city"
            class="hot-item"
            :class="{ on: city === CURRENT }"
            @click="pick(city)"
          >
            {{ city }}
          </button>
        </div>
      </section>
    </template>

    <!-- 按字母分组的城市列表 -->
    <section
      v-for="group in filteredGroups"
      :id="`city-${group.letter}`"
      :key="group.letter"
      class="city-section"
    >
      <h3>{{ group.letter }}</h3>
      <button
        v-for="city in group.cities"
        :key="city"
        class="city-row"
        @click="pick(city)"
      >
        <span>{{ city }}</span>
        <i v-if="city === CURRENT">当前</i>
      </button>
    </section>

    <div v-if="keyword && !filteredGroups.length" class="city-empty">
      没有找到「{{ keyword }}」，试试其它城市
    </div>

    <!-- 右侧字母索引 -->
    <div v-if="!keyword" class="letter-index">
      <button v-for="group in groups" :key="group.letter" @click="jump(group.letter)">
        {{ group.letter }}
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

const router = useRouter()

/** 种子数据只覆盖杭州，其余城市统一提示未开通 */
const CURRENT = '杭州'

const keyword = ref('')

const hotCities = [
  '杭州', '上海', '北京', '广州', '深圳', '成都',
  '重庆', '武汉', '西安', '南京', '苏州', '天津',
]

/** 按首字母分组的城市表，模拟点评的 A-Z 列表 */
const CITY_MAP: Record<string, string[]> = {
  B: ['北京', '保定'],
  C: ['成都', '重庆', '长沙', '常州'],
  D: ['大连', '东莞'],
  F: ['佛山', '福州'],
  G: ['广州', '贵阳'],
  H: ['杭州', '哈尔滨', '合肥', '海口'],
  J: ['济南', '嘉兴'],
  K: ['昆明'],
  L: ['兰州', '洛阳'],
  N: ['南京', '宁波', '南昌'],
  Q: ['青岛', '泉州'],
  S: ['上海', '深圳', '苏州', '沈阳', '石家庄'],
  T: ['天津', '太原'],
  W: ['武汉', '无锡', '温州'],
  X: ['西安', '厦门', '徐州'],
  Z: ['郑州', '珠海', '中山'],
}

const groups = computed(() =>
  Object.entries(CITY_MAP)
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([letter, cities]) => ({ letter, cities })),
)

const filteredGroups = computed(() => {
  const q = keyword.value.trim()
  if (!q) return groups.value
  return groups.value
    .map((group) => ({
      letter: group.letter,
      cities: group.cities.filter((city) => city.includes(q)),
    }))
    .filter((group) => group.cities.length > 0)
})

function pick(city: string) {
  if (city !== CURRENT) {
    ElMessage.info(`${city}暂未开通`)
    return
  }
  // 选完当前城市回首页，和点评的交互一致
  router.push('/')
}

/** 右侧字母索引导航 */
function jump(letter: string) {
  document.getElementById(`city-${letter}`)?.scrollIntoView({ behavior: 'smooth' })
}
</script>
